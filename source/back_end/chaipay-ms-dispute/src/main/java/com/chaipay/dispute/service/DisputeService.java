package com.chaipay.dispute.service;

import com.chaipay.common.enums.Enums;
import com.chaipay.common.exception.BizException;
import com.chaipay.common.util.IdGen;
import com.chaipay.dispute.entity.Dispute;
import com.chaipay.dispute.repository.DisputeRepository;
import com.chaipay.ledger.dto.PostingDTO;
import com.chaipay.ledger.service.LedgerAccounts;
import com.chaipay.ledger.service.LedgerService;
import com.chaipay.outbox.OutboxService;
import com.chaipay.payment.entity.PaymentIntent;
import com.chaipay.payment.service.PaymentService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 拒付服务：开案即扣商户待结算，判赢再冲回；每一步都记一套复式分录。
 */
@Service
public class DisputeService {

    /** 拒付处理费，真实场景按卡组织标准（通常 15 美元上下） */
    private static final long DISPUTE_FEE_MINOR = 1500;

    private final DisputeRepository repository;
    private final PaymentService paymentService;
    private final LedgerService ledgerService;
    private final OutboxService outbox;

    public DisputeService(DisputeRepository repository, PaymentService paymentService,
                          LedgerService ledgerService, OutboxService outbox) {
        this.repository = repository;
        this.paymentService = paymentService;
        this.ledgerService = ledgerService;
        this.outbox = outbox;
    }

    /**
     * 开案：校验交易状态，立即从商户待结算扣回本金并收拒付处理费，同时给出 7 天举证期。
     *
     * @param intentNo   支付意图号
     * @param reasonCode 卡组织原因码，为空按 4855（欺诈）处理
     * @return 新建的拒付案件
     */
    @Transactional
    public Dispute open(String intentNo, String reasonCode) {
        PaymentIntent intent = paymentService.requireIntent(intentNo);
        if (intent.getStatus() != Enums.PaymentStatus.CAPTURED
                && intent.getStatus() != Enums.PaymentStatus.PARTIALLY_REFUNDED) {
            throw new BizException(HttpStatus.CONFLICT, "当前状态不可发起拒付：" + intent.getStatus());
        }
        if (!repository.findByIntentNoOrderByIdAsc(intentNo).isEmpty()) {
            throw new BizException(HttpStatus.CONFLICT, "该笔交易已存在拒付案件");
        }

        String currency = intent.getSettleCurrency();
        long gross = intent.getSettleAmountMinor();
        long channelCost = intent.getChannelCostMinor();

        // 开案即扣款：商户承担全额本金 + 拒付处理费
        List<PostingDTO> postings = new ArrayList<>();
        postings.add(PostingDTO.debit(LedgerAccounts.merchantPayable(intent.getMerchantNo(), currency),
                "商户待结算（拒付扣回）", Enums.AccountType.LIABILITY, gross, currency));
        postings.add(PostingDTO.credit(LedgerAccounts.channelReceivable(intent.getChannelCode(), currency),
                "渠道应收（拒付退回）", Enums.AccountType.ASSET, gross - channelCost, currency));
        if (channelCost > 0) {
            postings.add(PostingDTO.credit(LedgerAccounts.channelCostPayable(currency),
                    "应付渠道费", Enums.AccountType.LIABILITY, channelCost, currency));
        }
        postings.add(PostingDTO.debit(LedgerAccounts.merchantPayable(intent.getMerchantNo(), currency),
                "商户待结算（拒付处理费）", Enums.AccountType.LIABILITY, DISPUTE_FEE_MINOR, currency));
        postings.add(PostingDTO.credit(LedgerAccounts.disputeFeeRevenue(currency),
                "拒付处理费收入", Enums.AccountType.REVENUE, DISPUTE_FEE_MINOR, currency));
        ledgerService.post(Enums.LedgerBizType.DISPUTE, intentNo, postings);

        Dispute dispute = new Dispute();
        dispute.setDisputeNo(IdGen.next("DSP"));
        dispute.setIntentNo(intentNo);
        dispute.setMerchantNo(intent.getMerchantNo());
        dispute.setAmountMinor(intent.getAmountMinor());
        dispute.setCurrency(intent.getCurrency());
        dispute.setReasonCode(reasonCode == null ? "4855" : reasonCode);
        dispute.setStatus(Enums.DisputeStatus.CHARGEBACK_OPENED);
        dispute.setEvidenceDeadline(LocalDateTime.now().plusDays(7));
        repository.save(dispute);
        outbox.publish("dispute.opened", dispute.getDisputeNo(), "{\"intentNo\":\"" + intentNo + "\"}");
        return dispute;
    }

    /**
     * 提交举证材料说明，案件进入「已举证」状态等待卡组织裁决。
     *
     * @param disputeNo 案件号
     * @param note      举证说明
     * @return 更新后的案件
     */
    @Transactional
    public Dispute submitEvidence(String disputeNo, String note) {
        Dispute dispute = require(disputeNo);
        dispute.setStatus(Enums.DisputeStatus.EVIDENCE_SUBMITTED);
        dispute.setNote(note);
        return repository.save(dispute);
    }

    /**
     * 裁决结果登记。判赢时把本金退回商户待结算，处理费不退（卡组织照收）。
     *
     * @param disputeNo 案件号
     * @param won       true 判赢，false 判负
     * @return 更新后的案件
     */
    @Transactional
    public Dispute resolve(String disputeNo, boolean won) {
        Dispute dispute = require(disputeNo);
        if (dispute.getStatus() == Enums.DisputeStatus.WON || dispute.getStatus() == Enums.DisputeStatus.LOST
                || dispute.getStatus() == Enums.DisputeStatus.ACCEPTED) {
            throw new BizException(HttpStatus.CONFLICT, "拒付案件已结案：" + dispute.getStatus());
        }
        PaymentIntent intent = paymentService.requireIntent(dispute.getIntentNo());
        String currency = intent.getSettleCurrency();

        if (won) {
            long gross = intent.getSettleAmountMinor();
            long channelCost = intent.getChannelCostMinor();
            // 判赢：本金退回商户，拒付处理费不退（卡组织照收）
            List<PostingDTO> postings = new ArrayList<>();
            postings.add(PostingDTO.debit(LedgerAccounts.channelReceivable(intent.getChannelCode(), currency),
                    "渠道应收（拒付退回）", Enums.AccountType.ASSET, gross - channelCost, currency));
            if (channelCost > 0) {
                postings.add(PostingDTO.debit(LedgerAccounts.channelCostPayable(currency),
                        "应付渠道费（冲回）", Enums.AccountType.LIABILITY, channelCost, currency));
            }
            postings.add(PostingDTO.credit(LedgerAccounts.merchantPayable(intent.getMerchantNo(), currency),
                    "商户待结算（拒付判赢退回）", Enums.AccountType.LIABILITY, gross, currency));
            ledgerService.post(Enums.LedgerBizType.DISPUTE, disputeNo, postings);
            dispute.setStatus(Enums.DisputeStatus.WON);
        } else {
            dispute.setStatus(Enums.DisputeStatus.LOST);
        }
        dispute.setResolvedAt(LocalDateTime.now());
        return repository.save(dispute);
    }

    /**
     * 接受拒付：商户放弃申诉，案件直接结案，资金已扣、不再变动。
     *
     * @param disputeNo 案件号
     * @return 更新后的案件
     */
    @Transactional
    public Dispute accept(String disputeNo) {
        Dispute dispute = require(disputeNo);
        dispute.setStatus(Enums.DisputeStatus.ACCEPTED);
        dispute.setResolvedAt(LocalDateTime.now());
        return repository.save(dispute);
    }

    /** 拒付案件列表，新案件排前面。 */
    public List<Dispute> list() {
        return repository.findAllByOrderByIdDesc();
    }

    /**
     * 案件分页。
     *
     * @param status   状态，可空
     * @param keyword  关键字，可空
     * @param pageNum  页码
     * @param pageSize 每页条数
     * @return 分页结果
     */
    public com.chaipay.common.base.PageResult<Dispute> page(String status, String keyword,
                                                            int pageNum, int pageSize) {
        com.chaipay.common.enums.Enums.DisputeStatus parsed = null;
        if (status != null && !status.isBlank()) {
            try {
                parsed = com.chaipay.common.enums.Enums.DisputeStatus.valueOf(status.trim().toUpperCase());
            } catch (IllegalArgumentException e) {
                return new com.chaipay.common.base.PageResult<>(List.of(), 0, pageNum, pageSize, 0);
            }
        }
        int size = Math.max(1, Math.min(200, pageSize));
        int no = Math.max(1, pageNum);
        com.baomidou.mybatisplus.extension.plugins.pagination.Page<Dispute> page =
                new com.baomidou.mybatisplus.extension.plugins.pagination.Page<>(no, size);
        return com.chaipay.common.base.PageResult.of(repository.page(parsed, keyword, page));
    }

    /** 按案件号取案件，不存在抛 404。 */
    private Dispute require(String disputeNo) {
        return repository.findByDisputeNo(disputeNo)
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND, "拒付案件不存在：" + disputeNo));
    }
}