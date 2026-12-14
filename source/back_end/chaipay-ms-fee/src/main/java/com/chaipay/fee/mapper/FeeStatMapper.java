package com.chaipay.fee.mapper;

import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;

/**
 * 账单口径统计 Mapper：只读 payment_intent，不跨模块改表，避免计费域反向依赖支付域的写路径。
 */
public interface FeeStatMapper {

    /**
     * 周期内请款成功笔数。
     *
     * @param merchantNo 商户号
     * @param from       起点（含）
     * @param to         终点（不含）
     * @return 笔数
     */
    @Select("select count(*) from payment_intent where merchant_no = #{merchantNo} "
            + "and captured_at >= #{from} and captured_at < #{to}")
    int countCaptured(@Param("merchantNo") String merchantNo,
                      @Param("from") LocalDateTime from,
                      @Param("to") LocalDateTime to);

    /**
     * 周期内交易总额。
     *
     * @param merchantNo 商户号
     * @param from       起点（含）
     * @param to         终点（不含）
     * @return 金额（分）
     */
    @Select("select coalesce(sum(amount_minor), 0) from payment_intent where merchant_no = #{merchantNo} "
            + "and captured_at >= #{from} and captured_at < #{to}")
    long sumGross(@Param("merchantNo") String merchantNo,
                  @Param("from") LocalDateTime from,
                  @Param("to") LocalDateTime to);

    /**
     * 周期内已退款额。
     *
     * @param merchantNo 商户号
     * @param from       起点（含）
     * @param to         终点（不含）
     * @return 金额（分）
     */
    @Select("select coalesce(sum(refunded_amount_minor), 0) from payment_intent where merchant_no = #{merchantNo} "
            + "and captured_at >= #{from} and captured_at < #{to}")
    long sumRefunded(@Param("merchantNo") String merchantNo,
                     @Param("from") LocalDateTime from,
                     @Param("to") LocalDateTime to);

    /**
     * 周期内账单币种：取该商户最近一笔成功交易的币种，没有则回落到 USD。
     *
     * @param merchantNo 商户号
     * @return 币种
     */
    @Select("select currency from payment_intent where merchant_no = #{merchantNo} "
            + "and captured_at is not null order by captured_at desc limit 1")
    String latestCurrency(@Param("merchantNo") String merchantNo);
}