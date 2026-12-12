package com.chaipay.settlement.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.common.mybatis.BaseRepository;
import com.chaipay.settlement.entity.SettlementPayout;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * 打款单仓储：按打款单号查单，分页列出并统计在途金额。
 */
public interface SettlementPayoutRepository extends BaseRepository<SettlementPayout> {

    /** 按打款单号查询。 */
    default Optional<SettlementPayout> findByPayoutNo(String payoutNo) {
        return Optional.ofNullable(selectOne(Wrappers.<SettlementPayout>lambdaQuery()
                .eq(SettlementPayout::getPayoutNo, payoutNo)));
    }

    /** 后台列表：新打款单在前。 */
    default List<SettlementPayout> findAllByOrderByIdDesc() {
        return selectList(Wrappers.<SettlementPayout>lambdaQuery()
                .orderByDesc(SettlementPayout::getId));
    }

    /** 按状态筛选，主键升序。 */
    default List<SettlementPayout> findByStatusOrderByIdAsc(String status) {
        return selectList(Wrappers.<SettlementPayout>lambdaQuery()
                .eq(SettlementPayout::getStatus, status)
                .orderByAsc(SettlementPayout::getId));
    }

    /**
     * 该商户该币种是否还有未完成的出款单。
     *
     * @param merchantNo 商户号
     * @param currency   币种
     * @return 是否存在
     */
    @Select("SELECT EXISTS(SELECT 1 FROM settlement_payout WHERE merchant_no = #{merchantNo} "
            + "AND currency = #{currency} AND status IN ('CALCULATED','PENDING_APPROVAL','REJECTED','SUBMITTED'"
            + "))")
    boolean existsPending(@Param("merchantNo") String merchantNo, @Param("currency") String currency);

    /**
     * 该商户该币种上一张出款单的期末日，用于确定本期起始。
     *
     * @param merchantNo 商户号
     * @param currency   币种
     * @return 期末日，没有则 null
     */
    @Select("SELECT MAX(period_end) FROM settlement_payout WHERE merchant_no = #{merchantNo} "
            + "AND currency = #{currency}")
    LocalDate maxPeriodEnd(@Param("merchantNo") String merchantNo, @Param("currency") String currency);
}
