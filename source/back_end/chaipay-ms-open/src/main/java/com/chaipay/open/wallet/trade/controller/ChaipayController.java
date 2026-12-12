package com.chaipay.open.wallet.trade.controller;

import com.chaipay.common.base.ApiResult;
import com.chaipay.common.security.CurrentOperator;
import com.chaipay.open.wallet.trade.dto.ChaipayPrecreateDTO;
import com.chaipay.open.wallet.trade.dto.ChaipayRefundDTO;
import com.chaipay.open.wallet.trade.service.ChaipayService;
import com.chaipay.open.wallet.trade.vo.ChaipayTradeVO;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * 财付宝钱包交易：运营台侧的查询与补偿操作，全部走 JWT + 权限点。
 *
 * <p>三个入口别混：商户服务器下单走 /openapi/chaipay/**（验签），
 * 渠道异步回调走 {@link ChaipayNotifyController}（白名单），
 * 这里只服务运营台的代客下单、关单、退款和对账单。
 */
@Validated
@RestController
@RequestMapping("/api/chaipay")
public class ChaipayController {

    private static final Logger log = LoggerFactory.getLogger(ChaipayController.class);

    private final ChaipayService chaipay;

    public ChaipayController(ChaipayService chaipay) {
        this.chaipay = chaipay;
    }

    /**
     * 运营代客下单：生成待支付交易并返回收银台地址。
     *
     * <p>这个入口只服务运营补偿和直连联调，必须说明人工原因，事后可追。
     * 商户下单走 /openapi/chaipay/trade/precreate，不经过这里。
     *
     * @param request 下单参数
     * @param reason  人工下单原因
     * @return 交易信息
     */
    @PostMapping("/precreate")
    @PreAuthorize("hasAuthority('chaipay:operate')")
    public ApiResult<ChaipayTradeVO> precreate(@Valid @RequestBody ChaipayPrecreateDTO request,
                                               @RequestHeader("X-Ops-Reason")
                                               @NotBlank(message = "人工下单必须填写原因")
                                               @Size(max = 200, message = "原因不超过 200 字") String reason) {
        log.warn("运营代客下单 orderNo={} amountMinor={} operator={} reason={}",
                request.orderNo(), request.amountMinor(), CurrentOperator.username(), reason);
        return ApiResult.ok(chaipay.precreate(request));
    }

    /**
     * 交易列表，按创建时间倒序。
     *
     * @param limit 返回条数
     * @return 交易列表
     */
    @GetMapping("/trades")
    @PreAuthorize("hasAuthority('chaipay:view')")
    public ApiResult<List<ChaipayTradeVO>> trades(@RequestParam(defaultValue = "50") @Min(value = 1, message = "查询条数至少为 1")
           @Max(value = 500, message = "查询条数最多 500") int limit) {
        return ApiResult.ok(chaipay.list(limit));
    }

    /**
     * 交易详情。
     *
     * @param intentNo 交易号
     * @return 交易信息
     */
    @GetMapping("/{intentNo}")
    @PreAuthorize("hasAuthority('chaipay:view')")
    public ApiResult<ChaipayTradeVO> detail(@PathVariable String intentNo) {
        return ApiResult.ok(chaipay.detail(intentNo));
    }

    /** 主动查单：付款结果以网关为准，查到已付会补入账 */
    @GetMapping("/{intentNo}/query")
    @PreAuthorize("hasAuthority('chaipay:view')")
    public ApiResult<ChaipayTradeVO> query(@PathVariable String intentNo) {
        return ApiResult.ok(chaipay.query(intentNo));
    }

    /**
     * 关闭未支付交易，关闭后不能再付款。
     *
     * @param intentNo 交易号
     * @return 交易信息
     */
    @PostMapping("/{intentNo}/close")
    @PreAuthorize("hasAuthority('chaipay:operate')")
    public ApiResult<ChaipayTradeVO> close(@PathVariable String intentNo) {
        return ApiResult.ok(chaipay.close(intentNo));
    }

    /**
     * 交易退款：向网关发起退款并回滚商户入账。
     *
     * @param intentNo 交易号
     * @param request  退款金额与原因
     * @return 交易信息
     */
    @PostMapping("/{intentNo}/refund")
    @PreAuthorize("hasAuthority('chaipay:operate')")
    public ApiResult<ChaipayTradeVO> refund(@PathVariable String intentNo,
                                            @Valid @RequestBody ChaipayRefundDTO request) {
        return ApiResult.ok(chaipay.refund(intentNo, request.amountMinor(), request.reason()));
    }

    /**
     * 拉取 chaipay 当天的对账单，直接回 CSV 文本。
     * 它跟本地流水比出来的差异，才是「对账」这一节要讲的东西。
     *
     * <p>对账单同时属于两个岗位的活：运营看流水，财务拿它去对账。
     * 所以给 chaipay:view 和 recon:view 任一即可，别把财务挡在对账输入外面。
     */
    @GetMapping(value = "/bill", produces = MediaType.TEXT_PLAIN_VALUE)
    @PreAuthorize("hasAnyAuthority('chaipay:view', 'recon:view')")
    public String bill(@RequestParam(required = false) String date) {
        return chaipay.bill(date == null || date.isBlank() ? LocalDate.now() : LocalDate.parse(date));
    }
}