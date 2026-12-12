package com.chaipay.agent.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.chaipay.agent.entity.AgentSettle;
import com.chaipay.common.mybatis.BaseRepository;

import java.util.List;

/**
 * 代理结算单仓储。
 */
public interface AgentSettleRepository extends BaseRepository<AgentSettle> {

    /**
     * 取代理最近的结算单。
     *
     * @param agentNo 代理号
     * @param limit   返回条数
     * @return 结算单，按周期倒序
     */
    default List<AgentSettle> findRecent(String agentNo, int limit) {
        return selectPage(new Page<>(1, limit), Wrappers.<AgentSettle>lambdaQuery()
                .eq(AgentSettle::getAgentNo, agentNo)
                .orderByDesc(AgentSettle::getPeriodEnd)
                .orderByDesc(AgentSettle::getId)).getRecords();
    }
}
