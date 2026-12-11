package com.chaipay.open.wallet.account.repository;

import com.chaipay.open.wallet.account.entity.PayAccountTxn;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
/**
 * 账户流水仓储：分页查某个账户的收支明细，并汇总余额与冻结额。
 */

public interface PayAccountTxnRepository extends JpaRepository<PayAccountTxn, Long> {

    Page<PayAccountTxn> findByAccountNoOrderByIdDesc(String accountNo, Pageable pageable);

    List<PayAccountTxn> findTop20ByAccountNoOrderByIdDesc(String accountNo);

    List<PayAccountTxn> findByBizNo(String bizNo);

    /**
     * 对账用：净额只统计真正改变账户总余额的动作。
     * FREEZE/UNFREEZE 只是可用与冻结之间的腾挪，总额没变，算进来会把账算花。
     */
    @Query("select coalesce(sum(case when t.direction = 'IN' then t.amountMinor else -t.amountMinor end), 0) "
            + "from PayAccountTxn t where t.accountNo = :accountNo "
            + "and t.bizType in ('RECHARGE','PAY','WITHDRAW','WITHDRAW_REFUND','WITHDRAW_FEE')")
    long netAmountOf(@Param("accountNo") String accountNo);

    long countByAccountNo(String accountNo);

    @Query("select coalesce(sum(t.amountMinor), 0) from PayAccountTxn t where t.bizType = :bizType")
    long sumByBizType(@Param("bizType") String bizType);
}
