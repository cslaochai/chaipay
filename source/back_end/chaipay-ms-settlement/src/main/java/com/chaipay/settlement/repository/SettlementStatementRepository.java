package com.chaipay.settlement.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.common.mybatis.BaseRepository;
import com.chaipay.settlement.entity.SettlementStatement;

import java.util.List;
import java.util.Optional;

/** 结算单仓储。 */
public interface SettlementStatementRepository extends BaseRepository<SettlementStatement> {

    /** 按结算单号查。 */
    default Optional<SettlementStatement> findByStatementNo(String statementNo) {
        return Optional.ofNullable(selectOne(Wrappers.<SettlementStatement>lambdaQuery()
                .eq(SettlementStatement::getStatementNo, statementNo)));
    }

    /** 某商户的结算单，新的在前。 */
    default List<SettlementStatement> findByMerchantNo(String merchantNo) {
        return selectList(Wrappers.<SettlementStatement>lambdaQuery()
                .eq(SettlementStatement::getMerchantNo, merchantNo)
                .orderByDesc(SettlementStatement::getId));
    }

    /** 全部结算单，新的在前。 */
    default List<SettlementStatement> listRecent(int limit) {
        return selectList(Wrappers.<SettlementStatement>lambdaQuery()
                .orderByDesc(SettlementStatement::getId)
                .last("LIMIT " + limit));
    }
}
