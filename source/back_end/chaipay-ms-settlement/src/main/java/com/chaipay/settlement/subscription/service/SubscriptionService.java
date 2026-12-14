package com.chaipay.settlement.subscription.service;

import com.chaipay.common.exception.BizException;
import com.chaipay.settlement.subscription.entity.SubCharge;
import com.chaipay.settlement.subscription.entity.SubMandate;
import com.chaipay.settlement.subscription.entity.SubPlan;
import com.chaipay.settlement.subscription.repository.SubChargeRepository;
import com.chaipay.settlement.subscription.repository.SubMandateRepository;
import com.chaipay.settlement.subscription.repository.SubPlanRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 订阅代扣域：套餐 → 签约（mandate）→ 到期扣款。
 *
 * <p>扣款结果做成确定性的（客户标识含 FAIL 即失败），和自己写的回归用例对得上；
 * 真实代扣要接卡组织的 recurring 交易，失败码由收单行返回。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SubscriptionService {

    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
    /** 连续失败几次后暂停代扣。 */
    private static final int MAX_RETRY = 3;

    private final SubPlanRepository plans;
    private final SubMandateRepository mandates;
    private final SubChargeRepository charges;

    /** 建套餐。 */
    @Transactional
    public SubPlan createPlan(String merchantNo, String planName, long amountMinor, String currency,
                              String periodUnit, int periodCount, int trialDays) {
        if (merchantNo == null || merchantNo.isBlank()) {
            throw new BizException("商户号不能为空");
        }
        if (amountMinor <= 0) {
            throw new BizException("每期金额必须大于 0");
        }
        SubPlan plan = new SubPlan();
        plan.setPlanNo(no("SP"));
        plan.setMerchantNo(merchantNo);
        plan.setPlanName(planName == null || planName.isBlank() ? "默认套餐" : planName);
        plan.setAmountMinor(amountMinor);
        plan.setCurrency(currency == null || currency.isBlank() ? "CNY" : currency);
        plan.setPeriodUnit("DAY".equalsIgnoreCase(periodUnit) ? "DAY" : "MONTH");
        plan.setPeriodCount(periodCount <= 0 ? 1 : periodCount);
        plan.setTrialDays(Math.max(trialDays, 0));
        plan.setStatus("ACTIVE");
        plans.insert(plan);
        return plan;
    }

    /** 套餐列表。 */
    public List<SubPlan> listPlans(int limit) {
        return plans.listRecent(Math.min(Math.max(limit, 1), 100));
    }

    /**
     * 签约：按套餐生成授权，试用期为 0 时立即到期待扣。
     *
     * @param planNo      套餐号
     * @param customerRef 客户标识，含 FAIL 的用于构造失败
     * @param payMethod   CARD / ACCOUNT
     * @return 授权
     */
    @Transactional
    public SubMandate subscribe(String planNo, String customerRef, String payMethod) {
        SubPlan plan = plans.findByPlanNo(planNo)
                .orElseThrow(() -> new BizException("套餐不存在：" + planNo));
        if (!"ACTIVE".equals(plan.getStatus())) {
            throw new BizException("套餐已关闭，不能签约");
        }
        if (customerRef == null || customerRef.isBlank()) {
            throw new BizException("客户标识不能为空");
        }
        SubMandate m = new SubMandate();
        m.setMandateNo(no("SM"));
        m.setPlanNo(planNo);
        m.setMerchantNo(plan.getMerchantNo());
        m.setCustomerRef(customerRef);
        m.setPayMethod(payMethod == null || payMethod.isBlank() ? "CARD" : payMethod);
        m.setStatus("ACTIVE");
        m.setRetryCount(0);
        m.setNextChargeAt(plan.getTrialDays() > 0
                ? LocalDateTime.now().plusDays(plan.getTrialDays()) : LocalDateTime.now());
        mandates.insert(m);
        return m;
    }

    /** 授权列表。 */
    public List<SubMandate> listMandates(int limit) {
        return mandates.listRecent(Math.min(Math.max(limit, 1), 200));
    }

    /** 暂停 / 恢复 / 解约。 */
    @Transactional
    public SubMandate changeStatus(String mandateNo, String action) {
        SubMandate m = mandates.findByMandateNo(mandateNo)
                .orElseThrow(() -> new BizException("授权不存在：" + mandateNo));
        switch (action) {
            case "pause" -> {
                if ("CANCELLED".equals(m.getStatus())) {
                    throw new BizException("已解约的授权不能暂停");
                }
                m.setStatus("PAUSED");
            }
            case "resume" -> {
                if ("CANCELLED".equals(m.getStatus())) {
                    throw new BizException("已解约的授权不能恢复，请重新签约");
                }
                m.setStatus("ACTIVE");
                m.setRetryCount(0);
                if (m.getNextChargeAt() == null) {
                    m.setNextChargeAt(LocalDateTime.now());
                }
            }
            case "cancel" -> m.setStatus("CANCELLED");
            default -> throw new BizException("不支持的操作：" + action);
        }
        mandates.updateById(m);
        return m;
    }

    /** 扣款记录。 */
    public List<SubCharge> listCharges(String mandateNo, int limit) {
        int capped = Math.min(Math.max(limit, 1), 200);
        return mandateNo == null || mandateNo.isBlank()
                ? charges.listRecent(capped) : charges.listByMandate(mandateNo, capped);
    }

    /**
     * 跑一次到期扣款：成功则按周期顺延，失败则次日重试，连续失败三次暂停。
     *
     * @param limit 单次最多处理多少条授权
     * @return 结果汇总
     */
    @Transactional
    public BillResult billDue(int limit) {
        List<SubMandate> due = mandates.findDue(LocalDateTime.now(), Math.min(Math.max(limit, 1), 200));
        int success = 0;
        int failed = 0;
        int paused = 0;
        for (SubMandate m : due) {
            SubPlan plan = plans.findByPlanNo(m.getPlanNo()).orElse(null);
            if (plan == null) {
                continue;
            }
            boolean ok = m.getCustomerRef() == null || !m.getCustomerRef().toUpperCase().contains("FAIL");
            SubCharge charge = new SubCharge();
            charge.setChargeNo(no("SC"));
            charge.setMandateNo(m.getMandateNo());
            charge.setPlanNo(m.getPlanNo());
            charge.setMerchantNo(m.getMerchantNo());
            charge.setAmountMinor(plan.getAmountMinor());
            charge.setCurrency(plan.getCurrency());
            charge.setAttemptNo((m.getRetryCount() == null ? 0 : m.getRetryCount()) + 1);
            charge.setBilledAt(LocalDateTime.now());
            if (ok) {
                charge.setStatus("SUCCESS");
                charge.setPaymentRef(no("PAY"));
                charges.insert(charge);
                m.setRetryCount(0);
                m.setLastChargeAt(charge.getBilledAt());
                m.setNextChargeAt(next(plan, charge.getBilledAt()));
                success++;
            } else {
                int retry = (m.getRetryCount() == null ? 0 : m.getRetryCount()) + 1;
                charge.setStatus("FAILED");
                charge.setFailReason("余额不足（第 " + retry + " 次代扣失败）");
                charges.insert(charge);
                m.setRetryCount(retry);
                if (retry >= MAX_RETRY) {
                    m.setStatus("PAUSED");
                    paused++;
                } else {
                    m.setNextChargeAt(LocalDateTime.now().plusDays(1));
                }
                failed++;
            }
            mandates.updateById(m);
        }
        if (!due.isEmpty()) {
            log.info("subscription bill due={} success={} failed={} paused={}", due.size(), success, failed, paused);
        }
        return new BillResult(due.size(), success, failed, paused);
    }

    private LocalDateTime next(SubPlan plan, LocalDateTime from) {
        int count = plan.getPeriodCount() == null || plan.getPeriodCount() <= 0 ? 1 : plan.getPeriodCount();
        return "DAY".equals(plan.getPeriodUnit()) ? from.plusDays(count) : from.plusMonths(count);
    }

    private String no(String prefix) {
        return prefix + LocalDateTime.now().format(TS)
                + String.format("%03d", ThreadLocalRandom.current().nextInt(1000));
    }

    /**
     * 扣款结果汇总。
     *
     * @param due     到期授权数
     * @param success 成功数
     * @param failed  失败数
     * @param paused  因连续失败被暂停的授权数
     */
    public record BillResult(int due, int success, int failed, int paused) {
    }
}