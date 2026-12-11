package com.chaipay.ledger.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.chaipay.ledger.entity.LedgerEntry;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

/**
 * 分录 Mapper：单表增查走 BaseMapper，汇总类统计用 @Select 直接写 SQL。
 */
public interface LedgerEntryMapper extends BaseMapper<LedgerEntry> {

    /**
     * 科目余额：借减贷。余额不落库，每次现算。
     *
     * @param accountNo 科目编码
     * @return 余额（分），借方为正
     */
    @Select("select coalesce(sum(case when direction = 'DEBIT' then amount_minor else -amount_minor end), 0) "
            + "from ledger_entry where account_no = #{accountNo}")
    long balanceOf(@Param("accountNo") String accountNo);

    /**
     * 试算平衡：按币种汇总借贷合计。
     *
     * @return 每行含 currency / debit / credit
     */
    @Select("select currency, "
            + "sum(case when direction = 'DEBIT' then amount_minor else 0 end) as debit, "
            + "sum(case when direction = 'CREDIT' then amount_minor else 0 end) as credit "
            + "from ledger_entry group by currency")
    List<Map<String, Object>> trialBalance();
}