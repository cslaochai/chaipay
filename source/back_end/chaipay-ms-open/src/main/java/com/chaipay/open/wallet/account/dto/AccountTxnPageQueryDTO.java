package com.chaipay.open.wallet.account.dto;

import com.chaipay.common.base.PageParam;

/** 账户流水分页查询。accountNo 由路径参数带入，其余走继承来的分页字段 */
public class AccountTxnPageQueryDTO extends PageParam {

    private String accountNo;

    public String getAccountNo() {
        return accountNo;
    }

    public void setAccountNo(String accountNo) {
        this.accountNo = accountNo;
    }
}
