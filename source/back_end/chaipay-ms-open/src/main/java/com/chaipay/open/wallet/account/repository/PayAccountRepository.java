package com.chaipay.open.wallet.account.repository;

import com.chaipay.common.enums.Enums;
import com.chaipay.open.wallet.account.entity.PayAccount;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

/**
 * 账户余额变更全部走「带条件的 UPDATE」，不用 select-then-update。
 *
 * <p>原因很直接：两个请求同时读到余额 100、都判断「够扣 100」，再各自写回 0，钱就被扣了两次。
 * 条件更新把「判断够不够」和「扣减」压进同一条 SQL，数据库的行锁保证只有一个能成功，
 * 返回行数 0 就代表余额不足或账户状态不对。这条比加分布式锁便宜得多，也不会因为锁超时把请求拖死。
 *
 * <p>clearAutomatically：更新后同一事务里再读账户，必须让一级缓存失效，否则读到的是更新前快照。
 */
public interface PayAccountRepository extends JpaRepository<PayAccount, Long> {

    Optional<PayAccount> findByAccountNo(String accountNo);

    Optional<PayAccount> findFirstByOwnerTypeAndOwnerIdAndCurrency(String ownerType, String ownerId, String currency);

    /** 某一主体的全部账户：商户控制台按户列余额，一个币种一个账户。 */
    List<PayAccount> findByOwnerTypeAndOwnerIdOrderByCurrencyAsc(String ownerType, String ownerId);

    List<PayAccount> findAllByOrderByIdDesc();

    List<PayAccount> findByOwnerTypeOrderByIdDesc(String ownerType);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update PayAccount a set a.availableMinor = a.availableMinor - :amount, "
            + "a.frozenMinor = a.frozenMinor + :amount, a.updatedAt = CURRENT_TIMESTAMP "
            + "where a.accountNo = :accountNo and a.status = :activeStatus and a.availableMinor >= :amount")
    int freeze(@Param("accountNo") String accountNo,
               @Param("amount") long amount,
               @Param("activeStatus") Enums.PayAccountStatus activeStatus);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update PayAccount a set a.availableMinor = a.availableMinor + :amount, "
            + "a.frozenMinor = a.frozenMinor - :amount, a.updatedAt = CURRENT_TIMESTAMP "
            + "where a.accountNo = :accountNo and a.frozenMinor >= :amount")
    int unfreeze(@Param("accountNo") String accountNo, @Param("amount") long amount);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update PayAccount a set a.frozenMinor = a.frozenMinor - :amount, a.updatedAt = CURRENT_TIMESTAMP "
            + "where a.accountNo = :accountNo and a.frozenMinor >= :amount")
    int debitFrozen(@Param("accountNo") String accountNo, @Param("amount") long amount);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update PayAccount a set a.availableMinor = a.availableMinor + :amount, a.updatedAt = CURRENT_TIMESTAMP "
            + "where a.accountNo = :accountNo and a.status = :activeStatus")
    int creditAvailable(@Param("accountNo") String accountNo,
                        @Param("amount") long amount,
                        @Param("activeStatus") Enums.PayAccountStatus activeStatus);

    /** 直接扣减可用余额：用于演示「并发重复扣款」，条件更新保证只有余额够的那条能扣成 */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update PayAccount a set a.availableMinor = a.availableMinor - :amount, a.updatedAt = CURRENT_TIMESTAMP "
            + "where a.accountNo = :accountNo and a.status = :activeStatus and a.availableMinor >= :amount")
    int debitAvailable(@Param("accountNo") String accountNo,
                       @Param("amount") long amount,
                       @Param("activeStatus") Enums.PayAccountStatus activeStatus);

    /** 提现受理：本金与手续费一起从可用扣走，本金进冻结等银行回执 */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update PayAccount a set a.availableMinor = a.availableMinor - :total, "
            + "a.frozenMinor = a.frozenMinor + :amount, a.updatedAt = CURRENT_TIMESTAMP "
            + "where a.accountNo = :accountNo and a.status = :activeStatus and a.availableMinor >= :total")
    int withdrawApply(@Param("accountNo") String accountNo,
                      @Param("amount") long amount,
                      @Param("total") long total,
                      @Param("activeStatus") Enums.PayAccountStatus activeStatus);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update PayAccount a set a.frozenMinor = a.frozenMinor - :amount, a.updatedAt = CURRENT_TIMESTAMP "
            + "where a.accountNo = :accountNo and a.frozenMinor >= :amount")
    int withdrawSettle(@Param("accountNo") String accountNo, @Param("amount") long amount);

    /** 出款失败：本金退回可用，手续费一并退（先收后退，账面不留无依据的收入） */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update PayAccount a set a.frozenMinor = a.frozenMinor - :amount, "
            + "a.availableMinor = a.availableMinor + :total, a.updatedAt = CURRENT_TIMESTAMP "
            + "where a.accountNo = :accountNo and a.frozenMinor >= :amount")
    int withdrawFail(@Param("accountNo") String accountNo,
                     @Param("amount") long amount,
                     @Param("total") long total);
}
