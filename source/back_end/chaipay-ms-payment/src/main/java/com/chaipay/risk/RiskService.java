package com.chaipay.risk;

import com.chaipay.common.Enums;
import com.chaipay.fx.CurrencyMeta;
import com.chaipay.merchant.Merchant;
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

    public RiskService(RiskEventRepository eventRepository) {
        this.eventRepository = eventRepository;
    }

    public Result evaluate(Merchant merchant, String intentNo, long amountMinor, String currency,
                           String country, String cardBin) {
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

        if (merchant.getRiskLevel() != null && "HIGH".equalsIgnoreCase(merchant.getRiskLevel())) {
            score += 40;
            reason = "商户风险等级 HIGH，强制升验";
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
        RiskEvent event = new RiskEvent();
        event.setMerchantNo(merchant.getMerchantNo());
        event.setIntentNo(intentNo);
        event.setDecision(Enums.RiskDecision.REJECT);
        event.setReason(reason);
        event.setScore(score);
        eventRepository.save(event);
        return new Result(Enums.RiskDecision.REJECT, score, reason);
    }

    private Result stepUp(Merchant merchant, String intentNo, int score, String reason) {
        RiskEvent event = new RiskEvent();
        event.setMerchantNo(merchant.getMerchantNo());
        event.setIntentNo(intentNo);
        event.setDecision(Enums.RiskDecision.STEP_UP);
        event.setReason(reason);
        event.setScore(score);
        eventRepository.save(event);
        return new Result(Enums.RiskDecision.STEP_UP, score, reason);
    }

    public List<RiskEvent> recent() {
        return eventRepository.findTop50ByOrderByIdDesc();
    }

    /**
     * 命中记录查询。只记「升验 / 拒绝」，放行不落库——真实系统也不会把每笔正常交易都写进风险表，
     * 那样一天几百万行，查起来没有意义。
     */
    public List<RiskEvent> events(String merchantNo, String decision, int limit) {
        List<RiskEvent> source = (merchantNo == null || merchantNo.isBlank())
                ? eventRepository.findAllByOrderByIdDesc()
                : eventRepository.findByMerchantNoOrderByIdDesc(merchantNo);
        int max = Math.max(1, Math.min(500, limit));
        return source.stream()
                .filter(e -> decision == null || decision.isBlank()
                        || e.getDecision().name().equalsIgnoreCase(decision))
                .limit(max)
                .toList();
    }

    public java.util.Map<String, Long> summary() {
        List<RiskEvent> all = eventRepository.findAllByOrderByIdDesc();
        long stepUp = all.stream().filter(e -> e.getDecision() == Enums.RiskDecision.STEP_UP).count();
        long reject = all.stream().filter(e -> e.getDecision() == Enums.RiskDecision.REJECT).count();
        return java.util.Map.of("total", (long) all.size(), "stepUp", stepUp, "reject", reject);
    }

    public record Result(Enums.RiskDecision decision, int score, String reason) {
    }
}
