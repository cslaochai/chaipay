package com.chaipay.fx.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.common.mybatis.BaseRepository;
import com.chaipay.fx.entity.FxQuote;

import java.util.Optional;

/**
 * 锁汇报价单仓储。
 */
public interface FxQuoteRepository extends BaseRepository<FxQuote> {

    /** 按报价单号查询。 */
    default Optional<FxQuote> findByQuoteNo(String quoteNo) {
        return Optional.ofNullable(selectOne(Wrappers.<FxQuote>lambdaQuery()
                .eq(FxQuote::getQuoteNo, quoteNo)));
    }
}
