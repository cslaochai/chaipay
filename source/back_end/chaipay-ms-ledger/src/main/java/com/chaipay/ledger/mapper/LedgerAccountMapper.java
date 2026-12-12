package com.chaipay.ledger.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.chaipay.ledger.entity.LedgerAccount;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

/**
 * 科目 Mapper：科目表只有单表增查，余额类汇总走下面那条联表 SQL。
 */
public interface LedgerAccountMapper extends BaseMapper<LedgerAccount> {

    /**
     * 商户待结算科目余额：科目与分录一次联表聚合，替代「查科目再逐个科目算余额」的 N+1。
     *
     * <p>L-PAYABLE 是负债科目，余额为贷减借；只返回仍有余额的科目，结清的不占列表。
     */
    @Select("SELECT a.account_no AS accountNo, a.name AS accountName, a.currency AS currency, "
            + "p.payableMinor AS payableMinor "
            + "FROM (SELECT account_no, "
            + "        SUM(CASE WHEN direction = 'CREDIT' THEN amount_minor ELSE -amount_minor END) AS payableMinor "
            + "      FROM ledger_entry WHERE account_no LIKE 'L-PAYABLE:%' "
            + "      GROUP BY account_no HAVING payableMinor > 0) p "
            + "JOIN ledger_account a ON a.account_no = p.account_no")
    List<Map<String, Object>> payableAccounts();

    /**
     * 待结算按币种汇总：看板只需要「每个币种欠多少、多少户」，不必把六千多行都组装出来。
     *
     * @return 每行含 currency / payableMinor / accountCount
     */
    @Select("SELECT a.currency AS currency, SUM(p.payableMinor) AS payableMinor, COUNT(*) AS accountCount "
            + "FROM (SELECT account_no, "
            + "        SUM(CASE WHEN direction = 'CREDIT' THEN amount_minor ELSE -amount_minor END) AS payableMinor "
            + "      FROM ledger_entry WHERE account_no LIKE 'L-PAYABLE:%' "
            + "      GROUP BY account_no HAVING payableMinor > 0) p "
            + "JOIN ledger_account a ON a.account_no = p.account_no "
            + "GROUP BY a.currency")
    List<Map<String, Object>> payableByCurrency();

    /**
     * 待结算分页：关键字、排序、LIMIT 全在库里做，`COUNT(*) OVER ()` 顺带带回总数，
     * 省掉一次重复聚合。金额大的排前面，运营先处理大额。
     *
     * @param keyword 已拼成 %kw% 的关键字，可空；匹配商户名或账户号
     * @param offset  偏移
     * @param limit   条数
     * @return 每行含 accountNo / accountName / currency / payableMinor / total
     */
    @Select("""
            <script>
            SELECT t.* , COUNT(*) OVER () AS total FROM (
              SELECT a.account_no AS accountNo, a.name AS accountName, a.currency AS currency,
                     p.payableMinor AS payableMinor
              FROM (SELECT account_no,
                           SUM(CASE WHEN direction = 'CREDIT' THEN amount_minor ELSE -amount_minor END) AS payableMinor
                    FROM ledger_entry WHERE account_no LIKE 'L-PAYABLE:%'
                    GROUP BY account_no HAVING payableMinor > 0) p
              JOIN ledger_account a ON a.account_no = p.account_no
              <where>
                <if test="keyword != null">a.name LIKE #{keyword} OR a.account_no LIKE #{keyword}</if>
              </where>
            ) t
            ORDER BY t.payableMinor DESC, t.accountNo ASC
            LIMIT #{offset}, #{limit}
            </script>
            """)
    List<Map<String, Object>> payableAccountsPage(@Param("keyword") String keyword,
                                                  @Param("offset") int offset,
                                                  @Param("limit") int limit);

    /**
     * 单个商户的待结算科目：按商户号前缀直查，不再把全部科目捞出来再过滤。
     *
     * @param merchantNo 商户号
     * @return 每行含 accountNo / accountName / currency / payableMinor
     */
    @Select("SELECT a.account_no AS accountNo, a.name AS accountName, a.currency AS currency, "
            + "p.payableMinor AS payableMinor "
            + "FROM (SELECT account_no, "
            + "        SUM(CASE WHEN direction = 'CREDIT' THEN amount_minor ELSE -amount_minor END) AS payableMinor "
            + "      FROM ledger_entry WHERE account_no LIKE CONCAT('L-PAYABLE:', #{merchantNo}, ':%') "
            + "      GROUP BY account_no HAVING payableMinor > 0) p "
            + "JOIN ledger_account a ON a.account_no = p.account_no")
    List<Map<String, Object>> payableAccountsOfMerchant(@Param("merchantNo") String merchantNo);
}