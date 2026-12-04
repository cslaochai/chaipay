package com.corridor.risk;

import com.corridor.common.Enums;
import com.corridor.fx.CurrencyMeta;
import com.corridor.merchant.Merchant;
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

    public Result evaluate(Merchant merchant, long amountMinor, String currency, String country, String cardBin) {
        int score = 0;
        String reason = "规则通过";

        if (merchant.getCountry() != null && SANCTIONED_COUNTRIES.contains(merchant.getCountry().toUpperCase())) {
            return reject(merchant, 100, "商户注册地命中制裁名单：" + merchant.getCountry());
        }
        if (country != null && SANCTIONED_COUNTRIES.contains(country.toUpperCase())) {
            return reject(merchant, 100, "交易国家命中制裁名单：" + country);
        }

        long highValueThreshold = 50_000L * (long) Math.pow(10, CurrencyMeta.decimals(currency));
        if (amountMinor > highValueThreshold) {
            return reject(merchant, 90, "单笔金额超过 50,000 " + currency + " 上限");
        }

        if (merchant.getRiskLevel() != null && "HIGH".equalsIgnoreCase(merchant.getRiskLevel())) {
            score += 40;
            reason = "商户风险等级 HIGH，强制升验";
            return stepUp(merchant, score, reason);
        }

        if (cardBin != null && HIGH_RISK_BINS.contains(cardBin)) {
            score += 35;
            reason = "卡 BIN " + cardBin + " 命中高风险测试段，触发 3DS";
            return stepUp(merchant, score, reason);
        }

        long stepUpThreshold = 5_000L * (long) Math.pow(10, CurrencyMeta.decimals(currency));
        if (amountMinor > stepUpThreshold) {
            score += 20;
            reason = "金额超过 5,000 " + currency + "，按 SCA 要求升验";
            return stepUp(merchant, score, reason);
        }

        return new Result(Enums.RiskDecision.PASS, score, reason);
    }

    private Result reject(Merchant merchant, int score, String reason) {
        RiskEvent event = new RiskEvent();
        event.setMerchantNo(merchant.getMerchantNo());
        event.setDecision(Enums.RiskDecision.REJECT);
        event.setReason(reason);
        event.setScore(score);
        eventRepository.save(event);
        return new Result(Enums.RiskDecision.REJECT, score, reason);
    }

    private Result stepUp(Merchant merchant, int score, String reason) {
        RiskEvent event = new RiskEvent();
        event.setMerchantNo(merchant.getMerchantNo());
        event.setDecision(Enums.RiskDecision.STEP_UP);
        event.setReason(reason);
        event.setScore(score);
        eventRepository.save(event);
        return new Result(Enums.RiskDecision.STEP_UP, score, reason);
    }

    public List<RiskEvent> recent() {
        return eventRepository.findTop50ByOrderByIdDesc();
    }

    public record Result(Enums.RiskDecision decision, int score, String reason) {
    }
}
