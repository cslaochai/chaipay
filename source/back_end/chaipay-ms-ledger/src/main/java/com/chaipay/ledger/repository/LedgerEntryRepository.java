package com.chaipay.ledger.repository;

import com.chaipay.common.enums.Enums;
import com.chaipay.ledger.entity.LedgerEntry;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

/**
 * 分录仓储：查询与余额汇总都走这里，余额不做冗余存储。
 */
public interface LedgerEntryRepository extends JpaRepository<LedgerEntry, Long> {

    /** 查一笔业务的全部分录，按发生顺序。 */
    List<LedgerEntry> findByTxnIdOrderByIdAsc(String txnId);

    /** 查某个科目的明细。 */
    List<LedgerEntry> findByAccountNoOrderByIdAsc(String accountNo);

    /** 后台列表：最新分录优先。 */
    List<LedgerEntry> findAllByOrderByIdDesc();

    /** 按业务类型查明细。 */
    List<LedgerEntry> findByBizTypeOrderByIdDesc(com.chaipay.common.enums.Enums.LedgerBizType bizType);

    /** 借-贷 口径：资产/费用借增，负债/收入贷增，看余额时按账户类型解读 */
    @Query(value = "select coalesce(sum(case when direction = 'DEBIT' then amount_minor else -amount_minor end), 0) " +
            "from ledger_entry where account_no = ?1", nativeQuery = true)
    long balanceOf(@Param("accountNo") String accountNo);

    /** 试算平衡：按币种汇总借贷合计，返回 [币种, 借方合计, 贷方合计]。 */
    @Query(value = "select currency, " +
            "sum(case when direction = 'DEBIT' then amount_minor else 0 end) as debit, " +
            "sum(case when direction = 'CREDIT' then amount_minor else 0 end) as credit " +
            "from ledger_entry group by currency", nativeQuery = true)
    List<Object[]> trialBalance();
}