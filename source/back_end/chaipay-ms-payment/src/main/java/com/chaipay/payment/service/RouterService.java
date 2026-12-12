package com.chaipay.payment.service;

import com.chaipay.channel.entity.Channel;
import com.chaipay.channel.repository.ChannelRepository;
import com.chaipay.common.enums.Enums;
import com.chaipay.common.exception.BizException;
import com.chaipay.payment.dto.CandidateScoreDTO;
import com.chaipay.payment.dto.RouteDecisionDTO;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

/**
 * 智能路由。硬条件过滤 + 加权评分，两条线分开：
 * 1) 币种/国家/状态/熔断/本次已失败，属于「资格」，不参与打分；
 * 2) 成功率、成本、优先级属于「偏好」，按策略调权重。
 * 这样策略可以热切换，而不会把不合格通道误选进来。
 */
@Service
public class RouterService {

    private final ChannelRepository channelRepository;

    public RouterService(ChannelRepository channelRepository) {
        this.channelRepository = channelRepository;
    }

    /**
     * 选通道：先按硬条件过滤出「有资格」的通道，再按策略加权打分取最高分。
     *
     * @param currency        交易币种
     * @param country         交易国家
     * @param strategy        路由策略
     * @param excludeChannels 本次已失败、需要排除的通道
     * @return 路由决策（含候选明细，便于解释为什么选它）
     */
    public RouteDecisionDTO route(String currency, String country, Enums.RouteStrategy strategy, Set<String> excludeChannels) {
        List<CandidateScoreDTO> scored = new ArrayList<>();
        List<Channel> eligible = new ArrayList<>();

        for (Channel channel : channelRepository.findAllByOrderByPriorityDesc()) {
            String reject = null;
            if (channel.getStatus() != Enums.ChannelStatus.ACTIVE) {
                reject = "通道状态为 " + channel.getStatus();
            } else if (channel.isCircuitOpen()) {
                reject = "熔断中";
            } else if (!channel.routingAllowed()) {
                reject = "专属产品通道，不参与通用路由";
            } else if (!channel.supportsCurrency(currency)) {
                reject = "不支持币种 " + currency;
            } else if (!channel.supportsCountry(country)) {
                reject = "不支持国家 " + country;
            } else if (excludeChannels != null && excludeChannels.contains(channel.getCode())) {
                reject = "本次已尝试且失败";
            }

            if (reject != null) {
                scored.add(new CandidateScoreDTO(channel.getCode(), channel.getName(), 0,
                        channel.getAuthRate(), channel.getCostBps(), channel.getPriority(), false, reject));
                continue;
            }
            double score = score(channel, strategy);
            scored.add(new CandidateScoreDTO(channel.getCode(), channel.getName(), score,
                    channel.getAuthRate(), channel.getCostBps(), channel.getPriority(), true, null));
            eligible.add(channel);
        }

        if (eligible.isEmpty()) {
            throw new BizException(HttpStatus.SERVICE_UNAVAILABLE,
                    "无可用通道：currency=" + currency + ", country=" + country);
        }

        Channel best = eligible.stream()
                .max(Comparator.comparingDouble(c -> score(c, strategy)))
                .orElseThrow();

        scored.sort(Comparator.comparingDouble(CandidateScoreDTO::score).reversed());
        String reason = String.format(
                "策略=%s，评分 %.3f：成功率 %.1f%%、成本 %dbps、优先级 %d；候选 %d 个，可用 %d 个",
                strategy, score(best, strategy), best.getAuthRate() * 100, best.getCostBps(),
                best.getPriority(), scored.size(), eligible.size());

        return new RouteDecisionDTO(strategy.name(), best.getCode(), best.getName(),
                score(best, strategy), reason, scored);
    }

    /** 单条通道的综合得分：成功率、成本、优先级三项按策略权重加权。 */
    private double score(Channel channel, Enums.RouteStrategy strategy) {
        double[] w = weights(strategy);
        double authScore = Math.min(1.0, channel.getAuthRate());
        double costScore = 1 - Math.min(channel.getCostBps(), 300) / 300.0;
        double priorityScore = Math.min(channel.getPriority(), 10) / 10.0;
        return authScore * w[0] + costScore * w[1] + priorityScore * w[2];
    }

    /** 各策略对应的权重三元组：成功率、成本、优先级。 */
    private double[] weights(Enums.RouteStrategy strategy) {
        return switch (strategy) {
            case COST_FIRST -> new double[]{0.15, 0.70, 0.15};
            case SUCCESS_RATE_FIRST -> new double[]{0.70, 0.15, 0.15};
            case PRIORITY_FIRST -> new double[]{0.15, 0.15, 0.70};
            default -> new double[]{0.45, 0.30, 0.25};
        };
    }
}
