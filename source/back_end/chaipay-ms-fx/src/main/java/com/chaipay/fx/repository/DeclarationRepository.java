package com.chaipay.fx.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.common.mybatis.BaseRepository;
import com.chaipay.fx.entity.Declaration;

import java.util.List;
import java.util.Optional;

/**
 * 涉外收付申报仓储：按申报号、关联单号反查，按时间倒序列表。
 */
public interface DeclarationRepository extends BaseRepository<Declaration> {

    /** 按申报号查询。 */
    default Optional<Declaration> findByDeclarationNo(String declarationNo) {
        return Optional.ofNullable(selectOne(Wrappers.<Declaration>lambdaQuery()
                .eq(Declaration::getDeclarationNo, declarationNo)));
    }

    /**
     * 按收付类型与关联单号查申报单。
     */
    default Optional<Declaration> findByBizTypeAndRefNo(com.chaipay.common.enums.Enums.DeclarationBizType bizType,
                                                        String refNo) {
        return Optional.ofNullable(selectOne(Wrappers.<Declaration>lambdaQuery()
                .eq(Declaration::getBizType, bizType)
                .eq(Declaration::getRefNo, refNo)
                .last("LIMIT 1")));
    }

    /**
     * 同一笔单是否已经申报过。请款可能因为重试被多次触发，
     * 申报必须逐笔唯一，否则监管口径会对不上。
     */
    default Optional<Declaration> findByRef(Declaration ref) {
        return findByBizTypeAndRefNo(ref.getBizType(), ref.getRefNo());
    }

    /** 最近申报，页面列表用。 */
    default List<Declaration> findRecent(int limit) {
        int size = Math.min(Math.max(limit, 1), 200);
        return selectList(Wrappers.<Declaration>lambdaQuery()
                .orderByDesc(Declaration::getId)
                .last("LIMIT " + size));
    }

    /**
     * 申报列表分页：两万多条申报，不能只取前 100。
     *
     * @param status 状态，null 则全部
     * @param page   分页对象
     * @return 分页结果
     */
    default com.baomidou.mybatisplus.core.metadata.IPage<Declaration> page(
            com.chaipay.common.enums.Enums.DeclarationStatus status,
            com.baomidou.mybatisplus.extension.plugins.pagination.Page<Declaration> page) {
        return selectPage(page, Wrappers.<Declaration>lambdaQuery()
                .eq(status != null, Declaration::getStatus, status)
                .orderByDesc(Declaration::getId));
    }

    /** 按状态取，等待报送的批次用。 */
    default List<Declaration> findByStatus(com.chaipay.common.enums.Enums.DeclarationStatus status, int limit) {
        int size = Math.min(Math.max(limit, 1), 500);
        return selectList(Wrappers.<Declaration>lambdaQuery()
                .eq(Declaration::getStatus, status)
                .orderByAsc(Declaration::getId)
                .last("LIMIT " + size));
    }

    /**
     * 按状态计数：头部指标必须来自全表，不能拿当前页的 10 条去凑。
     *
     * @param status 状态，null 则全量
     * @return 条数
     */
    default long countByStatus(com.chaipay.common.enums.Enums.DeclarationStatus status) {
        return selectCount(Wrappers.<Declaration>lambdaQuery()
                .eq(status != null, Declaration::getStatus, status));
    }
}