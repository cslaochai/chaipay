package com.chaipay.open.wallet.account.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.common.enums.Enums;
import com.chaipay.common.mybatis.BaseRepository;
import com.chaipay.open.wallet.account.entity.PayAccount;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 账户余额变更全部走「带条件的 UPDATE」，不用 select-then-update。
 *
 * <p>原因很直接：两个请求同时读到余额 100、都判断「够扣 100」，再各自写回 0，钱就被扣了两次。
 * 条件更新把「判断够不够」和「扣减」压进同一条 SQL，数据库的行锁保证只有一个能成功，
 * 返回行数 0 就代表余额不足或账户状态不对。这条比加分布式锁便宜得多，也不会因为锁超时把请求拖死。
 */
public interface PayAccountRepository extends BaseRepository<PayAccount> {

    /** 按账户号查询。 */
    default Optional<PayAccount> findByAccountNo(String accountNo) {
        return Optional.ofNullable(selectOne(Wrappers.<PayAccount>lambdaQuery()
                .eq(PayAccount::getAccountNo, accountNo)));
    }

    /** 某主体某币种的唯一账户。 */
    default Optional<PayAccount> findFirstByOwnerTypeAndOwnerIdAndCurrency(String ownerType, String ownerId,
                                                                          String currency) {
        return selectList(Wrappers.<PayAccount>lambdaQuery()
                .eq(PayAccount::getOwnerType, ownerType)
                .eq(PayAccount::getOwnerId, ownerId)
                .eq(PayAccount::getCurrency, currency)
                .last("LIMIT 1")).stream().findFirst();
    }

    /** 某一主体的全部账户：商户控制台按户列余额，一个币种一个账户。 */
    default List<PayAccount> findByOwnerTypeAndOwnerIdOrderByCurrencyAsc(String ownerType, String ownerId) {
        return selectList(Wrappers.<PayAccount>lambdaQuery()
                .eq(PayAccount::getOwnerType, ownerType)
                .eq(PayAccount::getOwnerId, ownerId)
                .orderByAsc(PayAccount::getCurrency));
    }

    /**
     * 账户检索：主体类型 + 账户号/主体名关键字，LIMIT 下推。
     *
     * <p>一万七千个账户整表下发是六兆，页面只需要一屏；要查谁就搜谁。
     *
     * @param ownerType 主体类型，空则不过滤
     * @param keyword   账户号、主体号或主体名模糊匹配，空则不过滤
     * @param limit     返回条数
     * @return 账户
     */
    default List<PayAccount> search(String ownerType, String keyword, int limit) {
        return selectList(Wrappers.<PayAccount>lambdaQuery()
                .eq(ownerType != null && !ownerType.isBlank(), PayAccount::getOwnerType, ownerType)
                .and(keyword != null && !keyword.isBlank(),
                        w -> w.like(PayAccount::getAccountNo, keyword.trim())
                                .or().like(PayAccount::getOwnerId, keyword.trim())
                                .or().like(PayAccount::getOwnerName, keyword.trim()))
                .orderByDesc(PayAccount::getId)
                .last("LIMIT " + limit));
    }

    /**
     * 账户列表分页：四万多个账户，条件与总数都在库里算。
     *
     * @param ownerType 主体类型，可空
     * @param keyword   账户号/主体号/主体名，可空
     * @param page      分页对象
     * @return 分页结果
     */
    default com.baomidou.mybatisplus.core.metadata.IPage<PayAccount> page(
            String ownerType, String keyword,
            com.baomidou.mybatisplus.extension.plugins.pagination.Page<PayAccount> page) {
        boolean hasKeyword = keyword != null && !keyword.isBlank();
        String kw = hasKeyword ? keyword.trim() : null;
        return selectPage(page, Wrappers.<PayAccount>lambdaQuery()
                .eq(ownerType != null && !ownerType.isBlank(), PayAccount::getOwnerType, ownerType)
                .and(hasKeyword, w -> w.like(PayAccount::getAccountNo, kw)
                        .or().like(PayAccount::getOwnerId, kw)
                        .or().like(PayAccount::getOwnerName, kw))
                .orderByDesc(PayAccount::getId));
    }

    /** 账户总量与余额合计，页面头部展示用。 */
    @Select("SELECT COUNT(*) AS cnt, COALESCE(SUM(available_minor), 0) AS available, "
            + "COALESCE(SUM(frozen_minor), 0) AS frozen FROM pay_account")
    Map<String, Object> summary();

    /** 冻结：可用转为冻结，余额不足或账户非正常态时返回 0。 */
    @Update("UPDATE pay_account SET available_minor = available_minor - #{amount}, "
            + "frozen_minor = frozen_minor + #{amount}, updated_at = NOW() "
            + "WHERE account_no = #{accountNo} AND status = #{activeStatus} AND available_minor >= #{amount}")
    int freeze(@Param("accountNo") String accountNo,
               @Param("amount") long amount,
               @Param("activeStatus") Enums.PayAccountStatus activeStatus);

    /** 解冻：冻结还原为可用。 */
    @Update("UPDATE pay_account SET available_minor = available_minor + #{amount}, "
            + "frozen_minor = frozen_minor - #{amount}, updated_at = NOW() "
            + "WHERE account_no = #{accountNo} AND frozen_minor >= #{amount}")
    int unfreeze(@Param("accountNo") String accountNo, @Param("amount") long amount);

    /** 冻结资金出账：从冻结额直接扣走。 */
    @Update("UPDATE pay_account SET frozen_minor = frozen_minor - #{amount}, updated_at = NOW() "
            + "WHERE account_no = #{accountNo} AND frozen_minor >= #{amount}")
    int debitFrozen(@Param("accountNo") String accountNo, @Param("amount") long amount);

    /** 入账：可用余额增加。 */
    @Update("UPDATE pay_account SET available_minor = available_minor + #{amount}, updated_at = NOW() "
            + "WHERE account_no = #{accountNo} AND status = #{activeStatus}")
    int creditAvailable(@Param("accountNo") String accountNo,
                        @Param("amount") long amount,
                        @Param("activeStatus") Enums.PayAccountStatus activeStatus);

    /** 直接扣减可用余额：用于演示「并发重复扣款」，条件更新保证只有余额够的那条能扣成 */
    @Update("UPDATE pay_account SET available_minor = available_minor - #{amount}, updated_at = NOW() "
            + "WHERE account_no = #{accountNo} AND status = #{activeStatus} AND available_minor >= #{amount}")
    int debitAvailable(@Param("accountNo") String accountNo,
                       @Param("amount") long amount,
                       @Param("activeStatus") Enums.PayAccountStatus activeStatus);

    /** 提现受理：本金与手续费一起从可用扣走，本金进冻结等银行回执 */
    @Update("UPDATE pay_account SET available_minor = available_minor - #{total}, "
            + "frozen_minor = frozen_minor + #{amount}, updated_at = NOW() "
            + "WHERE account_no = #{accountNo} AND status = #{activeStatus} AND available_minor >= #{total}")
    int withdrawApply(@Param("accountNo") String accountNo,
                      @Param("amount") long amount,
                      @Param("total") long total,
                      @Param("activeStatus") Enums.PayAccountStatus activeStatus);

    /** 出款到账：冻结额核销。 */
    @Update("UPDATE pay_account SET frozen_minor = frozen_minor - #{amount}, updated_at = NOW() "
            + "WHERE account_no = #{accountNo} AND frozen_minor >= #{amount}")
    int withdrawSettle(@Param("accountNo") String accountNo, @Param("amount") long amount);

    /** 出款失败：本金退回可用，手续费一并退（先收后退，账面不留无依据的收入） */
    @Update("UPDATE pay_account SET frozen_minor = frozen_minor - #{amount}, "
            + "available_minor = available_minor + #{total}, updated_at = NOW() "
            + "WHERE account_no = #{accountNo} AND frozen_minor >= #{amount}")
    int withdrawFail(@Param("accountNo") String accountNo,
                     @Param("amount") long amount,
                     @Param("total") long total);
}
