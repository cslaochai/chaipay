package com.chaipay.payment.dto;

import java.util.List;

/**
 * 路由决策结果：选中的通道、得分、可读理由，以及全部候选的明细。
 *
 * @param strategy    使用的路由策略
 * @param channelCode 选中的通道编码
 * @param channelName 选中的通道名称
 * @param score       综合得分
 * @param reason      人可读的决策理由
 * @param candidates  全部候选及其落选原因
 */
public record RouteDecisionDTO(String strategy, String channelCode, String channelName,
                               double score, String reason, List<CandidateScoreDTO> candidates) {
}
