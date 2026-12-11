package com.chaipay.merchant.dto;

import com.chaipay.common.base.PageParam;

/**
 * 商户列表查询条件。关键字同时匹配商户号、名称与 MCC；
 * 注册地与状态为空时不过滤。
 */
public class MerchantPageQuery extends PageParam {

    private String keyword;

    private String country;

    private String status;

    public String getKeyword() {
        return keyword;
    }

    public void setKeyword(String keyword) {
        this.keyword = keyword;
    }

    public String getCountry() {
        return country;
    }

    public void setCountry(String country) {
        this.country = country;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }
}