package com.chaipay.dispute.service;

import com.chaipay.common.enums.Enums;
import com.chaipay.common.exception.BizException;
import com.chaipay.common.util.IdGen;
import com.chaipay.dispute.entity.ChargebackDocument;
import com.chaipay.dispute.entity.Dispute;
import com.chaipay.dispute.repository.ChargebackDocumentRepository;
import com.chaipay.dispute.repository.DisputeRepository;
import com.chaipay.ledger.dto.PostingDTO;
import com.chaipay.ledger.service.LedgerAccounts;
import com.chaipay.ledger.service.LedgerService;
import com.chaipay.outbox.OutboxService;
import com.chaipay.payment.entity.PaymentIntent;
import com.chaipay.payment.service.PaymentService;
import com.chaipay.settlement.entity.SettlementHold;
import com.chaipay.settlement.mapper.SettlementHoldMapper;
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
    private final SettlementHoldMapper holds;
    private final DisputeTiming timing;
    private final ChargebackDocumentRepository documents;

    public DisputeService(DisputeRepository repository, PaymentService paymentService,
                          LedgerService ledgerService, OutboxService outbox,
                          SettlementHoldMapper holds, DisputeTiming timing,
                          ChargebackDocumentRepository documents) {
        this.repository = repository;
        this.paymentService = paymentService;
        this.ledgerService = ledgerService;
        this.outbox = outbox;
        this.holds = holds;
        this.timing = timing;
        this.documents = documents;
    }

    /**
     * 开案（不带银行单号）：兼容原入口，等价于 bankRefNo 为空。
     *
     * @param intentNo   支付意图号
     * @param reasonCode 卡组织原因码，为空按 4855（欺诈）处理
     * @return 新建或已存在的拒付案件
     */
    @Transactional
    public Dispute open(String intentNo, String reasonCode) {
        return open(intentNo, reasonCode, null);
    }

    /**
     * 开案：校验交易状态，首案立即从商户待结算扣回本金并收处理费，给出可配举证期。
     *
     * <p>F-009：银行拒付单号互通、同一交易可开多案（二次拒付 / 代表拒付），但资金口径不重复动账：
     * <ul>
     *   <li>同一银行单号重复下发 → 幂等返回原案，保证平台与银行状态一致；</li>
     *   <li>同一 intentNo 不同银行单号 → 允许开「关联案」，只落案件与挂起留痕，
     *       <b>不再扣本金、不再登记 hold</b>（本金已在首案扣回，重复扣减会破坏 Wave 2 的出款口径）；</li>
     *   <li>首案（该 intentNo 无任何案件）→ 走原逻辑：扣本金 + 处理费 + 登记 DISPUTE hold。</li>
     * </ul>
     *
     * @param intentNo   支付意图号
     * @param reasonCode 卡组织原因码，为空按 4855（欺诈）处理
     * @param bankRefNo  银行/卡组织拒付单号，可空
     * @return 新建或已存在的拒付案件
     */
    @Transactional
    public Dispute open(String intentNo, String reasonCode, String bankRefNo) {
        // 单号互通：同一银行拒付单号重复下发，直接返回原案，状态以平台为准
        if (bankRefNo != null && !bankRefNo.isBlank()) {
            List<Dispute> byBankRef = repository.findByBankRef(DisputeBankRef.likePattern(bankRefNo));
            if (byBankRef != null && !byBankRef.isEmpty()) {
                return byBankRef.get(0);
            }
        }

        PaymentIntent intent = paymentService.requireIntent(intentNo);
        if (intent.getStatus() != Enums.PaymentStatus.CAPTURED
                && intent.getStatus() != Enums.PaymentStatus.PARTIALLY_REFUNDED) {
            throw new BizException(HttpStatus.CONFLICT, "当前状态不可发起拒付：" + intent.getStatus());
        }
        List<Dispute> existing = repository.findByIntentNoOrderByIdAsc(intentNo);
        boolean firstCase = existing == null || existing.isEmpty();

        String currency = intent.getSettleCurrency();
        long gross = intent.getSettleAmountMinor();
        long channelCost = intent.getChannelCostMinor();

        // 只处理首案资金：商户承担全额本金 + 拒付处理费。关联案不再重复扣账。
        if (firstCase) {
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
        }

        Dispute dispute = new Dispute();
        dispute.setDisputeNo(IdGen.next("DSP"));
        dispute.setIntentNo(intentNo);
        dispute.setMerchantNo(intent.getMerchantNo());
        dispute.setAmountMinor(intent.getAmountMinor());
        dispute.setCurrency(intent.getCurrency());
        dispute.setReasonCode(reasonCode == null ? "4855" : reasonCode);
        // 首案进入正式拒付；关联案先挂 WARNING（调单/预警态），不重复判定扣款
        dispute.setStatus(firstCase ? Enums.DisputeStatus.CHARGEBACK_OPENED : Enums.DisputeStatus.WARNING);
        dispute.setEvidenceDeadline(LocalDateTime.now().plusDays(timing.getEvidenceDays()));
        dispute.setNote(DisputeBankRef.encode(bankRefNo,
                firstCase ? null : "关联拒付案（本金已随首案扣回，不重复动账）"));
        repository.save(dispute);

        // 仅首案登记 DISPUTE 型暂扣：本金与处理费已从 L-PAYABLE 借记，这里只留可追溯的 hold，
        // 供出款侧解释「为什么少了一笔钱」，绝不二次扣账。
        if (firstCase) {
            SettlementHold hold = new SettlementHold();
            hold.setHoldNo(IdGen.next("HLD"));
            hold.setMerchantNo(intent.getMerchantNo());
            hold.setHoldType(Enums.HoldType.DISPUTE);
            hold.setAmountMinor(gross + DISPUTE_FEE_MINOR);
            hold.setCurrency(currency);
            hold.setReason("拒付开案 " + dispute.getDisputeNo() + " 暂扣（本金与处理费已随开案扣回）");
            hold.setStatus(Enums.HoldStatus.HOLDING);
            holds.insert(hold);
            outbox.publish("settlement.hold.dispute", hold.getHoldNo(),
                    "{\"holdNo\":\"" + hold.getHoldNo() + "\",\"disputeNo\":\""
                            + dispute.getDisputeNo() + "\",\"intentNo\":\"" + intentNo + "\"}");
        }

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
        return submitEvidence(disputeNo, note, null, null);
    }

    /**
     * 提交举证：说明与材料一起落表，且不覆盖 note 里的银行单号前缀。
     *
     * <p>F-009：举证不再只是一段文本，{@code chargeback_document} 落一条材料凭证；
     * 备注统一经 {@link DisputeBankRef#merge} 追加，保证银行单号互通信息不丢。
     *
     * @param disputeNo 案件号
     * @param note      举证说明
     * @param docType   材料类型（SIGNATURE / LOGISTICS / IP / AUTH_RECORD / INVOICE），可空
     * @param fileUrl   材料地址，可空
     * @return 更新后的案件
     */
    @Transactional
    public Dispute submitEvidence(String disputeNo, String note, String docType, String fileUrl) {
        Dispute dispute = require(disputeNo);
        dispute.setStatus(Enums.DisputeStatus.EVIDENCE_SUBMITTED);
        dispute.setNote(DisputeBankRef.merge(dispute.getNote(), note));
        repository.save(dispute);

        if (docType != null && !docType.isBlank() && fileUrl != null && !fileUrl.isBlank()) {
            boolean exists = documents.findByDisputeAndType(disputeNo, docType).stream()
                    .anyMatch(d -> fileUrl.equals(d.getFileUrl()));
            if (!exists) {
                ChargebackDocument doc = new ChargebackDocument();
                doc.setDocNo(IdGen.next("CBD"));
                doc.setDisputeNo(disputeNo);
                doc.setDocType(docType);
                doc.setFileUrl(fileUrl);
                doc.setUploadedAt(LocalDateTime.now());
                documents.insert(doc);
            }
        }
        return dispute;
    }

    /** 按银行/卡组织拒付单号查平台案件，返回平台侧状态（单号互通）。 */
    public List<Dispute> findByBankRef(String bankRefNo) {
        if (bankRefNo == null || bankRefNo.isBlank()) {
            return List.of();
        }
        return repository.findByBankRef(DisputeBankRef.likePattern(bankRefNo));
    }

    /** 某案件的举证材料。 */
    public List<ChargebackDocument> documentsOf(String disputeNo) {
        return documents.findByDisputeNo(disputeNo);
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