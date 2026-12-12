package com.chaipay.open.wallet.account.repository;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.chaipay.common.mybatis.BaseRepository;
import com.chaipay.open.wallet.account.entity.PayAccountTxn;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 账户流水仓储：分页查某个账户的收支明细，并汇总余额与冻结额。
 */
public interface PayAccountTxnRepository extends BaseRepository<PayAccountTxn> {

    /** 某账户的流水，分页。 */
    default IPage<PayAccountTxn> findByAccountNoOrderByIdDesc(String accountNo, Page<PayAccountTxn> page) {
        return selectPage(page, Wrappers.<PayAccountTxn>lambdaQuery()
                .eq(PayAccountTxn::getAccountNo, accountNo)
                .orderByDesc(PayAccountTxn::getId));
    }

    /** 某账户最近 20 条流水。 */
    default List<PayAccountTxn> findTop20ByAccountNoOrderByIdDesc(String accountNo) {
        return selectList(Wrappers.<PayAccountTxn>lambdaQuery()
                .eq(PayAccountTxn::getAccountNo, accountNo)
                .orderByDesc(PayAccountTxn::getId)
                .last("LIMIT 20"));
    }

    /** 按业务单号取流水的所有相关行。 */
    default List<PayAccountTxn> findByBizNo(String bizNo) {
        return selectList(Wrappers.<PayAccountTxn>lambdaQuery().eq(PayAccountTxn::getBizNo, bizNo));
    }

    /**
     * 对账用：净额只统计真正改变账户总余额的动作。
     * FREEZE/UNFREEZE 只是可用与冻结之间的腾挪，总额没变，算进来会把账算花。
     */
    @Select("SELECT COALESCE(SUM(CASE WHEN direction = 'IN' THEN amount_minor ELSE -amount_minor END), 0) "
            + "FROM pay_account_txn WHERE account_no = #{accountNo} "
            + "AND biz_type IN ('RECHARGE','PAY','WITHDRAW','WITHDRAW_REFUND','WITHDRAW_FEE')")
    long netAmountOf(@Param("accountNo") String accountNo);

    /** 某账户的流水条数。 */
    default long countByAccountNo(String accountNo) {
        Long total = selectCount(Wrappers.<PayAccountTxn>lambdaQuery()
                .eq(PayAccountTxn::getAccountNo, accountNo));
        return total == null ? 0L : total;
    }

    /** 按业务类型汇总金额。 */
    @Select("SELECT COALESCE(SUM(amount_minor), 0) FROM pay_account_txn WHERE biz_type = #{bizType}")
    long sumByBizType(@Param("bizType") String bizType);
}
