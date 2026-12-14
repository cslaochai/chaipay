package com.chaipay.settlement.split.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.common.mybatis.BaseRepository;
import com.chaipay.settlement.split.entity.SplitReceiver;

import java.util.List;

/** 分账接收方仓储。 */
public interface SplitReceiverRepository extends BaseRepository<SplitReceiver> {

    /** 规则下全部接收方，按摊分顺序。 */
    default List<SplitReceiver> listByRule(String ruleNo) {
        return selectList(Wrappers.<SplitReceiver>lambdaQuery()
                .eq(SplitReceiver::getRuleNo, ruleNo)
                .orderByAsc(SplitReceiver::getSortNo)
                .orderByAsc(SplitReceiver::getId));
    }

    /** 删掉规则下的接收方，重建时用。 */
    default int deleteByRule(String ruleNo) {
        return delete(Wrappers.<SplitReceiver>lambdaQuery().eq(SplitReceiver::getRuleNo, ruleNo));
    }
}