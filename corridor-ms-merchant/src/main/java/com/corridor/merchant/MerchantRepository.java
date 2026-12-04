package com.corridor.merchant;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface MerchantRepository extends JpaRepository<Merchant, Long> {

    Optional<Merchant> findByMerchantNo(String merchantNo);

    List<Merchant> findAllByOrderByIdDesc();
}
