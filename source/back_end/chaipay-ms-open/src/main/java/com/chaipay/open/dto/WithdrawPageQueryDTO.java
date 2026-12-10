package com.chaipay.open.dto;

import com.chaipay.common.base.PageParam;

/** 提现单分页查询。accountNo 为空表示查全部 */
public class WithdrawPageQueryDTO extends PageParam {

    private String accountNo;

    public String getAccountNo() {
        return accountNo;
    }

    public void setAccountNo(String accountNo) {
        this.accountNo = accountNo;
    }
}
