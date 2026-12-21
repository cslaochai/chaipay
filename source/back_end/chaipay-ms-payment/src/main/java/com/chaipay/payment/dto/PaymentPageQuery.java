package com.chaipay.payment.dto;

import com.chaipay.common.base.PageParam;

/**
 * 交易列表分页查询条件。
 *
 * <p>时间范围以小时表达：24 表示最近 24 小时、168 表示最近 7 天，0 或空表示不限时间。
 * 前端传「全部」时不再扫全表做截断，仍由分页插件在库里 LIMIT。
 */
public class PaymentPageQuery extends PageParam {

    /** 商户号，可空 */
    private String merchantNo;

    /** 支付状态，可空 */
    private String status;

    /** 最近多少小时，0 表示全部 */
    private Integer hours;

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

    public Integer getHours() {
        return hours;
    }

    public void setHours(Integer hours) {
        this.hours = hours;
    }

    public String getKeyword() {
        return keyword;
    }

    public void setKeyword(String keyword) {
        this.keyword = keyword;
    }
}
