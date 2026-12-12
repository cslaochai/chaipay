package com.chaipay.open.wallet.account.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

/**
 * 账户对账的集合查询。
 *
 * <p>对账本质是两次 GROUP BY 后对账：账户余额 vs 流水净额、账户余额 vs 负债科目余额。
 * 逐个账户查一遍是一万七千次往返，一条 SQL 把差异行直接筛出来才是正常写法。
 */
@Mapper
public interface AccountReconMapper {

    /**
     * 差异账户：账户余额与流水净额或账本负债不一致的行。
     *
     * <p>流水只统计真正改变总额的动作，FREEZE / UNFREEZE 不计入；
     * 账本科目号固定为 LIAB:ACCT:&lt;accountNo&gt;，所以能按前缀一次性聚合。
     *
     * @return 每行含 account_no / owner_name / owner_type / available_minor / frozen_minor /
     *         account_total / txn_net / ledger_minor
     */
    @Select("SELECT a.account_no AS account_no, a.owner_name AS owner_name, a.owner_type AS owner_type, "
            + "a.available_minor AS available_minor, a.frozen_minor AS frozen_minor, "
            + "(a.available_minor + a.frozen_minor) AS account_total, "
            + "COALESCE(t.net, 0) AS txn_net, COALESCE(-l.bal, 0) AS ledger_minor "
            + "FROM pay_account a "
            + "LEFT JOIN (SELECT account_no, "
            + "SUM(CASE WHEN direction = 'IN' THEN amount_minor ELSE -amount_minor END) AS net "
            + "FROM pay_account_txn "
            + "WHERE biz_type IN ('RECHARGE','PAY','WITHDRAW','WITHDRAW_REFUND','WITHDRAW_FEE') "
            + "GROUP BY account_no) t ON t.account_no = a.account_no "
            + "LEFT JOIN (SELECT account_no, "
            + "SUM(CASE WHEN direction = 'CREDIT' THEN amount_minor ELSE -amount_minor END) AS bal "
            + "FROM ledger_entry WHERE account_no LIKE 'LIAB:ACCT:%' GROUP BY account_no) l "
            + "ON l.account_no = CONCAT('LIAB:ACCT:', a.account_no) "
            + "WHERE COALESCE(t.net, 0) <> (a.available_minor + a.frozen_minor) "
            + "OR COALESCE(-l.bal, 0) <> (a.available_minor + a.frozen_minor)")
    List<Map<String, Object>> mismatchAccounts();

    /**
     * 账户总数与余额合计。
     *
     * @return cnt / total_minor
     */
    @Select("SELECT COUNT(*) AS cnt, COALESCE(SUM(available_minor + frozen_minor), 0) AS total_minor "
            + "FROM pay_account")
    Map<String, Object> accountTotals();

    /**
     * 全体账户负债科目的余额合计（负债贷方为正）。
     *
     * @return 合计（分）
     */
    @Select("SELECT COALESCE(-SUM(CASE WHEN direction = 'CREDIT' THEN amount_minor ELSE -amount_minor END), 0) "
            + "FROM ledger_entry WHERE account_no LIKE 'LIAB:ACCT:%'")
    long ledgerLiabilityTotal();

    /**
     * 充值成功单合计。
     *
     * @return 合计（分）
     */
    @Select("SELECT COALESCE(SUM(amount_minor), 0) FROM pay_recharge_order WHERE status = 'SUCCESS'")
    long rechargeSuccessTotal();

    /**
     * 充值成功但缺渠道流水号的单数。
     *
     * @return 单数
     */
    @Select("SELECT COUNT(*) FROM pay_recharge_order WHERE status = 'SUCCESS' "
            + "AND (channel_txn_no IS NULL OR channel_txn_no = '')")
    long rechargeSuccessWithoutChannelNo();

    /**
     * 提现成功单合计。
     *
     * @return 合计（分）
     */
    @Select("SELECT COALESCE(SUM(amount_minor), 0) FROM pay_withdraw_order WHERE status = 'SUCCESS'")
    long withdrawSuccessTotal();
}