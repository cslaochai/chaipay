package com.chaipay.ledger.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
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

import java.util.ArrayList;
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

    /**
     * 科目分页检索：关键字（科目号/名称）、类型、币种都下推到数据库。
     *
     * <p>科目有几万个（每个商户每个币种一个待结算科目），整表下发一次一兆多、要五秒；
     * 页面只显示一页，余额也只算这一页的。
     *
     * @param keyword  科目号或名称模糊匹配，可空
     * @param type     科目类型，可空
     * @param currency 币种，可空
     * @param page     页码，从 1 开始
     * @param size     每页条数，收敛到 1..200
     * @return 分页结果
     */
    public Page<LedgerAccount> pageAccounts(String keyword, String type, String currency, int page, int size) {
        LambdaQueryWrapper<LedgerAccount> query = Wrappers.lambdaQuery();
        if (keyword != null && !keyword.isBlank()) {
            String kw = keyword.trim();
            query.and(w -> w.like(LedgerAccount::getAccountNo, kw).or().like(LedgerAccount::getName, kw));
        }
        if (type != null && !type.isBlank()) {
            query.eq(LedgerAccount::getType, Enums.AccountType.valueOf(type.trim().toUpperCase()));
        }
        if (currency != null && !currency.isBlank()) {
            query.eq(LedgerAccount::getCurrency, currency.trim().toUpperCase());
        }
        query.orderByAsc(LedgerAccount::getAccountNo);
        return accountMapper.selectPage(new Page<>(Math.max(1, page), Math.max(1, Math.min(200, size))), query);
    }

    /**
     * 平台欠商户的钱：L-PAYABLE 科目按户按币种聚合，只留有余额的。
     *
     * <p>一次联表聚合取代逐个科目算余额；看板与结算页共用这一份结果，口径不会分叉。
     *
     * @return 待结算科目行
     */
    public List<PayableAccount> payableAccounts() {
        List<PayableAccount> rows = new ArrayList<>();
        for (Map<String, Object> row : accountMapper.payableAccounts()) {
            rows.add(new PayableAccount(String.valueOf(row.get("accountNo")),
                    String.valueOf(row.get("accountName")),
                    String.valueOf(row.get("currency")),
                    ((Number) row.get("payableMinor")).longValue()));
        }
        return rows;
    }

    /**
     * 待结算按币种汇总：看板口径，金额与户数同一条 SQL 出。
     *
     * @return 每个币种的应付金额与户数
     */
    public List<PayableCurrency> payableByCurrency() {
        List<PayableCurrency> rows = new ArrayList<>();
        for (Map<String, Object> row : accountMapper.payableByCurrency()) {
            rows.add(new PayableCurrency(String.valueOf(row.get("currency")),
                    ((Number) row.get("payableMinor")).longValue(),
                    ((Number) row.get("accountCount")).longValue()));
        }
        return rows;
    }

    /**
     * 单个商户的待结算科目行：按前缀直查，商户门户首页用。
     *
     * @param merchantNo 商户号
     * @return 待结算科目行
     */
    public List<PayableAccount> payableAccountsOf(String merchantNo) {
        List<PayableAccount> rows = new ArrayList<>();
        for (Map<String, Object> row : accountMapper.payableAccountsOfMerchant(merchantNo)) {
            rows.add(new PayableAccount(String.valueOf(row.get("accountNo")),
                    String.valueOf(row.get("accountName")),
                    String.valueOf(row.get("currency")),
                    ((Number) row.get("payableMinor")).longValue()));
        }
        return rows;
    }

    /**
     * 待结算科目行。
     *
     * @param accountNo   科目编码，形如 L-PAYABLE:商户号:币种
     * @param accountName 科目名称
     * @param currency    结算币种
     * @param payableMinor 应付金额（分）
     */
    public record PayableAccount(String accountNo, String accountName, String currency, long payableMinor) {
    }

    /**
     * 待结算币种汇总。
     *
     * @param currency     结算币种
     * @param payableMinor 应付金额（分）
     * @param accountCount 涉及商户科目数
     */
    public record PayableCurrency(String currency, long payableMinor, long accountCount) {
    }

    /**
     * 待结算分页：关键字过滤与分页在库里完成，只回一页。
     *
     * @param keyword  商户名或账户号关键字，可空
     * @param pageNum  页码，从 1 开始
     * @param pageSize 每页条数，1~200
     * @return 行与总数
     */
    public PayablePage payableAccountsPage(String keyword, int pageNum, int pageSize) {
        String kw = keyword == null || keyword.isBlank() ? null : "%" + keyword.trim() + "%";
        int size = Math.max(1, Math.min(200, pageSize));
        com.baomidou.mybatisplus.extension.plugins.pagination.Page<Map<String, Object>> query =
                new com.baomidou.mybatisplus.extension.plugins.pagination.Page<>(Math.max(1, pageNum), size);
        // 子查询里带 GROUP BY / HAVING，关掉 count 列优化，让插件包一层 COUNT(*) 子查询
        query.setOptimizeCountSql(false);
        com.baomidou.mybatisplus.core.metadata.IPage<Map<String, Object>> result =
                accountMapper.payableAccountsPage(query, kw);
        List<PayableAccount> rows = new ArrayList<>();
        for (Map<String, Object> row : result.getRecords()) {
            rows.add(new PayableAccount(String.valueOf(row.get("accountNo")),
                    String.valueOf(row.get("accountName")),
                    String.valueOf(row.get("currency")),
                    ((Number) row.get("payableMinor")).longValue()));
        }
        return new PayablePage(rows, result.getTotal());
    }

    /**
     * 待结算分页结果。
     *
     * @param rows  当前页
     * @param total 满足条件的总行数
     */
    public record PayablePage(List<PayableAccount> rows, long total) {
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