package com.chaipay.ledger.repository;

import com.chaipay.ledger.entity.LedgerAccount;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * 会计科目仓储。
 */
public interface LedgerAccountRepository extends JpaRepository<LedgerAccount, Long> {

    /** 按科目编码查询，用于「不存在则建」的兜底。 */
    Optional<LedgerAccount> findByAccountNo(String accountNo);

    /** 全部科目，按编码排序，后台科目表直接用它。 */
    List<LedgerAccount> findAllByOrderByAccountNoAsc();
}