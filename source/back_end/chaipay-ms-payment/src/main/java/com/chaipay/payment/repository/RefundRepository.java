package com.chaipay.payment.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.common.mybatis.BaseRepository;
import com.chaipay.payment.entity.Refund;

import java.util.List;

/**
 * 退款单仓储。
 */
public interface RefundRepository extends BaseRepository<Refund> {

    /** 某笔支付意图下的全部退款，按主键升序。 */
    default List<Refund> findByIntentNoOrderByIdAsc(String intentNo) {
        return selectList(Wrappers.<Refund>lambdaQuery()
                .eq(Refund::getIntentNo, intentNo)
                .orderByAsc(Refund::getId));
    }

    /** 后台列表：新退款在前。 */
    default List<Refund> findAllByOrderByIdDesc() {
        return selectList(Wrappers.<Refund>lambdaQuery().orderByDesc(Refund::getId));
    }

    /** 商户端列表：只看自己的退款。 */
    default List<Refund> findByMerchantNoOrderByIdDesc(String merchantNo) {
        return selectList(Wrappers.<Refund>lambdaQuery()
                .eq(Refund::getMerchantNo, merchantNo)
                .orderByDesc(Refund::getId));
    }
}
