package com.chaipay.payment.service;

import com.chaipay.common.enums.Enums;
import com.chaipay.fx.support.CurrencyMeta;
import com.chaipay.merchant.entity.Merchant;
import com.chaipay.payment.entity.RiskEvent;
import com.chaipay.payment.repository.RiskEventRepository;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Set;

/**
 * 收单前风控。规则都是「硬拒绝 / 升验 / 放行」三档，输出可解释理由，
 * 真实系统还会接设备指纹、IP 情报、卡 BIN 黑名单、机器学习评分。
 */
@Service
public class RiskService {

    private static final Set<String> SANCTIONED_COUNTRIES = Set.of("IR", "KP", "SY", "CU");
    private static final Set<String> HIGH_RISK_BINS = Set.of("400000", "555555");

    private final RiskEventRepository eventRepository;
    private final RiskRuleService ruleService;

    public RiskService(RiskEventRepository eventRepository, RiskRuleService ruleService) {
        this.eventRepository = eventRepository;
        this.ruleService = ruleService;
    }

    /**
     * 交易前风险评分：制裁地区与超大额直接拒绝，高风险商户/卡段/大额触发升验，其余放行。
     *
     * @param merchant    交易商户
     * @param intentNo    支付意图号
     * @param amountMinor 金额，最小单位
     * @param currency    币种
     * @param country     交易国家
     * @param cardBin     卡 BIN，非卡交易可空
     * @return 决策结果（含分数与可解释理由）
     */
    public Result evaluate(Merchant merchant, String intentNo, long amountMinor, String currency,
                           String country, String cardBin) {
        // 运营配的规则优先：命中即按规则动作出结果，不再走下面的兜底阈值
        RiskRuleService.Hit hit = ruleService.evaluate(
                new RiskRuleService.Ctx(amountMinor, currency, country, cardBin, merchant.getRiskLevel()));
        if (hit != null) {
            Enums.RiskDecision decision = switch (hit.action()) {
                case PASS -> Enums.RiskDecision.PASS;
                case REJECT -> Enums.RiskDecision.REJECT;
                case REVIEW, CHALLENGE_3DS -> Enums.RiskDecision.STEP_UP;
            };
            String reason = "规则命中[" + hit.ruleName() + "] " + hit.expression();
            if (decision == Enums.RiskDecision.PASS) {
                return new Result(decision, hit.score(), reason);
            }
            return record(merchant, intentNo, decision, hit.score(), reason);
        }

        int score = 0;
        String reason = "规则通过";

        if (merchant.getCountry() != null && SANCTIONED_COUNTRIES.contains(merchant.getCountry().toUpperCase())) {
            return reject(merchant, intentNo, 100, "商户注册地命中制裁名单：" + merchant.getCountry());
        }
        if (country != null && SANCTIONED_COUNTRIES.contains(country.toUpperCase())) {
            return reject(merchant, intentNo, 100, "交易国家命中制裁名单：" + country);
        }

        long highValueThreshold = 50_000L * (long) Math.pow(10, CurrencyMeta.decimals(currency));
        if (amountMinor > highValueThreshold) {
            return reject(merchant, intentNo, 90, "单笔金额超过 50,000 " + currency + " 上限");
        }

        if (merchant.getRiskLevel() == com.chaipay.common.enums.Enums.RiskLevel.HIGH) {
            score += 40;
            reason = "商户风险等级为高风险，强制升验";
            return stepUp(merchant, intentNo, score, reason);
        }

        if (cardBin != null && HIGH_RISK_BINS.contains(cardBin)) {
            score += 35;
            reason = "卡 BIN " + cardBin + " 命中高风险测试段，触发 3DS";
            return stepUp(merchant, intentNo, score, reason);
        }

        long stepUpThreshold = 5_000L * (long) Math.pow(10, CurrencyMeta.decimals(currency));
        if (amountMinor > stepUpThreshold) {
            score += 20;
            reason = "金额超过 5,000 " + currency + "，按 SCA 要求升验";
            return stepUp(merchant, intentNo, score, reason);
        }

        return new Result(Enums.RiskDecision.PASS, score, reason);
    }

    private Result reject(Merchant merchant, String intentNo, int score, String reason) {
        return record(merchant, intentNo, Enums.RiskDecision.REJECT, score, reason);
    }

    private Result stepUp(Merchant merchant, String intentNo, int score, String reason) {
        return record(merchant, intentNo, Enums.RiskDecision.STEP_UP, score, reason);
    }

    /** 命中即落一条风险事件：放行不落库，升验与拒绝都要留痕 */
    private Result record(Merchant merchant, String intentNo, Enums.RiskDecision decision,
                          int score, String reason) {
        RiskEvent event = new RiskEvent();
        event.setMerchantNo(merchant.getMerchantNo());
        event.setIntentNo(intentNo);
        event.setDecision(decision);
        event.setReason(reason);
        event.setScore(score);
        eventRepository.save(event);
        return new Result(decision, score, reason);
    }

    /** 最近 50 条风控事件。 */
    public List<RiskEvent> recent() {
        return eventRepository.findTop50ByOrderByIdDesc();
    }

    /**
     * 命中记录查询。只记「升验 / 拒绝」，放行不落库——真实系统也不会把每笔正常交易都写进风险表，
     * 那样一天几百万行，查起来没有意义。
     */
    public List<RiskEvent> events(String merchantNo, String decision, int limit) {
        Enums.RiskDecision parsed = null;
        if (decision != null && !decision.isBlank()) {
            try {
                parsed = Enums.RiskDecision.valueOf(decision.trim().toUpperCase());
            } catch (IllegalArgumentException e) {
                return List.of();
            }
        }
        return eventRepository.findRecent(merchantNo, parsed, Math.max(1, Math.min(500, limit)));
    }

    /**
     * 命中记录分页。参数非法时返回空页，不抛异常打断页面。
     *
     * @param merchantNo 商户号，可空
     * @param decision   决策，可空
     * @param pageNum    页码，从 1 开始
     * @param pageSize   每页条数
     * @return 分页结果
     */
    public com.chaipay.common.base.PageResult<RiskEvent> page(String merchantNo, String decision,
                                                              int pageNum, int pageSize) {
        Enums.RiskDecision parsed = null;
        if (decision != null && !decision.isBlank()) {
            try {
                parsed = Enums.RiskDecision.valueOf(decision.trim().toUpperCase());
            } catch (IllegalArgumentException e) {
                return new com.chaipay.common.base.PageResult<>(List.of(), 0, pageNum, pageSize, 0);
            }
        }
        int size = Math.max(1, Math.min(200, pageSize));
        int no = Math.max(1, pageNum);
        com.baomidou.mybatisplus.extension.plugins.pagination.Page<RiskEvent> page =
                new com.baomidou.mybatisplus.extension.plugins.pagination.Page<>(no, size);
        return com.chaipay.common.base.PageResult.of(eventRepository.pageRecent(merchantNo, parsed, page));
    }

    /**
     * 风控汇总计数。
     *
     * @return total 命中总数、stepUp 升验数、reject 拒绝数
     */
    public java.util.Map<String, Long> summary() {
        long total = 0;
        long stepUp = 0;
        long reject = 0;
        for (java.util.Map<String, Object> row : eventRepository.countByDecision()) {
            long cnt = ((Number) row.get("cnt")).longValue();
            total += cnt;
            String decision = String.valueOf(row.get("decision"));
            if ("STEP_UP".equals(decision)) {
                stepUp = cnt;
            } else if ("REJECT".equals(decision)) {
                reject = cnt;
            }
        }
        return java.util.Map.of("total", total, "stepUp", stepUp, "reject", reject);
    }

    /**
     * 风控决策结果。
     *
     * @param decision 决策：PASS / STEP_UP / REJECT
     * @param score    风险分数，越大越危险
     * @param reason   可解释理由
     */
    public record Result(Enums.RiskDecision decision, int score, String reason) {
    }
}
