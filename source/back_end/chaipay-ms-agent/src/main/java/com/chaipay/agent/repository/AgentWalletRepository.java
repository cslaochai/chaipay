package com.chaipay.agent.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.agent.entity.AgentWallet;
import com.chaipay.common.mybatis.BaseRepository;

import java.util.Optional;

/**
 * 代理钱包仓储。
 */
public interface AgentWalletRepository extends BaseRepository<AgentWallet> {

    /**
     * 按代理号取钱包。
     *
     * @param agentNo 代理号
     * @return 钱包；未开户返回空
     */
    default Optional<AgentWallet> findByAgentNo(String agentNo) {
        return Optional.ofNullable(selectOne(Wrappers.<AgentWallet>lambdaQuery()
                .eq(AgentWallet::getAgentNo, agentNo)));
    }
}
