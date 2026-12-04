package com.corridor.fx;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface FxQuoteRepository extends JpaRepository<FxQuote, Long> {

    Optional<FxQuote> findByQuoteNo(String quoteNo);
}
