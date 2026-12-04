package com.corridor.ledger;

import com.corridor.common.BizException;
import com.corridor.common.Enums;
import com.corridor.common.IdGen;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 双分录账本内核。
 * 三条铁律：金额恒为正、同一笔交易借贷必平、分录只追加不修改。
 * 任何一条不满足，直接抛异常拒绝入账——宁可记账失败，也不能记错账。
 */
@Service
public class LedgerService {

    private final LedgerAccountRepository accountRepository;
    private final LedgerEntryRepository entryRepository;

    public LedgerService(LedgerAccountRepository accountRepository, LedgerEntryRepository entryRepository) {
        this.accountRepository = accountRepository;
        this.entryRepository = entryRepository;
    }

    @Transactional
    public String post(Enums.LedgerBizType bizType, String refNo, List<Posting> postings) {
        if (postings == null || postings.size() < 2) {
            throw new BizException(HttpStatus.INTERNAL_SERVER_ERROR, "记账失败：至少需要一借一贷");
        }

        String currency = postings.getFirst().currency();
        long debitTotal = 0;
        long creditTotal = 0;

        for (Posting p : postings) {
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
        for (Posting p : postings) {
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
            entryRepository.save(entry);
        }
        return txnId;
    }

    /** 供上层预热科目用：并发首次记账时两个线程同时建同一个科目，会撞唯一键 */
    public void ensureAccount(Posting p) {
        accountRepository.findByAccountNo(p.accountNo()).orElseGet(() -> {
            LedgerAccount account = new LedgerAccount();
            account.setAccountNo(p.accountNo());
            account.setName(p.accountName());
            account.setType(p.accountType());
            account.setCurrency(p.currency());
            account.setOwnerRef(p.accountName());
            return accountRepository.save(account);
        });
    }

    public long balanceOf(String accountNo) {
        return entryRepository.balanceOf(accountNo);
    }

    public List<LedgerEntry> entriesOfTxn(String txnId) {
        return entryRepository.findByTxnIdOrderByIdAsc(txnId);
    }

    public List<LedgerEntry> entriesOfRef(String refNo) {
        return entryRepository.findAllByOrderByIdDesc().stream()
                .filter(e -> e.getRefNo().equals(refNo))
                .toList();
    }

    public List<LedgerAccount> accounts() {
        return accountRepository.findAllByOrderByAccountNoAsc();
    }

    public List<TrialBalanceRow> trialBalance() {
        return entryRepository.trialBalance().stream()
                .map(row -> {
                    String currency = (String) row[0];
                    long debit = ((Number) row[1]).longValue();
                    long credit = ((Number) row[2]).longValue();
                    return new TrialBalanceRow(currency, debit, credit, debit - credit, debit == credit);
                })
                .toList();
    }

    public record TrialBalanceRow(String currency, long debitTotalMinor, long creditTotalMinor,
                                  long diffMinor, boolean balanced) {
    }
}
