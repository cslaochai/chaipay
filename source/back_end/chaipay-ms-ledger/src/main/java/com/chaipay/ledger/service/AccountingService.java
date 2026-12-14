package com.chaipay.ledger.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.chaipay.common.enums.Enums;
import com.chaipay.common.exception.BizException;
import com.chaipay.common.security.CurrentOperator;
import com.chaipay.common.util.IdGen;
import com.chaipay.ledger.dto.AdjustmentDTO;
import com.chaipay.ledger.dto.PostingDTO;
import com.chaipay.ledger.entity.Adjustment;
import com.chaipay.ledger.entity.LedgerEntry;
import com.chaipay.ledger.entity.Voucher;
import com.chaipay.ledger.entity.VoucherLine;
import com.chaipay.ledger.mapper.AccountingMapper;
import com.chaipay.ledger.mapper.AdjustmentMapper;
import com.chaipay.ledger.mapper.VoucherLineMapper;
import com.chaipay.ledger.mapper.VoucherMapper;
import com.chaipay.ledger.vo.AccountBalanceVO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 会计服务：把账本分录归档成凭证，并承接长款短款的调账流程。
 *
 * <p>凭证是「派生」的，不是另一套账：每张凭证的行数据来自 ledger_entry，
 * 借贷合计再算一遍，保证凭证自身也平。任何一天的分录如果凑不齐一借一贷，
 * 凭证会直接拒绝生成并留在待处理里，不做「抹平」。
 */
@Service
public class AccountingService {

    private static final Logger log = LoggerFactory.getLogger(AccountingService.class);

    private static final DateTimeFormatter PERIOD = DateTimeFormatter.ofPattern("yyyy-MM");

    /** 单次补凭证最多处理的批次数。 */
    private static final int ISSUE_BATCH = 500;

    /** 调账的对手科目：平台待处理损益，所有人工调账最终挂在这里，便于月末集中清理。 */
    private static final String ADJUST_COUNTER_ACCOUNT = "A-ADJUST:PLATFORM";

    private final VoucherMapper voucherMapper;
    private final VoucherLineMapper lineMapper;
    private final AdjustmentMapper adjustmentMapper;
    private final AccountingMapper accountingMapper;
    private final LedgerService ledgerService;

    public AccountingService(VoucherMapper voucherMapper, VoucherLineMapper lineMapper,
                             AdjustmentMapper adjustmentMapper, AccountingMapper accountingMapper,
                             LedgerService ledgerService) {
        this.voucherMapper = voucherMapper;
        this.lineMapper = lineMapper;
        this.adjustmentMapper = adjustmentMapper;
        this.accountingMapper = accountingMapper;
        this.ledgerService = ledgerService;
    }

    // ------------------------------------------------------------ 凭证

    /**
     * 按记账批次生成凭证。已生成过的批次直接返回原凭证，不重复出单。
     *
     * @param txnId 记账批次号
     * @return 凭证，批次不存在时为空
     */
    @Transactional
    public Optional<Voucher> issue(String txnId) {
        List<LedgerEntry> entries = ledgerService.entriesOfTxn(txnId);
        if (entries.isEmpty()) {
            return Optional.empty();
        }
        LedgerEntry first = entries.getFirst();
        String bizType = first.getBizType() == null ? "CAPTURE" : first.getBizType().name();
        Voucher exists = voucherMapper.selectOne(Wrappers.<Voucher>lambdaQuery()
                .eq(Voucher::getRefNo, first.getRefNo())
                .eq(Voucher::getBizType, bizType)
                .eq(Voucher::getEntryCount, entries.size())
                .last("LIMIT 1"));
        if (exists != null) {
            return Optional.of(exists);
        }

        long debit = 0;
        long credit = 0;
        for (LedgerEntry e : entries) {
            if (e.getDirection() == Enums.Direction.DEBIT) {
                debit += e.getAmountMinor();
            } else {
                credit += e.getAmountMinor();
            }
        }
        if (debit != credit) {
            throw new BizException("凭证生成失败：批次 " + txnId + " 借贷不平，借 " + debit + " / 贷 " + credit);
        }

        LocalDate bizDate = first.getCreatedAt() == null ? LocalDate.now() : first.getCreatedAt().toLocalDate();
        Voucher voucher = new Voucher();
        voucher.setVoucherNo(IdGen.next("VCH"));
        voucher.setVoucherDate(bizDate);
        voucher.setPeriodCode(bizDate.format(PERIOD));
        voucher.setBizType(bizType);
        voucher.setRefNo(first.getRefNo());
        voucher.setCurrency(first.getCurrency());
        voucher.setTotalDebitMinor(debit);
        voucher.setTotalCreditMinor(credit);
        voucher.setEntryCount(entries.size());
        voucher.setStatus("POSTED");
        voucher.setPostedAt(LocalDateTime.now());
        voucherMapper.insert(voucher);

        int lineNo = 1;
        for (LedgerEntry e : entries) {
            VoucherLine line = new VoucherLine();
            line.setVoucherNo(voucher.getVoucherNo());
            line.setLineNo(lineNo++);
            line.setAccountNo(e.getAccountNo());
            line.setDirection(e.getDirection());
            line.setAmountMinor(e.getAmountMinor());
            line.setCurrency(e.getCurrency());
            line.setSummary(bizType + " " + e.getRefNo());
            lineMapper.insert(line);
        }
        return Optional.of(voucher);
    }

    /**
     * 按日期补凭证：当天所有记账批次里还没有凭证的，逐批生成。
     *
     * @param date 业务日期
     * @return 本次生成的凭证数
     */
    @Transactional
    public int issueForDate(LocalDate date) {
        LocalDateTime start = date.atStartOfDay();
        LocalDateTime end = date.plusDays(1).atStartOfDay();
        List<String> txnIds = accountingMapper.txnIdsOfDay(start, end, ISSUE_BATCH);
        int created = 0;
        for (String txnId : txnIds) {
            List<LedgerEntry> entries = ledgerService.entriesOfTxn(txnId);
            if (entries.isEmpty()) {
                continue;
            }
            LedgerEntry first = entries.getFirst();
            String bizType = first.getBizType() == null ? "CAPTURE" : first.getBizType().name();
            Long exists = voucherMapper.selectCount(Wrappers.<Voucher>lambdaQuery()
                    .eq(Voucher::getRefNo, first.getRefNo())
                    .eq(Voucher::getBizType, bizType)
                    .eq(Voucher::getEntryCount, entries.size()));
            if (exists != null && exists > 0) {
                continue;
            }
            issue(txnId);
            created++;
        }
        return created;
    }

    /**
     * 每小时补一次凭证：分录先落，凭证后归档，允许分钟级延迟。
     */
    @Scheduled(fixedDelay = 3_600_000, initialDelay = 120_000)
    public void issuePending() {
        try {
            int created = issueForDate(LocalDate.now());
            if (created > 0) {
                log.info("会计补凭证完成，本次生成 {} 张", created);
            }
        } catch (Exception e) {
            log.warn("会计补凭证失败：{}", e.getMessage());
        }
    }

    /** 凭证分页：按期间、业务类型过滤。 */
    public Page<Voucher> pageVouchers(String periodCode, String bizType, String refNo, int page, int size) {
        return voucherMapper.selectPage(
                new Page<>(Math.max(1, page), Math.max(1, Math.min(200, size))),
                Wrappers.<Voucher>lambdaQuery()
                        .eq(periodCode != null && !periodCode.isBlank(), Voucher::getPeriodCode, periodCode)
                        .eq(bizType != null && !bizType.isBlank(), Voucher::getBizType, bizType)
                        .eq(refNo != null && !refNo.isBlank(), Voucher::getRefNo, refNo)
                        .orderByDesc(Voucher::getVoucherDate)
                        .orderByDesc(Voucher::getId));
    }

    /** 凭证分录行，按行号升序。 */
    public List<VoucherLine> linesOf(String voucherNo) {
        return lineMapper.selectList(Wrappers.<VoucherLine>lambdaQuery()
                .eq(VoucherLine::getVoucherNo, voucherNo)
                .orderByAsc(VoucherLine::getLineNo));
    }

    /** 科目余额表：按科目 + 币种汇总，最多 500 行。 */
    public List<AccountBalanceVO> accountBalances(String currency) {
        List<AccountBalanceVO> rows = new ArrayList<>();
        for (Map<String, Object> row : accountingMapper.accountBalances(
                currency == null || currency.isBlank() ? null : currency.toUpperCase(), 500)) {
            rows.add(new AccountBalanceVO(
                    String.valueOf(row.get("accountNo")),
                    String.valueOf(row.get("currency")),
                    ((Number) row.get("debit")).longValue(),
                    ((Number) row.get("credit")).longValue(),
                    ((Number) row.get("balance")).longValue()));
        }
        return rows;
    }

    // ------------------------------------------------------------ 调账

    /**
     * 提交调账申请，只落单不动账。
     *
     * @param dto 申请入参
     * @return 调账单
     */
    @Transactional
    public Adjustment create(AdjustmentDTO dto) {
        if (dto.reason() == null || dto.reason().isBlank()) {
            throw new BizException("调账原因必填，否则事后没人说得清这笔钱为什么动");
        }
        if (dto.amountMinor() <= 0) {
            throw new BizException("调账金额必须大于 0");
        }
        if (dto.accountNo() == null || dto.accountNo().isBlank()) {
            throw new BizException("调账科目不能为空");
        }
        Adjustment adjust = new Adjustment();
        adjust.setAdjustNo(IdGen.next("ADJ"));
        adjust.setBizDate(dto.bizDate() == null ? LocalDate.now() : dto.bizDate());
        adjust.setAdjustType(dto.adjustType() == null ? "MANUAL" : dto.adjustType());
        adjust.setRefNo(dto.refNo());
        adjust.setMerchantNo(dto.merchantNo());
        adjust.setAccountNo(dto.accountNo());
        adjust.setDirection(dto.direction() == null ? Enums.Direction.DEBIT : dto.direction());
        adjust.setAmountMinor(dto.amountMinor());
        adjust.setCurrency(dto.currency());
        adjust.setReason(dto.reason().trim());
        adjust.setStatus("PENDING");
        adjust.setApplyBy(CurrentOperator.username());
        adjustmentMapper.insert(adjust);
        return adjust;
    }

    /**
     * 审批调账：通过则记账并生成凭证，驳回则只改状态。
     *
     * @param adjustNo 调账单号
     * @param approve  是否通过
     * @param remark   审批意见，可空
     * @return 调账单
     */
    @Transactional
    public Adjustment audit(String adjustNo, boolean approve, String remark) {
        Adjustment adjust = adjustmentMapper.selectOne(Wrappers.<Adjustment>lambdaQuery()
                .eq(Adjustment::getAdjustNo, adjustNo));
        if (adjust == null) {
            throw new BizException("调账单不存在：" + adjustNo);
        }
        if (!"PENDING".equals(adjust.getStatus())) {
            throw new BizException("调账单已处理，状态：" + adjust.getStatus());
        }
        adjust.setApproveBy(CurrentOperator.username());
        adjust.setApprovedAt(LocalDateTime.now());
        if (!approve) {
            adjust.setStatus("REJECTED");
            adjust.setReason(adjust.getReason() + (remark == null || remark.isBlank() ? "" : "；驳回意见：" + remark));
            adjustmentMapper.updateById(adjust);
            return adjust;
        }

        Enums.Direction counter = adjust.getDirection() == Enums.Direction.DEBIT
                ? Enums.Direction.CREDIT : Enums.Direction.DEBIT;
        List<PostingDTO> postings = List.of(
                new PostingDTO(adjust.getAccountNo(), adjust.getAccountNo(), Enums.AccountType.ASSET,
                        adjust.getDirection(), adjust.getAmountMinor(), adjust.getCurrency()),
                new PostingDTO(ADJUST_COUNTER_ACCOUNT, "平台调账待处理", Enums.AccountType.ASSET,
                        counter, adjust.getAmountMinor(), adjust.getCurrency()));
        String txnId = ledgerService.post(Enums.LedgerBizType.ACCOUNT_RECHARGE, adjust.getAdjustNo(), postings);
        Optional<Voucher> voucher = issue(txnId);

        adjust.setStatus("POSTED");
        adjust.setVoucherNo(voucher.map(Voucher::getVoucherNo).orElse(null));
        adjustmentMapper.updateById(adjust);
        return adjust;
    }

    /** 调账单分页：待处理的排前面。 */
    public Page<Adjustment> pageAdjustments(String status, int page, int size) {
        return adjustmentMapper.selectPage(
                new Page<>(Math.max(1, page), Math.max(1, Math.min(200, size))),
                Wrappers.<Adjustment>lambdaQuery()
                        .eq(status != null && !status.isBlank(), Adjustment::getStatus, status)
                        .orderByDesc(Adjustment::getId));
    }
}