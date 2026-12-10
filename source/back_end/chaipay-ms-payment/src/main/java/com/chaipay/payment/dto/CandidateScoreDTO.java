package com.chaipay.payment.dto;

/**
 * 一个候选通道的完整评分明细。面试时最有说服力的不是「选了谁」，
 * 而是「为什么是它、其他为什么落选」——所以落选原因也要落库展示。
 */
public record CandidateScoreDTO(String channelCode, String channelName, double score,
                                double authRate, int costBps, int priority,
                             boolean eligible, String rejectReason) {
}
