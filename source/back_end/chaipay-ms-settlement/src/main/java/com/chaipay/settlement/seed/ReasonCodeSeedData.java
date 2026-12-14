package com.chaipay.settlement.seed;

import com.chaipay.settlement.entity.ReasonCode;
import com.chaipay.settlement.repository.ReasonCodeRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 差错码字典铺底：ChaiBank 与三家卡组织的常用码。
 *
 * <p>只铺最小可用集合，够把出款退票和授权拒绝翻译成人话；
 * 真接卡组织时按对账单里的码逐条补，不追求一次铺全。
 */
@Component
@Order(30)
public class ReasonCodeSeedData implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(ReasonCodeSeedData.class);

    private final ReasonCodeRepository codes;

    public ReasonCodeSeedData(ReasonCodeRepository codes) {
        this.codes = codes;
    }

    @Override
    public void run(String... args) {
        if (codes.selectCount(null) > 0) {
            return;
        }
        List<ReasonCode> rows = List.of(
                // ChaiBank 出款退汇
                row("RC-PAYEE-MISMATCH", "PAYOUT", "CHAIBANK", "R01", "账户名与账号不符",
                        "收款户名与账号在银行侧校验不通过，资金原路退回", "让商户核对收款账户信息后重发"),
                row("RC-AMOUNT-INVALID", "PAYOUT", "CHAIBANK", "R02", "金额校验不通过",
                        "银行侧金额规则校验失败（联调环境为能被 97 整除即失败）", "核对金额精度与手续费口径"),
                // ChaiBank 授权应答
                row("RC-APPROVED", "AUTH", "CHAIBANK", "00", "授权批准", "发卡行同意该笔授权", "正常请款"),
                row("RC-DECLINED", "AUTH", "CHAIBANK", "05", "不予承兑", "发卡行拒绝，未给出具体原因", "联系持卡人换卡或改用其他支付方式"),
                row("RC-INVALID-CARD", "AUTH", "CHAIBANK", "14", "卡号无效", "卡号校验位或发卡行 BIN 不通过", "提示持卡人核对卡号"),
                row("RC-INSUFFICIENT", "AUTH", "CHAIBANK", "51", "余额不足", "可用额度不足", "提示持卡人更换卡或降低金额"),
                row("RC-LIMIT-EXCEEDED", "AUTH", "CHAIBANK", "61", "超出单笔限额", "超过发卡行单笔限额", "拆分订单或改用其他通道"),
                row("RC-ISSUER-DOWN", "AUTH", "CHAIBANK", "91", "发卡行系统不可用", "发卡行暂时无法处理", "稍后重试，超过 3 次转其他通道"),
                // 卡组织
                row("RC-DECLINED", "AUTH", "VISA", "05", "Do Not Honor", "发卡行拒绝", "联系持卡人"),
                row("RC-INSUFFICIENT", "AUTH", "VISA", "51", "Insufficient Funds", "余额不足", "更换支付方式"),
                row("RC-INVALID-CARD", "AUTH", "VISA", "14", "Invalid Card Number", "卡号无效", "核对卡号"),
                row("RC-ISSUER-DOWN", "AUTH", "VISA", "91", "Issuer Unavailable", "发卡行系统不可用", "稍后重试"),
                row("RC-INSUFFICIENT", "AUTH", "MASTERCARD", "51", "Insufficient Funds", "余额不足", "更换支付方式"),
                row("RC-DECLINED", "AUTH", "MASTERCARD", "05", "Do Not Honor", "发卡行拒绝", "联系持卡人"),
                row("RC-INVALID-CARD", "AUTH", "UPOP", "14", "卡号无效", "银联返回卡号无效", "核对卡号"),
                row("RC-INSUFFICIENT", "AUTH", "UPOP", "51", "余额不足", "银联返回余额不足", "更换支付方式"),
                // 拒付
                row("RC-CB-FRAUD", "CHARGEBACK", "VISA", "4863", "持卡人否认交易（欺诈）",
                        "持卡人声称未授权该笔交易", "收集 3DS 与设备指纹证据应诉"),
                row("RC-CB-PRODUCT", "CHARGEBACK", "VISA", "4855", "商品未收到或与描述不符",
                        "持卡人主张未收到货", "提供物流签收与商品描述证据")
        );
        rows.forEach(code -> {
            code.setCreatedAt(LocalDateTime.now());
            codes.insert(code);
        });
        log.info("reason_code 字典铺底 {} 条", rows.size());
    }

    private ReasonCode row(String code, String scope, String source, String sourceCode,
                           String title, String description, String advice) {
        ReasonCode rc = new ReasonCode();
        rc.setCode(code);
        rc.setScope(scope);
        rc.setSource(source);
        rc.setSourceCode(sourceCode);
        rc.setTitle(title);
        rc.setDescription(description);
        rc.setAdvice(advice);
        rc.setActive(Boolean.TRUE);
        return rc;
    }
}