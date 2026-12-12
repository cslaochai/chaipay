package com.chaipay.fx.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.common.mybatis.BaseRepository;
import com.chaipay.fx.entity.FxGainLoss;

import java.time.LocalDate;
import java.util.List;

/**
 * 汇兑损益仓储：按业务日期汇总当日损益。
 */
public interface FxGainLossRepository extends BaseRepository<FxGainLoss> {

    /** 某日全部损益记录。 */
    default List<FxGainLoss> findByBizDate(LocalDate date) {
        return selectList(Wrappers.<FxGainLoss>lambdaQuery()
                .eq(FxGainLoss::getBizDate, date)
                .orderByAsc(FxGainLoss::getCurrency));
    }

    /** 最近损益，页面列表用。 */
    default List<FxGainLoss> findRecent(int limit) {
        int size = Math.min(Math.max(limit, 1), 200);
        return selectList(Wrappers.<FxGainLoss>lambdaQuery()
                .orderByDesc(FxGainLoss::getId)
                .last("LIMIT " + size));
    }
}