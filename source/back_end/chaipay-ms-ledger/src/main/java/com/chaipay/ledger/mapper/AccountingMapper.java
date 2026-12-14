package com.chaipay.ledger.mapper;

import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

/**
 * 会计口径统计 Mapper：科目余额与期间发生额都在库里聚合，只回一页。
 */
public interface AccountingMapper {

    /**
     * 科目余额表：按科目 + 币种汇总借贷发生额与余额。
     *
     * @param currency 币种，空表示全部
     * @param limit    最大行数
     * @return 每行含 accountNo / currency / debit / credit / balance
     */
    @Select("<script>select account_no as accountNo, currency as currency, "
            + "sum(case when direction = 'DEBIT' then amount_minor else 0 end) as debit, "
            + "sum(case when direction = 'CREDIT' then amount_minor else 0 end) as credit, "
            + "sum(case when direction = 'DEBIT' then amount_minor else -amount_minor end) as balance "
            + "from ledger_entry "
            + "<if test='currency != null'>where currency = #{currency}</if> "
            + "group by account_no, currency order by account_no limit #{limit}</script>")
    List<Map<String, Object>> accountBalances(@Param("currency") String currency, @Param("limit") int limit);

    /**
     * 某天出现过的记账批次号。
     *
     * @param start 当天 00:00
     * @param end   次日 00:00
     * @param limit 最大条数
     * @return 批次号
     */
    @Select("select distinct txn_id from ledger_entry where created_at >= #{start} and created_at < #{end} "
            + "order by txn_id limit #{limit}")
    List<String> txnIdsOfDay(@Param("start") java.time.LocalDateTime start,
                             @Param("end") java.time.LocalDateTime end,
                             @Param("limit") int limit);
}