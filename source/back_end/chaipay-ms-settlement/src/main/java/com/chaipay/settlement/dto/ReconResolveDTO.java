package com.chaipay.settlement.dto;

/** 对账差异处理入参：remark 会落到处理记录里，说明这笔差异为什么这么结 */
public record ReconResolveDTO(String remark) {
}
