package com.chaipay.open.wallet.trade.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.common.mybatis.BaseRepository;
import com.chaipay.open.wallet.trade.entity.ChaipayRefund;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * 网关退款仓储：按交易号查退款记录，累计已退金额以此为准。
 */
public interface ChaipayRefundRepository extends BaseRepository<ChaipayRefund> {

    /** 按商户退款单号查询。 */
    default Optional<ChaipayRefund> findByOutRefundNo(String outRefundNo) {
        return Optional.ofNullable(selectOne(Wrappers.<ChaipayRefund>lambdaQuery()
                .eq(ChaipayRefund::getOutRefundNo, outRefundNo)));
    }

    /** 时间窗口内的退款，对账与报表用。 */
    default List<ChaipayRefund> findByCreatedAtBetween(LocalDateTime from, LocalDateTime to) {
        return selectList(Wrappers.<ChaipayRefund>lambdaQuery()
                .ge(ChaipayRefund::getCreatedAt, from)
                .lt(ChaipayRefund::getCreatedAt, to));
    }
}
