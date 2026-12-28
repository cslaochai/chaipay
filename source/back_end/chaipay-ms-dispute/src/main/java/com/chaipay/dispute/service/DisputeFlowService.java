package com.chaipay.dispute.service;

import com.chaipay.common.enums.Enums;
import com.chaipay.common.exception.BizException;
import com.chaipay.common.util.IdGen;
import com.chaipay.dispute.entity.Arbitration;
import com.chaipay.dispute.entity.ChargebackLifecycle;
import com.chaipay.dispute.entity.Dispute;
import com.chaipay.dispute.entity.Representment;
import com.chaipay.dispute.repository.ArbitrationRepository;
import com.chaipay.dispute.repository.ChargebackLifecycleRepository;
import com.chaipay.dispute.repository.DisputeRepository;
import com.chaipay.dispute.repository.RepresentmentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * 拒付全流程：受理 → 举证 → 仲裁 → 结案。
 *
 * <p>钱和流程是两条线：开案时就已扣商户，判赢才退。所以这里的每个动作
 * 都要能回答「现在卡在哪一步、什么时候截止、谁在处理」，而不是只有一个最终状态。
 */
@Service
public class DisputeFlowService {

    private static final Logger log = LoggerFactory.getLogger(DisputeFlowService.class);

    /** 在途案件：逾期自动败诉只作用于这些状态，已结案不改动。 */
    private static final Set<Enums.DisputeStatus> IN_FLIGHT = EnumSet.of(
            Enums.DisputeStatus.WARNING,
            Enums.DisputeStatus.CHARGEBACK_OPENED,
            Enums.DisputeStatus.EVIDENCE_SUBMITTED);

    private final DisputeRepository disputes;
    private final ChargebackLifecycleRepository lifecycles;
    private final RepresentmentRepository representments;
    private final ArbitrationRepository arbitrations;
    private final DisputeTiming timing;

    public DisputeFlowService(DisputeRepository disputes, ChargebackLifecycleRepository lifecycles,
                              RepresentmentRepository representments, ArbitrationRepository arbitrations,
                              DisputeTiming timing) {
        this.disputes = disputes;
        this.lifecycles = lifecycles;
        this.representments = representments;
        this.arbitrations = arbitrations;
        this.timing = timing;
    }

    /** 某拒付单的完整流程。 */
    public List<ChargebackLifecycle> stages(String disputeNo) {
        require(disputeNo);
        return lifecycles.findByDisputeNo(disputeNo);
    }

    /** 再请款记录。 */
    public List<Representment> representmentHistory(String disputeNo) {
        require(disputeNo);
        return representments.findByDisputeNo(disputeNo);
    }

    /** 仲裁记录。 */
    public List<Arbitration> arbitrationHistory(String disputeNo) {
        require(disputeNo);
        return arbitrations.findByDisputeNo(disputeNo);
    }

    /**
     * 开案：把拒付推进到调单（Retrieval）阶段，给出第一个截止日。
     *
     * <p>同一个案子重复开案会直接返回当前阶段，避免一次拒付留下两条并行流程。
     *
     * @param disputeNo 拒付单号
     * @param note      备注
     * @return 当前阶段
     */
    @Transactional
    public ChargebackLifecycle open(String disputeNo, String note) {
        Dispute dispute = require(disputeNo);
        ChargebackLifecycle open = lifecycles.findOpenStage(disputeNo).orElse(null);
        if (open != null) {
            return open;
        }
        ChargebackLifecycle stage = newStage(disputeNo, "RETRIEVAL", timing.getRetrievalDays(), note);
        lifecycles.save(stage);
        dispute.setStatus(Enums.DisputeStatus.WARNING);
        disputes.save(dispute);
        return stage;
    }

    /**
     * 调单转正式拒付：证据不足或逾期未回应时走这一步。
     *
     * @param disputeNo 拒付单号
     * @param note      备注
     * @return 新阶段
     */
    @Transactional
    public ChargebackLifecycle escalateToChargeback(String disputeNo, String note) {
        Dispute dispute = require(disputeNo);
        closeOpen(disputeNo, "转入正式拒付");
        ChargebackLifecycle stage = newStage(disputeNo, "CHARGEBACK", timing.getChargebackDays(), note);
        lifecycles.save(stage);
        dispute.setStatus(Enums.DisputeStatus.CHARGEBACK_OPENED);
        disputes.save(dispute);
        return stage;
    }

    /**
     * 提交再请款（举证）：这是商户翻盘的唯一动作，必须带举证摘要。
     *
     * @param disputeNo       拒付单号
     * @param amountMinor     再请款金额（分），空按原案金额
     * @param evidenceSummary 举证摘要
     * @return 再请款记录
     */
    @Transactional
    public Representment submitRepresentment(String disputeNo, Long amountMinor, String evidenceSummary) {
        Dispute dispute = require(disputeNo);
        if (evidenceSummary == null || evidenceSummary.isBlank()) {
            throw new BizException("举证摘要不能为空，否则提交上去也是白判负");
        }
        if (dispute.getStatus() != Enums.DisputeStatus.CHARGEBACK_OPENED
                && dispute.getStatus() != Enums.DisputeStatus.WARNING) {
            throw new BizException("当前状态 " + dispute.getStatus() + " 不允许举证");
        }
        if (lifecycles.findOpenStage(disputeNo).isEmpty()) {
            lifecycles.save(newStage(disputeNo, "CHARGEBACK", timing.getChargebackDays(), "举证前自动建阶段"));
        }
        closeOpen(disputeNo, "已提交举证");

        Representment rep = new Representment();
        rep.setRepresentNo(IdGen.next("RPT"));
        rep.setDisputeNo(disputeNo);
        rep.setAmountMinor(amountMinor == null ? dispute.getAmountMinor() : amountMinor);
        rep.setEvidenceSummary(evidenceSummary.trim());
        rep.setSubmittedAt(LocalDateTime.now());
        rep.setStatus("SUBMITTED");
        representments.save(rep);

        lifecycles.save(newStage(disputeNo, "REPRESENTMENT", timing.getRepresentmentDays(), "等待发卡行复核"));
        dispute.setStatus(Enums.DisputeStatus.EVIDENCE_SUBMITTED);
        dispute.setNote(DisputeBankRef.merge(dispute.getNote(), evidenceSummary.trim()));
        disputes.save(dispute);
        return rep;
    }

    /**
     * 再请款被驳回后申请仲裁：交卡组织裁决。
     *
     * @param disputeNo 拒付单号
     * @param scheme    卡组织
     * @return 仲裁记录
     */
    @Transactional
    public Arbitration fileArbitration(String disputeNo, String scheme) {
        Dispute dispute = require(disputeNo);
        if (dispute.getStatus() != Enums.DisputeStatus.EVIDENCE_SUBMITTED) {
            throw new BizException("只有已举证且被驳回的案子能申请仲裁，当前状态：" + dispute.getStatus());
        }
        closeOpen(disputeNo, "提交仲裁");
        Arbitration arbitration = new Arbitration();
        arbitration.setArbitrationNo(IdGen.next("ARB"));
        arbitration.setDisputeNo(disputeNo);
        arbitration.setScheme(scheme == null || scheme.isBlank() ? "VISA" : scheme);
        arbitrations.save(arbitration);

        ChargebackLifecycle stage = newStage(disputeNo, "ARBITRATION", timing.getArbitrationDays(), "等待卡组织裁决");
        stage.setLifecycleNo(arbitration.getArbitrationNo());
        lifecycles.save(stage);
        return arbitration;
    }

    /**
     * 记录裁决结果并结案。
     *
     * @param arbitrationNo 仲裁号
     * @param result        WON / LOST / SPLIT
     * @param note          备注
     * @return 仲裁记录
     */
    @Transactional
    public Arbitration decide(String arbitrationNo, String result, String note) {
        String normalized = result == null ? "" : result.toUpperCase();
        if (!List.of("WON", "LOST", "SPLIT").contains(normalized)) {
            throw new BizException("裁决结果只能是 WON / LOST / SPLIT");
        }
        Arbitration arbitration = arbitrations.findByArbitrationNo(arbitrationNo)
                .orElseThrow(() -> new BizException("仲裁记录不存在：" + arbitrationNo));
        if (arbitration.getResult() != null) {
            throw new BizException("该仲裁已裁决：" + arbitration.getResult());
        }
        arbitration.setResult(normalized);
        arbitration.setDecidedAt(LocalDateTime.now());
        arbitrations.save(arbitration);

        Dispute dispute = require(arbitration.getDisputeNo());
        if ("WON".equals(normalized)) {
            dispute.setStatus(Enums.DisputeStatus.WON);
        } else if ("LOST".equals(normalized)) {
            dispute.setStatus(Enums.DisputeStatus.LOST);
        } else {
            // 各承担一半时按输处理资金，备注写清分摊比例，避免财务二次解释
            dispute.setStatus(Enums.DisputeStatus.LOST);
            dispute.setNote(DisputeBankRef.merge(dispute.getNote(), "仲裁裁决 SPLIT，费用各承担一半" + (note == null ? "" : "；" + note)));
        }
        dispute.setResolvedAt(LocalDateTime.now());
        disputes.save(dispute);

        closeOpen(arbitration.getDisputeNo(), "仲裁裁决 " + normalized);
        lifecycles.save(newStage(arbitration.getDisputeNo(), "CLOSED", 0, "结案"));
        log.info("拒付 {} 仲裁裁决：{}", arbitration.getDisputeNo(), normalized);
        return arbitration;
    }

    /**
     * 扫描逾期阶段：过截止日仍在处理中的，关闭阶段并让对应案件自动败诉结案。
     *
     * <p>F-009「超期自动败诉」：卡组织不等人，举证/调单阶段过点未处理，资金上按商户败诉处理
     * （本金已随首案扣回，不再发生退款），案件落到 LOST 并写 resolvedAt，备注留痕且不覆盖银行单号前缀。
     * 已结案（WON / LOST / ACCEPTED）的案件不再改动，保证幂等。
     *
     * @return 处理的阶段条数
     */
    @Transactional
    public int expireOverdue() {
        List<ChargebackLifecycle> expired = lifecycles.findExpired(200);
        for (ChargebackLifecycle stage : expired) {
            stage.setCompletedAt(LocalDateTime.now());
            stage.setNote((stage.getNote() == null ? "" : stage.getNote() + "；") + "逾期自动关闭");
            lifecycles.save(stage);
            autoLose(stage);
        }
        return expired.size();
    }

    /** 阶段逾期 → 案件自动判负结案（仅在途案件，已结案不动）。 */
    private void autoLose(ChargebackLifecycle stage) {
        disputes.findByDisputeNo(stage.getDisputeNo()).ifPresent(dispute -> {
            Enums.DisputeStatus status = dispute.getStatus();
            if (status == null || IN_FLIGHT.contains(status)) {
                dispute.setStatus(Enums.DisputeStatus.LOST);
                dispute.setResolvedAt(LocalDateTime.now());
                dispute.setNote(DisputeBankRef.merge(dispute.getNote(),
                        "举证阶段 " + stage.getStage() + " 逾期，自动败诉结案"));
                disputes.save(dispute);
            }
        });
    }

    // ------------------------------------------------------------ 内部

    /** 取拒付单，不存在直接报错。 */
    private Dispute require(String disputeNo) {
        return disputes.findByDisputeNo(disputeNo)
                .orElseThrow(() -> new BizException("拒付单不存在：" + disputeNo));
    }

    /** 关闭当前未完成的阶段。 */
    private void closeOpen(String disputeNo, String note) {
        lifecycles.findOpenStage(disputeNo).ifPresent(stage -> {
            stage.setCompletedAt(LocalDateTime.now());
            stage.setNote(stage.getNote() == null || stage.getNote().isBlank() ? note : stage.getNote() + "；" + note);
            lifecycles.save(stage);
        });
    }

    /** 新建一个阶段，按天算截止。 */
    private ChargebackLifecycle newStage(String disputeNo, String stage, int days, String note) {
        ChargebackLifecycle row = new ChargebackLifecycle();
        row.setLifecycleNo(IdGen.next("CBL"));
        row.setDisputeNo(disputeNo);
        row.setStage(stage);
        row.setDeadline(days <= 0 ? null : LocalDateTime.now().plusDays(days));
        row.setNote(note);
        return row;
    }
}