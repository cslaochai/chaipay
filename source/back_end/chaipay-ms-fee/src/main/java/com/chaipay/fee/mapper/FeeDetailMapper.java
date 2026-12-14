package com.chaipay.fee.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.chaipay.fee.entity.FeeDetail;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDate;

/**
 * 费用明细 Mapper：单表增查走 BaseMapper，账单聚合用 @Select。
 */
public interface FeeDetailMapper extends BaseMapper<FeeDetail> {

    /**
     * 商户某周期内、指定承担方的费用合计。
     *
     * @param merchantNo 商户号
     * @param from       起始日（含）
     * @param to         截止日（含）
     * @param payer      承担方，空表示不限
     * @return 费用合计（分）
     */
    @Select("<script>select coalesce(sum(fee_minor), 0) from fee_detail "
            + "where merchant_no = #{merchantNo} and status &lt;&gt; 'REVERSED' "
            + "and charge_date between #{from} and #{to} "
            + "<if test='payer != null'>and payer = #{payer}</if></script>")
    long sumFee(@Param("merchantNo") String merchantNo,
                @Param("from") LocalDate from,
                @Param("to") LocalDate to,
                @Param("payer") String payer);
}