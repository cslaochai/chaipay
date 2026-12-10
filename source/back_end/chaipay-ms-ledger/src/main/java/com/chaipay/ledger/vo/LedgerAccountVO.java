package com.chaipay.ledger.vo;

/**
 * 科目视图。
 *
 * @param accountNo    科目编码，对账按它匹配
 * @param name         科目名称
 * @param type         科目类型
 * @param currency     币种
 * @param balanceMinor 当前余额，最小单位
 */
public record LedgerAccountVO(
        String accountNo,
        String name,
        String type,
        String currency,
        long balanceMinor) {
}