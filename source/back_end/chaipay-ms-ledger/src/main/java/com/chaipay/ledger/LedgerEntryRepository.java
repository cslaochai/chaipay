package com.chaipay.ledger;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface LedgerEntryRepository extends JpaRepository<LedgerEntry, Long> {

    List<LedgerEntry> findByTxnIdOrderByIdAsc(String txnId);

    List<LedgerEntry> findByAccountNoOrderByIdAsc(String accountNo);

    List<LedgerEntry> findAllByOrderByIdDesc();

    List<LedgerEntry> findByBizTypeOrderByIdDesc(com.chaipay.common.Enums.LedgerBizType bizType);

    /** 借-贷 口径：资产/费用借增，负债/收入贷增，看余额时按账户类型解读 */
    @Query(value = "select coalesce(sum(case when direction = 'DEBIT' then amount_minor else -amount_minor end), 0) " +
            "from ledger_entry where account_no = ?1", nativeQuery = true)
    long balanceOf(@Param("accountNo") String accountNo);

    @Query(value = "select currency, " +
            "sum(case when direction = 'DEBIT' then amount_minor else 0 end) as debit, " +
            "sum(case when direction = 'CREDIT' then amount_minor else 0 end) as credit " +
            "from ledger_entry group by currency", nativeQuery = true)
    List<Object[]> trialBalance();
}
