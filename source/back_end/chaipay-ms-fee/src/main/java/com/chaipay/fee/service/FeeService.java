package com.chaipay.fee.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.chaipay.common.exception.BizException;
import com.chaipay.common.util.IdGen;
import com.chaipay.fee.dto.FeeQuoteDTO;
import com.chaipay.fee.dto.FeeRuleDTO;
import com.chaipay.fee.entity.FeeBill;
import com.chaipay.fee.entity.FeeDetail;
import com.chaipay.fee.entity.FeeRule;
import com.chaipay.fee.entity.FeeRuleTier;
import com.chaipay.fee.entity.PricingSnapshot;
import com.chaipay.fee.mapper.FeeBillMapper;
import com.chaipay.fee.mapper.FeeDetailMapper;
import com.chaipay.fee.mapper.FeeRuleMapper;
import com.chaipay.fee.mapper.FeeRuleTierMapper;
import com.chaipay.fee.mapper.FeeStatMapper;
import com.chaipay.fee.mapper.PricingSnapshotMapper;
import com.chaipay.fee.vo.FeeQuoteVO;
import com.chaipay.payment.entity.PaymentIntent;
import com.chaipay.payment.repository.PaymentIntentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 计费引擎。
 *
 * <p>三件事按顺序发生：命中规则（范围 + 费用类型 + 有效期）、算钱（比例 / 固定 / 阶梯）、留痕（快照 + 明细）。
 * 规则命中的顺序是「越具体越优先」，商户级压通道级、通道级压全局，同级再按 priority 从小到大。
 * 这个顺序不能反：反了就会出现商户专属费率被全局费率顶掉，商务谈下来的价执行不了。
 */
@Service
public class FeeService {

    private static final Logger log = LoggerFactory.getLogger(FeeService.class);

    /** 一次补定价最多处理的单量，避免定时任务在大表上长跑。 */
    private static final int PRICING_BATCH = 200;

    private final FeeRuleMapper ruleMapper;
    private final FeeRuleTierMapper tierMapper;
    private final PricingSnapshotMapper snapshotMapper;
    private final FeeDetailMapper detailMapper;
    private final FeeBillMapper billMapper;
    private final FeeStatMapper statMapper;
    private final PaymentIntentRepository intents;

    public FeeService(FeeRuleMapper ruleMapper, FeeRuleTierMapper tierMapper,
                      PricingSnapshotMapper snapshotMapper, FeeDetailMapper detailMapper,
                      FeeBillMapper billMapper, FeeStatMapper statMapper,
                      PaymentIntentRepository intents) {
        this.ruleMapper = ruleMapper;
        this.tierMapper = tierMapper;
        this.snapshotMapper = snapshotMapper;
        this.detailMapper = detailMapper;
        this.billMapper = billMapper;
        this.statMapper = statMapper;
        this.intents = intents;
    }

    // ------------------------------------------------------------ 规则维护

    /** 规则列表，按「范围 + 优先级」排，便于运营看清谁先命中。 */
    public List<FeeRule> listRules(String feeType) {
        return ruleMapper.selectList(Wrappers.<FeeRule>lambdaQuery()
                .eq(feeType != null && !feeType.isBlank(), FeeRule::getFeeType, feeType)
                .orderByAsc(FeeRule::getPriority)
                .orderByAsc(FeeRule::getRuleNo));
    }

    /** 单条规则。 */
    public FeeRule getRule(String ruleNo) {
        FeeRule rule = ruleMapper.selectOne(Wrappers.<FeeRule>lambdaQuery().eq(FeeRule::getRuleNo, ruleNo));
        if (rule == null) {
            throw new BizException("计费规则不存在：" + ruleNo);
        }
        return rule;
    }

    /** 规则下的阶梯档位，按档位序号升序。 */
    public List<FeeRuleTier> tiersOf(String ruleNo) {
        return tierMapper.selectList(Wrappers.<FeeRuleTier>lambdaQuery()
                .eq(FeeRuleTier::getRuleNo, ruleNo)
                .orderByAsc(FeeRuleTier::getTierNo));
    }

    /**
     * 新建或更新规则，规则头与档位同一事务。
     *
     * <p>改价不删档位重建会留下孤儿行，所以这里整组替换：先按规则号删旧档，再插新档。
     *
     * @param dto 规则入参
     * @return 落库后的规则
     */
    @Transactional
    public FeeRule saveRule(FeeRuleDTO dto) {
        if (dto.ruleName() == null || dto.ruleName().isBlank()) {
            throw new BizException("规则名称不能为空");
        }
        if (dto.tiers() == null || dto.tiers().isEmpty()) {
            throw new BizException("至少配置一个阶梯档位，否则这条规则算不出费用");
        }
        FeeRule rule = dto.ruleNo() == null || dto.ruleNo().isBlank()
                ? new FeeRule()
                : getRule(dto.ruleNo());
        if (rule.getRuleNo() == null) {
            rule.setRuleNo(IdGen.next("FEE"));
        }
        rule.setRuleName(dto.ruleName().trim());
        rule.setScope(dto.scope() == null || dto.scope().isBlank() ? "GLOBAL" : dto.scope());
        rule.setScopeRef("GLOBAL".equals(rule.getScope()) ? null : dto.scopeRef());
        rule.setFeeType(dto.feeType());
        rule.setPayer(dto.payer() == null ? "MERCHANT" : dto.payer());
        rule.setCalcMode(dto.calcMode() == null ? "PERCENT" : dto.calcMode());
        rule.setBaseField(dto.baseField() == null ? "AMOUNT" : dto.baseField());
        rule.setCurrency(dto.currency());
        rule.setPriority(dto.priority() == null ? 100 : dto.priority());
        rule.setEffectiveFrom(dto.effectiveFrom() == null ? LocalDateTime.now() : dto.effectiveFrom());
        rule.setEffectiveTo(dto.effectiveTo());
        rule.setStatus(dto.status() == null ? "ENABLED" : dto.status());
        if (rule.getId() == null) {
            ruleMapper.insert(rule);
        } else {
            ruleMapper.updateById(rule);
        }

        tierMapper.delete(Wrappers.<FeeRuleTier>lambdaQuery().eq(FeeRuleTier::getRuleNo, rule.getRuleNo()));
        for (FeeRuleDTO.TierDTO t : dto.tiers()) {
            FeeRuleTier tier = new FeeRuleTier();
            tier.setRuleNo(rule.getRuleNo());
            tier.setTierNo(t.tierNo());
            tier.setFromMinor(t.fromMinor());
            tier.setToMinor(t.toMinor());
            tier.setRateBps(t.rateBps());
            tier.setFixedFeeMinor(t.fixedFeeMinor());
            tierMapper.insert(tier);
        }
        return rule;
    }

    /** 启用/停用规则：停用后存量快照不受影响，新交易不再命中。 */
    public FeeRule toggle(String ruleNo) {
        FeeRule rule = getRule(ruleNo);
        rule.setStatus("ENABLED".equals(rule.getStatus()) ? "DISABLED" : "ENABLED");
        ruleMapper.updateById(rule);
        return rule;
    }

    // ------------------------------------------------------------ 计费

    /**
     * 试算：不落库，回答「这笔收多少、成本多少、赚多少」。
     *
     * @param dto 试算入参
     * @return 逐项构成与合计
     */
    public FeeQuoteVO quote(FeeQuoteDTO dto) {
        if (dto.amountMinor() <= 0) {
            throw new BizException("试算金额必须大于 0");
        }
        Map<String, Hit> hits = resolve(dto.merchantNo(), dto.channelCode(), dto.paymentMethod(),
                dto.currency(), LocalDateTime.now());
        List<FeeQuoteVO.Component> components = new ArrayList<>();
        long merchantFee = 0;
        long cost = 0;
        for (Hit hit : hits.values()) {
            Calc calc = calc(hit.rule, hit.tiers, dto.amountMinor());
            components.add(new FeeQuoteVO.Component(hit.rule.getFeeType(), hit.rule.getPayer(),
                    hit.rule.getRuleNo(), hit.rule.getCalcMode(), calc.rateBps, calc.fixedMinor, calc.feeMinor));
            if ("MERCHANT".equals(hit.rule.getPayer())) {
                merchantFee += calc.feeMinor;
            } else if ("PLATFORM".equals(hit.rule.getPayer())) {
                cost += calc.feeMinor;
            }
        }
        int effectiveBps = dto.amountMinor() == 0 ? 0
                : (int) Math.round(merchantFee * 10000.0 / dto.amountMinor());
        return new FeeQuoteVO(dto.currency(), merchantFee, cost, merchantFee - cost, effectiveBps, components);
    }

    /**
     * 给一笔已请款的交易定价：写快照 + 拆明细，幂等（快照已存在则直接返回）。
     *
     * <p>商户费直接采信支付域已收的钱（intent.feeMinor），这里只补「成本侧」和「构成」，
     * 不去重算商户应扣金额——账已经记了，计费域再改一次就是两套口径。
     *
     * @param intent 支付意图
     * @return 定价快照
     */
    @Transactional
    public PricingSnapshot price(PaymentIntent intent) {
        PricingSnapshot exists = snapshotMapper.selectOne(Wrappers.<PricingSnapshot>lambdaQuery()
                .eq(PricingSnapshot::getIntentNo, intent.getIntentNo()).last("LIMIT 1"));
        if (exists != null) {
            return exists;
        }
        FeeQuoteDTO dto = new FeeQuoteDTO(intent.getMerchantNo(), intent.getChannelCode(),
                intent.getPaymentMethod(), intent.getAmountMinor(), intent.getCurrency(), null);
        FeeQuoteVO quote = quote(dto);

        PricingSnapshot snapshot = new PricingSnapshot();
        snapshot.setSnapshotNo(IdGen.next("PSN"));
        snapshot.setIntentNo(intent.getIntentNo());
        snapshot.setMerchantNo(intent.getMerchantNo());
        snapshot.setPlanNo(quote.components().isEmpty() ? null : quote.components().getFirst().ruleNo());
        snapshot.setScheme(null);
        snapshot.setCardType(intent.getPaymentMethod());
        snapshot.setRegion(intent.getCountry());
        snapshot.setGrossMinor(intent.getAmountMinor());
        snapshot.setCurrency(intent.getCurrency());
        snapshot.setMerchantFeeMinor(intent.getFeeMinor() > 0 ? intent.getFeeMinor() : quote.merchantFeeMinor());
        snapshot.setPlatformCostMinor(quote.platformCostMinor());
        snapshot.setRevenueMinor(Math.max(0, snapshot.getMerchantFeeMinor() - snapshot.getPlatformCostMinor()));
        snapshot.setFxRate(intent.getFxRate());
        snapshot.setPricedAt(LocalDateTime.now());
        snapshotMapper.insert(snapshot);

        LocalDate chargeDate = intent.getCapturedAt() == null
                ? LocalDate.now() : intent.getCapturedAt().toLocalDate();
        for (FeeQuoteVO.Component c : quote.components()) {
            FeeDetail detail = new FeeDetail();
            detail.setFeeNo(IdGen.next("FED"));
            detail.setBizType("CAPTURE");
            detail.setRefNo(intent.getIntentNo());
            detail.setIntentNo(intent.getIntentNo());
            detail.setMerchantNo(intent.getMerchantNo());
            detail.setChannelCode(intent.getChannelCode());
            detail.setFeeType(c.feeType());
            detail.setPayer(c.payer());
            detail.setCalcBaseMinor(intent.getAmountMinor());
            detail.setRateBps(c.rateBps());
            detail.setFixedFeeMinor(c.fixedMinor());
            detail.setFeeMinor(c.feeMinor());
            detail.setCurrency(intent.getCurrency());
            detail.setSettleCurrency(intent.getSettleCurrency());
            detail.setChargeDate(chargeDate);
            detail.setStatus("CONFIRMED");
            detailMapper.insert(detail);
        }
        return snapshot;
    }

    /**
     * 补定价任务：已请款但还没有快照的单，每两分钟补一次。
     *
     * <p>放在定时任务而不是请款链路里，是因为计费故障不该把收款堵住：
     * 收款是硬需求，计费可以晚几秒。
     */
    @Scheduled(fixedDelay = 120_000, initialDelay = 30_000)
    public void pricePending() {
        List<PaymentIntent> candidates = intents.selectList(Wrappers.<PaymentIntent>lambdaQuery()
                .isNotNull(PaymentIntent::getCapturedAt)
                .in(PaymentIntent::getStatus, List.of("CAPTURED", "PARTIALLY_REFUNDED", "REFUNDED"))
                .orderByDesc(PaymentIntent::getId)
                .last("LIMIT " + PRICING_BATCH));
        int priced = 0;
        for (PaymentIntent intent : candidates) {
            try {
                Long exists = snapshotMapper.selectCount(Wrappers.<PricingSnapshot>lambdaQuery()
                        .eq(PricingSnapshot::getIntentNo, intent.getIntentNo()));
                if (exists != null && exists > 0) {
                    continue;
                }
                price(intent);
                priced++;
            } catch (Exception e) {
                log.warn("补定价失败 intentNo={}：{}", intent.getIntentNo(), e.getMessage());
            }
        }
        if (priced > 0) {
            log.info("计费补定价完成，本次处理 {} 笔", priced);
        }
    }

    // ------------------------------------------------------------ 明细与账单

    /** 费用明细分页：条件全部下推，账期内可能几十万行。 */
    public Page<FeeDetail> pageDetails(String merchantNo, LocalDate from, LocalDate to, String feeType,
                                       int page, int size) {
        return detailMapper.selectPage(
                new Page<>(Math.max(1, page), Math.max(1, Math.min(200, size))),
                Wrappers.<FeeDetail>lambdaQuery()
                        .eq(merchantNo != null && !merchantNo.isBlank(), FeeDetail::getMerchantNo, merchantNo)
                        .ge(from != null, FeeDetail::getChargeDate, from)
                        .le(to != null, FeeDetail::getChargeDate, to)
                        .eq(feeType != null && !feeType.isBlank(), FeeDetail::getFeeType, feeType)
                        .orderByDesc(FeeDetail::getId));
    }

    /** 某笔交易的费用构成，商户申诉时按单号还原。 */
    public List<FeeDetail> detailsOfIntent(String intentNo) {
        return detailMapper.selectList(Wrappers.<FeeDetail>lambdaQuery()
                .eq(FeeDetail::getIntentNo, intentNo)
                .orderByAsc(FeeDetail::getFeeType));
    }

    /**
     * 生成商户周期账单：同一商户同一周期重复生成会覆盖旧账单，避免同月两张。
     *
     * @param merchantNo 商户号
     * @param from       周期起（含）
     * @param to         周期止（含）
     * @return 账单
     */
    @Transactional
    public FeeBill generateBill(String merchantNo, LocalDate from, LocalDate to) {
        if (merchantNo == null || merchantNo.isBlank()) {
            throw new BizException("商户号不能为空");
        }
        LocalDateTime start = from.atStartOfDay();
        LocalDateTime end = to.plusDays(1).atStartOfDay();
        long gross = statMapper.sumGross(merchantNo, start, end);
        long refund = statMapper.sumRefunded(merchantNo, start, end);
        int count = statMapper.countCaptured(merchantNo, start, end);
        long fee = detailMapper.sumFee(merchantNo, from, to, "MERCHANT");
        String currency = statMapper.latestCurrency(merchantNo);
        if (currency == null) {
            currency = "USD";
        }

        FeeBill bill = billMapper.selectOne(Wrappers.<FeeBill>lambdaQuery()
                .eq(FeeBill::getMerchantNo, merchantNo)
                .eq(FeeBill::getPeriodStart, from)
                .eq(FeeBill::getPeriodEnd, to)
                .last("LIMIT 1"));
        if (bill == null) {
            bill = new FeeBill();
            bill.setBillNo(IdGen.next("FBL"));
            bill.setMerchantNo(merchantNo);
            bill.setPeriodStart(from);
            bill.setPeriodEnd(to);
        }
        bill.setCurrency(currency);
        bill.setBizCount(count);
        bill.setGrossMinor(gross);
        bill.setRefundMinor(refund);
        bill.setChargebackMinor(0);
        bill.setFeeMinor(fee);
        bill.setFxCostMinor(0);
        bill.setAdjustMinor(0);
        bill.setNetMinor(gross - refund - bill.getChargebackMinor() - fee - bill.getFxCostMinor() + bill.getAdjustMinor());
        bill.setStatus("GENERATED");
        if (bill.getId() == null) {
            billMapper.insert(bill);
        } else {
            billMapper.updateById(bill);
        }
        return bill;
    }

    /** 账单列表，新账在前。 */
    public List<FeeBill> listBills(String merchantNo) {
        return billMapper.selectList(Wrappers.<FeeBill>lambdaQuery()
                .eq(merchantNo != null && !merchantNo.isBlank(), FeeBill::getMerchantNo, merchantNo)
                .orderByDesc(FeeBill::getPeriodEnd)
                .last("LIMIT 200"));
    }

    /** 定价快照列表：最近 200 条，按定价时间倒序。 */
    public List<PricingSnapshot> recentSnapshots(String merchantNo) {
        return snapshotMapper.selectList(Wrappers.<PricingSnapshot>lambdaQuery()
                .eq(merchantNo != null && !merchantNo.isBlank(), PricingSnapshot::getMerchantNo, merchantNo)
                .orderByDesc(PricingSnapshot::getId)
                .last("LIMIT 200"));
    }

    /**
     * 账单分页：账单按账期累积，不能只给最近 200 条。
     *
     * @param merchantNo 商户号，可空
     * @param pageNum    页码
     * @param pageSize   每页条数
     * @return 分页结果
     */
    public com.chaipay.common.base.PageResult<FeeBill> pageBills(String merchantNo, int pageNum, int pageSize) {
        int size = Math.max(1, Math.min(200, pageSize));
        int no = Math.max(1, pageNum);
        com.baomidou.mybatisplus.extension.plugins.pagination.Page<FeeBill> page =
                new com.baomidou.mybatisplus.extension.plugins.pagination.Page<>(no, size);
        return com.chaipay.common.base.PageResult.of(billMapper.selectPage(page,
                Wrappers.<FeeBill>lambdaQuery()
                        .eq(merchantNo != null && !merchantNo.isBlank(), FeeBill::getMerchantNo, merchantNo)
                        .orderByDesc(FeeBill::getPeriodEnd)
                        .orderByDesc(FeeBill::getId)));
    }

    // ------------------------------------------------------------ 内部

    /** 按「一类型一条」选出命中的规则，key 为费用类型。 */
    private Map<String, Hit> resolve(String merchantNo, String channelCode, String product,
                                     String currency, LocalDateTime at) {
        List<FeeRule> all = ruleMapper.selectList(Wrappers.<FeeRule>lambdaQuery()
                .eq(FeeRule::getStatus, "ENABLED"));
        List<FeeRule> matched = all.stream()
                .filter(r -> r.active(at))
                .filter(r -> currency != null && currency.equalsIgnoreCase(r.getCurrency()))
                .filter(r -> matches(r, merchantNo, channelCode, product))
                .sorted(Comparator.comparingInt((FeeRule r) -> specificity(r))
                        .thenComparingInt(FeeRule::getPriority))
                .toList();
        Map<String, Hit> hits = new LinkedHashMap<>();
        for (FeeRule rule : matched) {
            hits.putIfAbsent(rule.getFeeType(), new Hit(rule, tiersOf(rule.getRuleNo())));
        }
        return hits;
    }

    /** 范围是否覆盖本次交易。 */
    private boolean matches(FeeRule rule, String merchantNo, String channelCode, String product) {
        return switch (rule.getScope() == null ? "GLOBAL" : rule.getScope()) {
            case "MERCHANT" -> rule.getScopeRef() != null && rule.getScopeRef().equals(merchantNo);
            case "CHANNEL" -> rule.getScopeRef() != null && rule.getScopeRef().equals(channelCode);
            case "PRODUCT" -> rule.getScopeRef() != null && rule.getScopeRef().equals(product);
            default -> true;
        };
    }

    /** 具体度：商户 3 > 产品 2 > 通道 1 > 全局 0。 */
    private int specificity(FeeRule rule) {
        return switch (rule.getScope() == null ? "GLOBAL" : rule.getScope()) {
            case "MERCHANT" -> 3;
            case "PRODUCT" -> 2;
            case "CHANNEL" -> 1;
            default -> 0;
        };
    }

    /** 算钱：金额落在哪一档，就按那一档的比例 + 固定费算。 */
    private Calc calc(FeeRule rule, List<FeeRuleTier> tiers, long amountMinor) {
        FeeRuleTier tier = tiers.stream()
                .filter(t -> t.hit(amountMinor))
                .min(Comparator.comparingInt(FeeRuleTier::getTierNo))
                .orElse(null);
        int rateBps = tier != null && tier.getRateBps() != null ? tier.getRateBps() : 0;
        long fixed = tier != null && tier.getFixedFeeMinor() != null ? tier.getFixedFeeMinor() : 0L;
        long base = "COUNT".equals(rule.getBaseField()) ? 1L : amountMinor;
        long fee = switch (rule.getCalcMode() == null ? "PERCENT" : rule.getCalcMode()) {
            case "FIXED" -> fixed;
            default -> Math.round(base * rateBps / 10000.0) + fixed;
        };
        return new Calc(rateBps, fixed, fee);
    }

    /** 命中的规则及其档位。 */
    private record Hit(FeeRule rule, List<FeeRuleTier> tiers) {
    }

    /** 单条规则的计算结果。 */
    private record Calc(int rateBps, long fixedMinor, long feeMinor) {
    }
}