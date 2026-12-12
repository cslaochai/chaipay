package com.chaipay.agent.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.agent.entity.Agent;
import com.chaipay.common.mybatis.BaseRepository;

import java.util.Optional;

/**
 * 代理商仓储。
 */
public interface AgentRepository extends BaseRepository<Agent> {

    /**
     * 按代理号查询。
     *
     * @param agentNo 代理号
     * @return 代理主体；不存在返回空
     */
    default Optional<Agent> findByAgentNo(String agentNo) {
        return Optional.ofNullable(selectOne(Wrappers.<Agent>lambdaQuery()
                .eq(Agent::getAgentNo, agentNo)));
    }
}
