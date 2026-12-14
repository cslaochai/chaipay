package com.chaipay.fee.seed;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.common.util.IdGen;
import com.chaipay.fee.entity.FeeRule;
import com.chaipay.fee.entity.FeeRuleTier;
import com.chaipay.fee.mapper.FeeRuleMapper;
import com.chaipay.fee.mapper.FeeRuleTierMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/**
 * 计费规则铺底：空库首次启动灌一套能跑通的定价，避免计费页面打开是白板。
 *
 * <p>这套数字按跨境卡收单的常见结构拆：interchange（卡组织交换费，平台成本）、
 * assessment（卡组织评估费，平台成本）、markup（收单加价，商户承担）、
 * 跨境费与换汇加点（商户承担）。只做铺底，运营在页面上改完以库为准，不会覆盖。
 */
@Component
@Order(30)
public class FeeSeedData implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(FeeSeedData.class);

    private final FeeRuleMapper ruleMapper;
    private final FeeRuleTierMapper tierMapper;

    public FeeSeedData(FeeRuleMapper ruleMapper, FeeRuleTierMapper tierMapper) {
        this.ruleMapper = ruleMapper;
        this.tierMapper = tierMapper;
    }

    @Override
    public void run(ApplicationArguments args) {
        Long existing = ruleMapper.selectCount(null);
        if (existing != null && existing > 0) {
            return;
        }
        seed("INTERCHANGE", "卡组织交换费（USD）", "PLATFORM", "USD", 150, 0, 10);
        seed("ASSESSMENT", "卡组织评估费（USD）", "PLATFORM", "USD", 13, 0, 20);
        seed("MARKUP", "收单加价（USD）", "MERCHANT", "USD", 60, 0, 30);
        seed("CROSS_BORDER", "跨境处理费（USD）", "MERCHANT", "USD", 0, 100, 40);
        seed("FX_MARKUP", "换汇加点（USD）", "MERCHANT", "USD", 30, 0, 50);
        seed("PAYOUT", "出款手续费（USD）", "MERCHANT", "USD", 0, 50, 60);
        seed("INTERCHANGE", "卡组织交换费（CNY）", "PLATFORM", "CNY", 60, 0, 10);
        seed("MARKUP", "收单加价（CNY）", "MERCHANT", "CNY", 38, 0, 30);
        log.info("fee seed: 计费规则铺底完成");
    }

    /**
     * 灌一条全局规则 + 一个不封顶档位。
     *
     * @param feeType  费用类型
     * @param name     规则名称
     * @param payer    承担方
     * @param currency 币种
     * @param rateBps  费率（万分比）
     * @param fixed    固定费（分）
     * @param priority 优先级
     */
    private void seed(String feeType, String name, String payer, String currency,
                      int rateBps, long fixed, int priority) {
        FeeRule rule = new FeeRule();
        rule.setRuleNo(IdGen.next("FEE"));
        rule.setRuleName(name);
        rule.setScope("GLOBAL");
        rule.setFeeType(feeType);
        rule.setPayer(payer);
        rule.setCalcMode(rateBps > 0 ? "PERCENT" : "FIXED");
        rule.setBaseField("AMOUNT");
        rule.setCurrency(currency);
        rule.setPriority(priority);
        rule.setEffectiveFrom(LocalDateTime.now().minusDays(1));
        rule.setStatus("ENABLED");
        ruleMapper.insert(rule);

        FeeRuleTier tier = new FeeRuleTier();
        tier.setRuleNo(rule.getRuleNo());
        tier.setTierNo(1);
        tier.setFromMinor(0);
        tier.setToMinor(null);
        tier.setRateBps(rateBps > 0 ? rateBps : null);
        tier.setFixedFeeMinor(fixed > 0 ? fixed : null);
        tierMapper.insert(tier);
    }

    /** 供测试与补偿使用：按规则号取一条。 */
    public FeeRule ruleOf(String ruleNo) {
        return ruleMapper.selectOne(Wrappers.<FeeRule>lambdaQuery().eq(FeeRule::getRuleNo, ruleNo));
    }
}