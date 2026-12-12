package com.chaipay.open.gateway;

import com.chaipay.common.enums.Enums;
import com.chaipay.common.exception.BizException;
import com.chaipay.open.wallet.trade.entity.ChaipayTrade;
import com.chaipay.open.wallet.trade.repository.ChaipayTradeRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * chaipay 开放平台入口。这组接口扮演「别人家的服务器」，不挂在本平台的 /api 下，
 * 也不走统一响应结构：开放平台的协议是 form 表单进、JSON 出、错误码 40004，
 * 跟内部接口混在一起就分不清谁是调用方了。
 */
@RestController
@RequestMapping("/openapi/chaipay")
public class ChaipayGatewayController {

    private static final Logger log = LoggerFactory.getLogger(ChaipayGatewayController.class);

    private final ChaipayGatewayService gateway;
    private final ChaipayTradeRepository trades;
    private final ChaipayProperties props;

    public ChaipayGatewayController(ChaipayGatewayService gateway, ChaipayTradeRepository trades,
                                    ChaipayProperties props) {
        this.gateway = gateway;
        this.trades = trades;
        this.props = props;
    }

    /**
     * 网关统一下单接口，按财付宝开放协议返回表单参数。
     *
     * @param params 网关请求参数（已验签）
     * @return 网关响应参数
     */
    @PostMapping("/trade/precreate")
    public Map<String, String> precreate(@RequestParam Map<String, String> params) {
        return handle(() -> gateway.precreate(params));
    }

    /**
     * 网关查单接口。
     *
     * @param params 网关请求参数（已验签）
     * @return 网关响应参数
     */
    @PostMapping("/trade/query")
    public Map<String, String> query(@RequestParam Map<String, String> params) {
        return handle(() -> gateway.query(params));
    }

    /**
     * 网关关单接口。
     *
     * @param params 网关请求参数（已验签）
     * @return 网关响应参数
     */
    @PostMapping("/trade/close")
    public Map<String, String> close(@RequestParam Map<String, String> params) {
        return handle(() -> gateway.close(params));
    }

    /**
     * 网关退款接口，支持同一笔交易多次部分退款。
     *
     * @param params 网关请求参数（已验签）
     * @return 网关响应参数
     */
    @PostMapping("/trade/refund")
    public Map<String, String> refund(@RequestParam Map<String, String> params) {
        return handle(() -> gateway.refund(params));
    }

    /**
     * 模拟买家在收银台点「确认付款」。这一跳在真实环境里由买家钱包完成，
     * 不需要商户签名，所以这里只校验交易存在。
     */
    @PostMapping("/trade/fastpay")
    public Map<String, String> fastpay(@RequestParam(required = false) String trade_no,
                                       @RequestParam(required = false) String out_trade_no,
                                       @RequestParam(required = false) String buyer_id) {
        // 交易号与商户订单号二选一：收银台页面拿到的是平台交易号，
        // 外部系统（HIS 仿真、联调脚本）只持有自己下单时的 out_trade_no。
        if (trade_no == null || trade_no.isBlank()) {
            return handle(() -> gateway.fastpayByOutTradeNo(out_trade_no, buyer_id));
        }
        return handle(() -> gateway.fastpay(trade_no, buyer_id));
    }

    /**
     * 对账单下载。平台出文件也要验签，否则任何人都能把别人的账单拉走。
     */
    @GetMapping("/bill/download")
    public ResponseEntity<String> bill(@RequestParam Map<String, String> params) {
        try {
            if (!props.getAppId().equals(params.get("app_id"))) {
                throw new BizException("app_id 未开通");
            }
            if (!ChaipaySign.verify(params, props.getAppPublicKey())) {
                throw new BizException("验签失败");
            }
            String billDate = params.getOrDefault("bill_date", LocalDate.now().toString());
            String csv = gateway.bill(LocalDate.parse(billDate, DateTimeFormatter.ISO_LOCAL_DATE));
            return ResponseEntity.ok()
                    .contentType(MediaType.TEXT_PLAIN)
                    .header("Content-Disposition", "attachment; filename=chaipay_bill_" + billDate + ".csv")
                    .body(csv);
        } catch (Exception e) {
            return ResponseEntity.badRequest().contentType(MediaType.TEXT_PLAIN)
                    .body("bill download failed: " + e.getMessage());
        }
    }

    /**
     * 收银台页面：扫码后看到的那一页。做成网页而不是接口，是为了能直接拿手机/浏览器打开。
     */
    @GetMapping(value = "/cashier", produces = MediaType.TEXT_HTML_VALUE)
    public String cashier(@RequestParam String trade_no) {
        ChaipayTrade trade = trades.findByTradeNo(trade_no).orElse(null);
        if (trade == null) {
            return page("交易不存在", "<p class='muted'>trade_no=" + escape(trade_no) + " 查无此单</p>", "");
        }
        String amount = ChaipaySign.toMajor(trade.getAmountMinor(), trade.getCurrency()) + " " + trade.getCurrency();
        boolean paid = trade.paid();
        String body = "<div class='amount'>" + amount + "</div>"
                + "<div class='row'><span>收款方</span><b>chaipay</b></div>"
                + "<div class='row'><span>订单号</span><b>" + escape(trade.getOutTradeNo()) + "</b></div>"
                + "<div class='row'><span>交易号</span><b>" + escape(trade.getTradeNo()) + "</b></div>"
                + "<div class='row'><span>状态</span><b>" + escape(trade.getStatus().name()) + "</b></div>";
        String action = paid
                ? "<div class='paid'>已支付，无需重复付款</div>"
                : "<button onclick=\"pay()\">确认付款</button><div id='tip' class='muted'></div>"
                + "<script>function pay(){fetch('/openapi/chaipay/trade/fastpay',{method:'POST',"
                + "headers:{'Content-Type':'application/x-www-form-urlencoded'},"
                + "body:'trade_no=" + escape(trade.getTradeNo()) + "&buyer_id=2088000001'})"
                + ".then(r=>r.json()).then(d=>{document.getElementById('tip').innerText="
                + "d.code==='10000'?'付款成功，平台已发起回调':'付款失败：'+d.msg;setTimeout(()=>location.reload(),1200)})}</script>";
        return page("财付宝收银台", body + action, "");
    }

    private Map<String, String> handle(Supplier<Map<String, String>> action) {
        try {
            return action.get();
        } catch (BizException e) {
            return error("40004", e.getMessage());
        } catch (Exception e) {
            // 对外只回「系统异常」，是因为开放协议不能把堆栈吐给商户；
            // 但服务端必须留痕：MyBatisSystemException 这类包装异常 message 恒为 null，
            // 不打日志的话调用方永远只看到一句「系统异常：null」，无从排查。
            log.error("chaipay 网关处理失败", e);
            // message 为 null 时回异常类名，别再让调用方只看到一句「系统异常：null」
            String detail = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            return error("20000", "系统异常：" + detail);
        }
    }

    private Map<String, String> error(String code, String msg) {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("code", code);
        m.put("msg", msg == null ? "Unknown error" : msg);
        m.put("sign_type", "RSA2");
        m.put("sign", ChaipaySign.sign(m, props.getPlatformPrivateKey()));
        return m;
    }

    private String page(String title, String body, String extra) {
        return "<!doctype html><html lang='zh-CN'><head><meta charset='utf-8'>"
                + "<meta name='viewport' content='width=device-width,initial-scale=1'>"
                + "<title>" + escape(title) + "</title><style>"
                + "body{margin:0;background:#f5f6f8;font-family:-apple-system,'PingFang SC',sans-serif;color:#1f2329}"
                + ".card{max-width:420px;margin:40px auto;background:#fff;border-radius:16px;padding:28px 24px;box-shadow:0 8px 30px rgba(0,0,0,.08)}"
                + ".brand{font-size:13px;color:#8a8f99;letter-spacing:2px;text-transform:uppercase}"
                + ".amount{font-size:34px;font-weight:600;margin:18px 0 24px}"
                + ".row{display:flex;justify-content:space-between;padding:10px 0;border-bottom:1px solid #f0f1f3;font-size:14px}"
                + ".row span{color:#8a8f99}.muted{color:#8a8f99;font-size:13px;margin-top:14px}"
                + "button{width:100%;margin-top:26px;padding:14px;border:0;border-radius:10px;background:#1677ff;color:#fff;font-size:16px}"
                + ".paid{margin-top:24px;padding:14px;border-radius:10px;background:#e8f7ee;color:#0f8a4a;text-align:center}"
                + "</style></head><body><div class='card'><div class='brand'>chaipay</div>"
                + "<h2>" + escape(title) + "</h2>" + body + extra + "</div></body></html>";
    }

    private String escape(String text) {
        if (text == null) {
            return "";
        }
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }
}
