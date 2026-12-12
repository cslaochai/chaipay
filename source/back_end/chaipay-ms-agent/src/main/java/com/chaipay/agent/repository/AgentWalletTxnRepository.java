package com.chaipay.agent.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.chaipay.agent.entity.AgentWalletTxn;
import com.chaipay.common.mybatis.BaseRepository;

import java.util.List;

/**
 * 代理钱包流水仓储。
 */
public interface AgentWalletTxnRepository extends BaseRepository<AgentWalletTxn> {

    /**
     * 取代理最近的动账流水。
     *
     * @param agentNo 代理号
     * @param limit   返回条数
     * @return 流水，按时间倒序
     */
    default List<AgentWalletTxn> findRecent(String agentNo, int limit) {
        return selectPage(new Page<>(1, limit), Wrappers.<AgentWalletTxn>lambdaQuery()
                .eq(AgentWalletTxn::getAgentNo, agentNo)
                .orderByDesc(AgentWalletTxn::getCreatedAt)
                .orderByDesc(AgentWalletTxn::getId)).getRecords();
    }
}
