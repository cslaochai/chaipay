package com.chaipay.ledger.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.common.enums.Enums;
import com.chaipay.common.exception.BizException;
import com.chaipay.common.util.IdGen;
import com.chaipay.ledger.dto.PostingDTO;
import com.chaipay.ledger.entity.LedgerAccount;
import com.chaipay.ledger.entity.LedgerEntry;
import com.chaipay.ledger.mapper.LedgerAccountMapper;
import com.chaipay.ledger.mapper.LedgerEntryMapper;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

/**
 * 双分录账本内核。
 * 三条铁律：金额恒为正、同一笔交易借贷必平、分录只追加不修改。
 * 任何一条不满足，直接抛异常拒绝入账——宁可记账失败，也不能记错账。
 */
@Service
public class LedgerService {

    private final LedgerAccountMapper accountMapper;
    private final LedgerEntryMapper entryMapper;

    public LedgerService(LedgerAccountMapper accountMapper, LedgerEntryMapper entryMapper) {
        this.accountMapper = accountMapper;
        this.entryMapper = entryMapper;
    }

    /**
     * 记一笔账：校验借贷平衡后按批次号落多行分录。
     *
     * @param bizType  业务类型
     * @param refNo    关联业务单号
     * @param postings 分录列表，至少一借一贷，币种必须一致
     * @return 本次记账批次号 txnId
     */
    @Transactional
    public String post(Enums.LedgerBizType bizType, String refNo, List<PostingDTO> postings) {
        if (postings == null || postings.size() < 2) {
            throw new BizException(HttpStatus.INTERNAL_SERVER_ERROR, "记账失败：至少需要一借一贷");
        }

        String currency = postings.getFirst().currency();
        long debitTotal = 0;
        long creditTotal = 0;

        for (PostingDTO p : postings) {
            if (!currency.equals(p.currency())) {
                throw new BizException(HttpStatus.INTERNAL_SERVER_ERROR,
                        "记账失败：同一笔分录币种不一致 " + currency + " vs " + p.currency());
            }
            if (p.amountMinor() <= 0) {
                throw new BizException(HttpStatus.INTERNAL_SERVER_ERROR, "记账失败：分录金额必须为正");
            }
            if (p.direction() == Enums.Direction.DEBIT) {
                debitTotal += p.amountMinor();
            } else {
                creditTotal += p.amountMinor();
            }
        }

        if (debitTotal != creditTotal) {
            throw new BizException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "记账失败：借贷不平，借 " + debitTotal + " / 贷 " + creditTotal + "（" + refNo + "）");
        }

        String txnId = IdGen.next("TXN");
        for (PostingDTO p : postings) {
            ensureAccount(p);
            LedgerEntry entry = new LedgerEntry();
            entry.setEntryNo(IdGen.next("ENT"));
            entry.setTxnId(txnId);
            entry.setAccountNo(p.accountNo());
            entry.setDirection(p.direction());
            entry.setAmountMinor(p.amountMinor());
            entry.setCurrency(p.currency());
            entry.setBizType(bizType);
            entry.setRefNo(refNo);
            entryMapper.insert(entry);
        }
        return txnId;
    }

    /** 供上层预热科目用：并发首次记账时两个线程同时建同一个科目，会撞唯一键 */
    public void ensureAccount(PostingDTO p) {
        LedgerAccount exists = accountMapper.selectOne(
                Wrappers.<LedgerAccount>lambdaQuery().eq(LedgerAccount::getAccountNo, p.accountNo()));
        if (exists != null) {
            return;
        }
        LedgerAccount account = new LedgerAccount();
        account.setAccountNo(p.accountNo());
        account.setName(p.accountName());
        account.setType(p.accountType());
        account.setCurrency(p.currency());
        account.setOwnerRef(p.accountName());
        accountMapper.insert(account);
    }

    /** 科目余额：借减贷，按科目类型解读正负。 */
    public long balanceOf(String accountNo) {
        return entryMapper.balanceOf(accountNo);
    }

    /** 查一笔记账批次的全部分录。 */
    public List<LedgerEntry> entriesOfTxn(String txnId) {
        return entryMapper.selectList(Wrappers.<LedgerEntry>lambdaQuery()
                .eq(LedgerEntry::getTxnId, txnId)
                .orderByAsc(LedgerEntry::getId));
    }

    /** 按业务单号查分录，用于「这笔支付在账上怎么走的」追溯。 */
    public List<LedgerEntry> entriesOfRef(String refNo) {
        return entryMapper.selectList(Wrappers.<LedgerEntry>lambdaQuery()
                .eq(LedgerEntry::getRefNo, refNo)
                .orderByDesc(LedgerEntry::getId));
    }

    /** 全部科目，按编码排序。 */
    public List<LedgerAccount> accounts() {
        return accountMapper.selectList(Wrappers.<LedgerAccount>lambdaQuery()
                .orderByAsc(LedgerAccount::getAccountNo));
    }

    /** 试算平衡：逐币种比对借贷合计，diff 应为 0。 */
    public List<TrialBalanceRow> trialBalance() {
        return entryMapper.trialBalance().stream()
                .map(row -> {
                    String currency = String.valueOf(row.get("currency"));
                    long debit = ((Number) row.get("debit")).longValue();
                    long credit = ((Number) row.get("credit")).longValue();
                    return new TrialBalanceRow(currency, debit, credit, debit - credit, debit == credit);
                })
                .toList();
    }

    /**
     * 试算平衡行。
     *
     * @param currency         币种
     * @param debitTotalMinor  借方合计
     * @param creditTotalMinor 贷方合计
     * @param diffMinor        差额，正常为 0
     * @param balanced         是否已平衡
     */
    public record TrialBalanceRow(String currency, long debitTotalMinor, long creditTotalMinor,
                                  long diffMinor, boolean balanced) {
    }
}