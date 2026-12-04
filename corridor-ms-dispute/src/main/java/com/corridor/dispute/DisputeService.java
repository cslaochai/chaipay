package com.corridor.dispute;

import com.corridor.common.BizException;
import com.corridor.common.Enums;
import com.corridor.common.IdGen;
import com.corridor.ledger.LedgerAccounts;
import com.corridor.ledger.LedgerService;
import com.corridor.ledger.Posting;
import com.corridor.outbox.OutboxService;
import com.corridor.payment.PaymentIntent;
import com.corridor.payment.PaymentService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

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
        List<Posting> postings = new ArrayList<>();
        postings.add(Posting.debit(LedgerAccounts.merchantPayable(intent.getMerchantNo(), currency),
                "商户待结算（拒付扣回）", Enums.AccountType.LIABILITY, gross, currency));
        postings.add(Posting.credit(LedgerAccounts.channelReceivable(intent.getChannelCode(), currency),
                "渠道应收（拒付退回）", Enums.AccountType.ASSET, gross - channelCost, currency));
        if (channelCost > 0) {
            postings.add(Posting.credit(LedgerAccounts.channelCostPayable(currency),
                    "应付渠道费", Enums.AccountType.LIABILITY, channelCost, currency));
        }
        postings.add(Posting.debit(LedgerAccounts.merchantPayable(intent.getMerchantNo(), currency),
                "商户待结算（拒付处理费）", Enums.AccountType.LIABILITY, DISPUTE_FEE_MINOR, currency));
        postings.add(Posting.credit(LedgerAccounts.disputeFeeRevenue(currency),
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

    @Transactional
    public Dispute submitEvidence(String disputeNo, String note) {
        Dispute dispute = require(disputeNo);
        dispute.setStatus(Enums.DisputeStatus.EVIDENCE_SUBMITTED);
        dispute.setNote(note);
        return repository.save(dispute);
    }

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
            List<Posting> postings = new ArrayList<>();
            postings.add(Posting.debit(LedgerAccounts.channelReceivable(intent.getChannelCode(), currency),
                    "渠道应收（拒付退回）", Enums.AccountType.ASSET, gross - channelCost, currency));
            if (channelCost > 0) {
                postings.add(Posting.debit(LedgerAccounts.channelCostPayable(currency),
                        "应付渠道费（冲回）", Enums.AccountType.LIABILITY, channelCost, currency));
            }
            postings.add(Posting.credit(LedgerAccounts.merchantPayable(intent.getMerchantNo(), currency),
                    "商户待结算（拒付判赢退回）", Enums.AccountType.LIABILITY, gross, currency));
            ledgerService.post(Enums.LedgerBizType.DISPUTE, disputeNo, postings);
            dispute.setStatus(Enums.DisputeStatus.WON);
        } else {
            dispute.setStatus(Enums.DisputeStatus.LOST);
        }
        dispute.setResolvedAt(LocalDateTime.now());
        return repository.save(dispute);
    }

    @Transactional
    public Dispute accept(String disputeNo) {
        Dispute dispute = require(disputeNo);
        dispute.setStatus(Enums.DisputeStatus.ACCEPTED);
        dispute.setResolvedAt(LocalDateTime.now());
        return repository.save(dispute);
    }

    public List<Dispute> list() {
        return repository.findAllByOrderByIdDesc();
    }

    private Dispute require(String disputeNo) {
        return repository.findByDisputeNo(disputeNo)
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND, "拒付案件不存在：" + disputeNo));
    }
}
