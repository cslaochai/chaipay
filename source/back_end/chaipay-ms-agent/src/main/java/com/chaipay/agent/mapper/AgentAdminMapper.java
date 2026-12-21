package com.chaipay.agent.mapper;

import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

/**
 * 代理服务的运营侧联表查询。
 *
 * <p>代理自助控制台只按自己的代理号查，用仓储就够；运营台要跨代理看，
 * 还要带商户名与代理名，联表一页查完比「先查关系再逐条补名字」省得多。
 */
public interface AgentAdminMapper {

    /** 代理列表：带名下商户数、累计分佣、待结分佣与钱包余额。 */
    @Select("""
            SELECT a.agent_no AS agentNo, a.agent_name AS agentName, a.agent_type AS agentType,
                   a.parent_no AS parentNo, a.level_no AS levelNo, a.status AS status, a.created_at AS createdAt,
                   (SELECT COUNT(*) FROM agent_merchant_rel r
                     WHERE r.agent_no = a.agent_no AND r.status = 'ACTIVE') AS merchantCount,
                   (SELECT COALESCE(SUM(c.commission_minor), 0) FROM agent_commission c
                     WHERE c.agent_no = a.agent_no) AS commissionMinor,
                   (SELECT COALESCE(SUM(c.commission_minor), 0) FROM agent_commission c
                     WHERE c.agent_no = a.agent_no AND c.status = 'PENDING') AS pendingMinor,
                   (SELECT COALESCE(w.balance_minor, 0) FROM agent_wallet w
                     WHERE w.agent_no = a.agent_no) AS balanceMinor
            FROM agent a ORDER BY a.level_no, a.agent_no
            """)
    List<Map<String, Object>> listAgents();

    /** 名下商户：按绑定关系分页，带商户名/地区/状态与代理名。 */
    @Select("""
            <script>
            SELECT r.agent_no AS agentNo, a.agent_name AS agentName, r.merchant_no AS merchantNo,
                   m.name AS merchantName, m.country AS country, m.status AS merchantStatus,
                   r.bind_at AS bindAt
            FROM agent_merchant_rel r
            LEFT JOIN merchant m ON m.merchant_no = r.merchant_no
            LEFT JOIN agent a ON a.agent_no = r.agent_no
            WHERE r.status = 'ACTIVE'
            <if test="agentNo != null and agentNo != ''">AND r.agent_no = #{agentNo}</if>
            <if test="keyword != null and keyword != ''">
              AND (m.merchant_no LIKE #{keyword} OR m.name LIKE #{keyword})
            </if>
            ORDER BY r.bind_at DESC, r.id DESC
            LIMIT #{offset}, #{size}
            </script>
            """)
    List<Map<String, Object>> pageMerchants(@Param("agentNo") String agentNo,
                                            @Param("keyword") String keyword,
                                            @Param("offset") int offset,
                                            @Param("size") int size);

    /** 名下商户总数。 */
    @Select("""
            <script>
            SELECT COUNT(*) FROM agent_merchant_rel r
            LEFT JOIN merchant m ON m.merchant_no = r.merchant_no
            WHERE r.status = 'ACTIVE'
            <if test="agentNo != null and agentNo != ''">AND r.agent_no = #{agentNo}</if>
            <if test="keyword != null and keyword != ''">
              AND (m.merchant_no LIKE #{keyword} OR m.name LIKE #{keyword})
            </if>
            </script>
            """)
    long countMerchants(@Param("agentNo") String agentNo, @Param("keyword") String keyword);

    /** 分佣明细：按业务日期倒序，带商户名与代理名。 */
    @Select("""
            <script>
            SELECT c.agent_no AS agentNo, a.agent_name AS agentName, c.commission_no AS commissionNo,
                   c.merchant_no AS merchantNo, m.name AS merchantName, c.biz_date AS bizDate,
                   c.base_minor AS baseMinor, c.commission_minor AS commissionMinor,
                   c.currency AS currency, c.status AS status, c.created_at AS createdAt
            FROM agent_commission c
            LEFT JOIN merchant m ON m.merchant_no = c.merchant_no
            LEFT JOIN agent a ON a.agent_no = c.agent_no
            WHERE 1 = 1
            <if test="agentNo != null and agentNo != ''">AND c.agent_no = #{agentNo}</if>
            <if test="status != null and status != ''">AND c.status = #{status}</if>
            <if test="merchantNo != null and merchantNo != ''">AND c.merchant_no = #{merchantNo}</if>
            ORDER BY c.biz_date DESC, c.id DESC
            LIMIT #{offset}, #{size}
            </script>
            """)
    List<Map<String, Object>> pageCommissions(@Param("agentNo") String agentNo,
                                              @Param("status") String status,
                                              @Param("merchantNo") String merchantNo,
                                              @Param("offset") int offset,
                                              @Param("size") int size);

    /** 分佣明细总数。 */
    @Select("""
            <script>
            SELECT COUNT(*) FROM agent_commission c WHERE 1 = 1
            <if test="agentNo != null and agentNo != ''">AND c.agent_no = #{agentNo}</if>
            <if test="status != null and status != ''">AND c.status = #{status}</if>
            <if test="merchantNo != null and merchantNo != ''">AND c.merchant_no = #{merchantNo}</if>
            </script>
            """)
    long countCommissions(@Param("agentNo") String agentNo,
                          @Param("status") String status,
                          @Param("merchantNo") String merchantNo);

    /** 代理结算单：按周期倒序。 */
    @Select("""
            <script>
            SELECT s.agent_no AS agentNo, a.agent_name AS agentName, s.settle_no AS settleNo,
                   s.period_start AS periodStart, s.period_end AS periodEnd,
                   s.amount_minor AS amountMinor, s.status AS status, s.paid_at AS paidAt, s.created_at AS createdAt
            FROM agent_settle s
            LEFT JOIN agent a ON a.agent_no = s.agent_no
            WHERE 1 = 1
            <if test="agentNo != null and agentNo != ''">AND s.agent_no = #{agentNo}</if>
            <if test="status != null and status != ''">AND s.status = #{status}</if>
            ORDER BY s.period_end DESC, s.id DESC
            LIMIT #{offset}, #{size}
            </script>
            """)
    List<Map<String, Object>> pageSettles(@Param("agentNo") String agentNo,
                                          @Param("status") String status,
                                          @Param("offset") int offset,
                                          @Param("size") int size);

    /** 代理结算单总数。 */
    @Select("""
            <script>
            SELECT COUNT(*) FROM agent_settle s WHERE 1 = 1
            <if test="agentNo != null and agentNo != ''">AND s.agent_no = #{agentNo}</if>
            <if test="status != null and status != ''">AND s.status = #{status}</if>
            </script>
            """)
    long countSettles(@Param("agentNo") String agentNo, @Param("status") String status);
}
