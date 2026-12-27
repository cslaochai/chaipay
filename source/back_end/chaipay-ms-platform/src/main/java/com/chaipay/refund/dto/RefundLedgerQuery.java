package com.chaipay.refund.dto;

import com.chaipay.common.base.PageParam;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

/**
 * 退款台账查询条件。
 *
 * <p>时间按「哪天到哪天」给，精确到天；不给就按今天，跨度上限由 {@code DateWindow} 收口。
 */
public class RefundLedgerQuery extends PageParam {

    /** 起始日（含），可空 */
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate from;

    /** 截止日（含），可空 */
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate to;

    /** 商户号，可空 */
    private String merchantNo;

    /** 退款单号，精确匹配，可空 */
    private String refundNo;

    /** 原交易号，精确匹配，可空 */
    private String intentNo;

    /** 归一化状态：SUCCEEDED / CREATED / FAILED，可空 */
    private String status;

    /** 来源：PLATFORM（平台代客）/ MERCHANT（商户自主），可空 */
    private String source;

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

    public String getMerchantNo() {
        return merchantNo;
    }

    public void setMerchantNo(String merchantNo) {
        this.merchantNo = merchantNo;
    }

    public String getRefundNo() {
        return refundNo;
    }

    public void setRefundNo(String refundNo) {
        this.refundNo = refundNo;
    }

    public String getIntentNo() {
        return intentNo;
    }

    public void setIntentNo(String intentNo) {
        this.intentNo = intentNo;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getSource() {
        return source;
    }

    public void setSource(String source) {
        this.source = source;
    }
}
