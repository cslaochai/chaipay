package com.chaipay.merchant.repository;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.chaipay.common.enums.Enums;
import com.chaipay.common.mybatis.BaseRepository;
import com.chaipay.merchant.entity.MerchantRateChange;

import java.util.Optional;

/**
 * 费率变更申请仓储。
 */
public interface MerchantRateChangeRepository extends BaseRepository<MerchantRateChange> {

    /** 按变更单号查询。 */
    default Optional<MerchantRateChange> findByChangeNo(String changeNo) {
        return Optional.ofNullable(selectOne(Wrappers.<MerchantRateChange>lambdaQuery()
                .eq(MerchantRateChange::getChangeNo, changeNo)));
    }

    /** 某商户最近一条指定状态的申请，用来阻止重复提交。 */
    default Optional<MerchantRateChange> findFirstByMerchantNoAndStatusOrderByIdDesc(
            String merchantNo, Enums.RateChangeStatus status) {
        return selectList(Wrappers.<MerchantRateChange>lambdaQuery()
                .eq(MerchantRateChange::getMerchantNo, merchantNo)
                .eq(MerchantRateChange::getStatus, status)
                .orderByDesc(MerchantRateChange::getId)
                .last("LIMIT 1")).stream().findFirst();
    }

    /** 待审核列表，新申请排前面。 */
    default IPage<MerchantRateChange> findByStatusOrderByIdDesc(Enums.RateChangeStatus status,
                                                              Page<MerchantRateChange> page) {
        return selectPage(page, Wrappers.<MerchantRateChange>lambdaQuery()
                .eq(MerchantRateChange::getStatus, status)
                .orderByDesc(MerchantRateChange::getId));
    }

    /** 某商户的变更历史。 */
    default IPage<MerchantRateChange> findByMerchantNoOrderByIdDesc(String merchantNo,
                                                                  Page<MerchantRateChange> page) {
        return selectPage(page, Wrappers.<MerchantRateChange>lambdaQuery()
                .eq(MerchantRateChange::getMerchantNo, merchantNo)
                .orderByDesc(MerchantRateChange::getId));
    }

    /** 全量变更历史。 */
    default IPage<MerchantRateChange> findAllByOrderByIdDesc(Page<MerchantRateChange> page) {
        return selectPage(page, Wrappers.<MerchantRateChange>lambdaQuery()
                .orderByDesc(MerchantRateChange::getId));
    }

    /** 待审核数量，用于页面角标。 */
    default long countByStatus(Enums.RateChangeStatus status) {
        Long total = selectCount(Wrappers.<MerchantRateChange>lambdaQuery()
                .eq(MerchantRateChange::getStatus, status));
        return total == null ? 0L : total;
    }
}
