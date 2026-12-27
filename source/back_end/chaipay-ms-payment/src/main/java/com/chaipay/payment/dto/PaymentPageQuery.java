package com.chaipay.payment.dto;

import com.chaipay.common.base.PageParam;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

/**
 * 交易列表查询条件。
 *
 * <p>时间用起止日期表达：from 当天零点起、to 次日零点止，精确到天。
 * 不再用「最近 N 小时」——运营核对的是「12 月 20 号到 22 号这几笔」，
 * 相对时间窗口对不上账，也没法把条件照抄给财务。
 */
public class PaymentPageQuery extends PageParam {

    /** 商户号，可空 */
    private String merchantNo;

    /** 支付状态，可空 */
    private String status;

    /** 起始日（含），可空；与 to 都空按今天 */
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate from;

    /** 截止日（含），可空；只给一头按单日查 */
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate to;

    /** 交易单号 / 平台单号关键字，可空 */
    private String keyword;

    public String getMerchantNo() {
        return merchantNo;
    }

    public void setMerchantNo(String merchantNo) {
        this.merchantNo = merchantNo;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public LocalDate getFrom() {
        return from;
    }

    public void setFrom(LocalDate from) {
        this.from = from;
    }

    public LocalDate getTo() {
        return to;
    }

    public void setTo(LocalDate to) {
        this.to = to;
    }

    public String getKeyword() {
        return keyword;
    }

    public void setKeyword(String keyword) {
        this.keyword = keyword;
    }
}
