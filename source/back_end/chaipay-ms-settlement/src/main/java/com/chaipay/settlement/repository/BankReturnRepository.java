package com.chaipay.settlement.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.common.mybatis.BaseRepository;
import com.chaipay.settlement.entity.BankReturn;

import java.util.List;
import java.util.Optional;

/** 银行退票仓储。 */
public interface BankReturnRepository extends BaseRepository<BankReturn> {

    /** 某出款单的退票记录。 */
    default List<BankReturn> findByPayoutNo(String payoutNo) {
        return selectList(Wrappers.<BankReturn>lambdaQuery()
                .eq(BankReturn::getPayoutNo, payoutNo)
                .orderByAsc(BankReturn::getId));
    }

    /** 是否已有退票记录，用于幂等。 */
    default Optional<BankReturn> findByReturnNo(String returnNo) {
        return Optional.ofNullable(selectOne(Wrappers.<BankReturn>lambdaQuery()
                .eq(BankReturn::getReturnNo, returnNo)));
    }
}
