package com.chaipay.dispute.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.common.mybatis.BaseRepository;
import com.chaipay.dispute.entity.Dispute;

import java.util.List;
import java.util.Optional;

/**
 * 拒付案件仓储。
 */
public interface DisputeRepository extends BaseRepository<Dispute> {

    /** 按案件号查询。 */
    default Optional<Dispute> findByDisputeNo(String disputeNo) {
        return Optional.ofNullable(selectOne(Wrappers.<Dispute>lambdaQuery()
                .eq(Dispute::getDisputeNo, disputeNo)));
    }

    /** 查某笔支付下的全部拒付记录，用于「一笔交易只能开一个案件」的校验。 */
    default List<Dispute> findByIntentNoOrderByIdAsc(String intentNo) {
        return selectList(Wrappers.<Dispute>lambdaQuery()
                .eq(Dispute::getIntentNo, intentNo)
                .orderByAsc(Dispute::getId));
    }

    /** 后台列表：新案件排前面。 */
    default List<Dispute> findAllByOrderByIdDesc() {
        return selectList(Wrappers.<Dispute>lambdaQuery().orderByDesc(Dispute::getId));
    }

    /**
     * 按银行拒付单号查平台案件：银行单号以结构化前缀存于 note，这里用 like 精确匹配前缀段。
     *
     * @param likePattern 由 {@code DisputeBankRef.likePattern} 生成
     * @return 匹配的案件
     */
    default List<Dispute> findByBankRef(String likePattern) {
        return selectList(Wrappers.<Dispute>lambdaQuery()
                .likeRight(Dispute::getNote, likePattern.replace("%", ""))
                .orderByAsc(Dispute::getId));
    }

    /**
     * 后台列表分页：按状态与关键字过滤，总数由库统计。
     *
     * @param status  状态，null 则全部
     * @param keyword 案件号/支付单号/商户号，可空
     * @param page    分页对象
     * @return 分页结果
     */
    default com.baomidou.mybatisplus.core.metadata.IPage<Dispute> page(
            com.chaipay.common.enums.Enums.DisputeStatus status, String keyword,
            com.baomidou.mybatisplus.extension.plugins.pagination.Page<Dispute> page) {
        boolean hasKeyword = keyword != null && !keyword.isBlank();
        String kw = hasKeyword ? keyword.trim() : null;
        return selectPage(page, Wrappers.<Dispute>lambdaQuery()
                .eq(status != null, Dispute::getStatus, status)
                .and(hasKeyword, w -> w.like(Dispute::getDisputeNo, kw)
                        .or().like(Dispute::getIntentNo, kw)
                        .or().like(Dispute::getMerchantNo, kw))
                .orderByDesc(Dispute::getId));
    }

    /** 商户端列表：只看自己的案件。 */
    default List<Dispute> findByMerchantNoOrderByIdDesc(String merchantNo) {
        return selectList(Wrappers.<Dispute>lambdaQuery()
                .eq(Dispute::getMerchantNo, merchantNo)
                .orderByDesc(Dispute::getId));
    }
}
