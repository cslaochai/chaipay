package com.chaipay.payment.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.common.enums.Enums;
import com.chaipay.common.mybatis.BaseRepository;
import com.chaipay.payment.entity.RiskEvent;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

/**
 * 风控事件仓储。
 */
public interface RiskEventRepository extends BaseRepository<RiskEvent> {

    /** 最近 50 条风控事件。 */
    default List<RiskEvent> findTop50ByOrderByIdDesc() {
        return selectList(Wrappers.<RiskEvent>lambdaQuery()
                .orderByDesc(RiskEvent::getId)
                .last("LIMIT 50"));
    }

    /** 全量列表：新事件在前。 */
    default List<RiskEvent> findAllByOrderByIdDesc() {
        return selectList(Wrappers.<RiskEvent>lambdaQuery().orderByDesc(RiskEvent::getId));
    }

    /** 某商户的风控事件。 */
    default List<RiskEvent> findByMerchantNoOrderByIdDesc(String merchantNo) {
        return selectList(Wrappers.<RiskEvent>lambdaQuery()
                .eq(RiskEvent::getMerchantNo, merchantNo)
                .orderByDesc(RiskEvent::getId));
    }

    /**
     * 后台列表：商户、决策条件与截断都在库内完成。
     *
     * @param merchantNo 商户号，空则不过滤
     * @param decision   决策，null 则不过滤
     * @param limit      返回条数
     * @return 风控事件
     */
    default List<RiskEvent> findRecent(String merchantNo, Enums.RiskDecision decision, int limit) {
        return selectList(Wrappers.<RiskEvent>lambdaQuery()
                .eq(merchantNo != null && !merchantNo.isBlank(), RiskEvent::getMerchantNo, merchantNo)
                .eq(decision != null, RiskEvent::getDecision, decision)
                .orderByDesc(RiskEvent::getId)
                .last("LIMIT " + limit));
    }

    /** 按决策汇总，一条 SQL 出总数、升验数、拒绝数。 */
    @Select("SELECT decision AS decision, COUNT(*) AS cnt FROM risk_event GROUP BY decision")
    List<Map<String, Object>> countByDecision();

    /**
     * 后台列表分页：条件与总数都交给库，前端只拿一页。
     *
     * @param merchantNo 商户号，空则不过滤
     * @param decision   决策，null 则不过滤
     * @param page       分页对象
     * @return 分页结果
     */
    default com.baomidou.mybatisplus.core.metadata.IPage<RiskEvent> pageRecent(
            String merchantNo, Enums.RiskDecision decision,
            com.baomidou.mybatisplus.extension.plugins.pagination.Page<RiskEvent> page) {
        return selectPage(page, Wrappers.<RiskEvent>lambdaQuery()
                .eq(merchantNo != null && !merchantNo.isBlank(), RiskEvent::getMerchantNo, merchantNo)
                .eq(decision != null, RiskEvent::getDecision, decision)
                .orderByDesc(RiskEvent::getId));
    }
}
