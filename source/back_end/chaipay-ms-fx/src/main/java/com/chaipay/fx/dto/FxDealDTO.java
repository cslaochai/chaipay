package com.chaipay.fx.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

/**
 * 换汇成交入参。
 *
 * @param quoteNo     锁汇报价单号
 * @param amountMinor 卖出金额，最小单位
 * @param dealType    成交类型 SETTLE/SALE/BUY/SELL，空按结汇
 */
public record FxDealDTO(@NotBlank(message = "请选择锁汇报价") String quoteNo,
                        @Min(value = 1, message = "成交金额必须大于 0") long amountMinor,
                        String dealType) {
}