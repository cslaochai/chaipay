package com.chaipay.agent.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.agent.entity.AgentMerchantRel;
import com.chaipay.common.enums.Enums;
import com.chaipay.common.mybatis.BaseRepository;

import java.util.List;

/**
 * 代理商户绑定关系仓储。
 */
public interface AgentMerchantRelRepository extends BaseRepository<AgentMerchantRel> {

    /**
     * 取代理名下仍在合作的商户绑定。
     *
     * @param agentNo 代理号
     * @return 绑定记录，按绑定时间倒序
     */
    default List<AgentMerchantRel> findActiveByAgentNo(String agentNo) {
        return selectList(Wrappers.<AgentMerchantRel>lambdaQuery()
                .eq(AgentMerchantRel::getAgentNo, agentNo)
                .eq(AgentMerchantRel::getStatus, Enums.AgentMerchantRelStatus.ACTIVE)
                .orderByDesc(AgentMerchantRel::getBindAt));
    }
}
