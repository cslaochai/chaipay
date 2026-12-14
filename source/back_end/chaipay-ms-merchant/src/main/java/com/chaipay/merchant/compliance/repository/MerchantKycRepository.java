package com.chaipay.merchant.compliance.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.common.mybatis.BaseRepository;
import com.chaipay.merchant.compliance.entity.MerchantKyc;

import java.util.List;
import java.util.Optional;

/** 商户 KYC 仓储。 */
public interface MerchantKycRepository extends BaseRepository<MerchantKyc> {

    /** 按审核单号查。 */
    default Optional<MerchantKyc> findByKycNo(String kycNo) {
        return Optional.ofNullable(selectOne(Wrappers.<MerchantKyc>lambdaQuery()
                .eq(MerchantKyc::getKycNo, kycNo)));
    }

    /** 列表，可按状态过滤。 */
    default List<MerchantKyc> listRecent(String status, int limit) {
        var q = Wrappers.<MerchantKyc>lambdaQuery();
        if (status != null && !status.isBlank()) {
            q.eq(MerchantKyc::getStatus, status);
        }
        return selectList(q.orderByDesc(MerchantKyc::getId).last("LIMIT " + limit));
    }

    /** 同一商户是否已有未审完的单。 */
    default Optional<MerchantKyc> findPending(String merchantNo) {
        return selectList(Wrappers.<MerchantKyc>lambdaQuery()
                .eq(MerchantKyc::getMerchantNo, merchantNo)
                .eq(MerchantKyc::getStatus, "PENDING")
                .orderByDesc(MerchantKyc::getId))
                .stream().findFirst();
    }
}