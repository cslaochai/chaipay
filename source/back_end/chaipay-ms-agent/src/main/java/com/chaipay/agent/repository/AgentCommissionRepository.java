package com.chaipay.agent.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.chaipay.agent.entity.AgentCommission;
import com.chaipay.common.enums.Enums;
import com.chaipay.common.mybatis.BaseRepository;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 分佣流水仓储。
 */
public interface AgentCommissionRepository extends BaseRepository<AgentCommission> {

    /**
     * 取代理最近的分佣流水。
     *
     * @param agentNo 代理号
     * @param status  状态过滤，空表示全部
     * @param limit   返回条数
     * @return 分佣流水，按业务日期倒序
     */
    default List<AgentCommission> findRecent(String agentNo, Enums.AgentCommissionStatus status, int limit) {
        return selectPage(new Page<>(1, limit), Wrappers.<AgentCommission>lambdaQuery()
                .eq(AgentCommission::getAgentNo, agentNo)
                .eq(status != null, AgentCommission::getStatus, status)
                .orderByDesc(AgentCommission::getBizDate)
                .orderByDesc(AgentCommission::getId)).getRecords();
    }

    /**
     * 按状态汇总分佣金额。
     *
     * <p>用一条聚合 SQL 而不是把流水捞回来在内存加，代理名下商户一多，流水是几十万行起。
     *
     * @param agentNo 代理号
     * @param status  分佣状态
     * @return 金额合计（分），无记录返回 0
     */
    @Select("select coalesce(sum(commission_minor), 0) from agent_commission "
            + "where agent_no = #{agentNo} and status = #{status}")
    long sumByStatus(@Param("agentNo") String agentNo, @Param("status") Enums.AgentCommissionStatus status);
}
