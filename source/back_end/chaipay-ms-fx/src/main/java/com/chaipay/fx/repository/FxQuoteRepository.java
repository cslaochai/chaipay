package com.chaipay.fx.repository;

import com.chaipay.fx.entity.FxQuote;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/**
 * 锁汇报价单仓储。
 */
public interface FxQuoteRepository extends JpaRepository<FxQuote, Long> {

    /** 按报价单号查询。 */
    Optional<FxQuote> findByQuoteNo(String quoteNo);
}