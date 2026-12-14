package com.chaipay.settlement.split.dto;

import lombok.Data;

import java.util.List;

/** 建规则入参：一次把接收方也带上，避免分两次调用。 */
@Data
public class SplitRuleDTO {

    /** 商户号。 */
    private String merchantNo;

    /** 规则名称。 */
    private String ruleName;

    /** 分账基数：GROSS / NET。 */
    private String basis = "GROSS";

    /** 接收方列表。 */
    private List<Receiver> receivers;

    /** 接收方。 */
    @Data
    public static class Receiver {
        /** 接收方编号。 */
        private String receiverNo;
        /** 接收方名称。 */
        private String receiverName;
        /** PLATFORM / SUPPLIER / AGENT。 */
        private String receiverType = "SUPPLIER";
        /** 结算账户号。 */
        private String settleAccountNo;
        /** 万分比。 */
        private Integer ratioBp = 0;
        /** 固定金额（分）。 */
        private Long fixedMinor = 0L;
        /** 摊分顺序。 */
        private Integer sortNo = 1;
    }
}