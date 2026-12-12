package com.chaipay.fx.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.common.mybatis.BaseRepository;
import com.chaipay.fx.entity.FxPosition;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * 外汇头寸仓储：按币种 + 日期取当日头寸。
 */
public interface FxPositionRepository extends BaseRepository<FxPosition> {

    /** 取某币种某日的头寸，没有则空。 */
    default Optional<FxPosition> findByCurrencyAndDate(String currency, LocalDate date) {
        return Optional.ofNullable(selectOne(Wrappers.<FxPosition>lambdaQuery()
                .eq(FxPosition::getCurrency, currency)
                .eq(FxPosition::getPositionDate, date)
                .orderByDesc(FxPosition::getId)
                .last("LIMIT 1")));
    }

    /** 某日全部币种头寸，按币种排序。 */
    default List<FxPosition> findByDate(LocalDate date) {
        return selectList(Wrappers.<FxPosition>lambdaQuery()
                .eq(FxPosition::getPositionDate, date)
                .orderByAsc(FxPosition::getCurrency));
    }
}