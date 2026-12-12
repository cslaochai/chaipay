package com.chaipay.merchant.repository;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.chaipay.common.enums.Enums;
import com.chaipay.common.mybatis.BaseRepository;
import com.chaipay.merchant.entity.Merchant;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * 商户仓储。
 */
public interface MerchantRepository extends BaseRepository<Merchant> {

    /** 按商户号查询。 */
    default Optional<Merchant> findByMerchantNo(String merchantNo) {
        return Optional.ofNullable(selectOne(Wrappers.<Merchant>lambdaQuery()
                .eq(Merchant::getMerchantNo, merchantNo)));
    }

    /** 批量按商户号取，用于列表补商户名称。 */
    default List<Merchant> findAllByMerchantNoIn(Collection<String> merchantNos) {
        if (merchantNos == null || merchantNos.isEmpty()) {
            return List.of();
        }
        return selectList(Wrappers.<Merchant>lambdaQuery().in(Merchant::getMerchantNo, merchantNos));
    }

    /** 后台列表：按进件时间倒序，同一时刻的再按主键倒序。 */
    default List<Merchant> findAllByOrderByCreatedAtDescIdDesc() {
        return selectList(Wrappers.<Merchant>lambdaQuery()
                .orderByDesc(Merchant::getCreatedAt)
                .orderByDesc(Merchant::getId));
    }

    /**
     * 后台分页检索：关键字同时匹配商户号、名称、MCC。
     * 关键字为空时不参与过滤，三个条件都可以单独使用。
     *
     * @param keyword 已拼成 %kw% 的小写关键字，可空
     * @param country 注册地，可空
     * @param status  商户状态，可空
     * @param page    分页参数
     */
    @Select("""
            <script>
            SELECT * FROM merchant
            <where>
              <if test="keyword != null">
                (LOWER(merchant_no) LIKE #{keyword} OR LOWER(name) LIKE #{keyword} OR mcc LIKE #{keyword})
              </if>
              <if test="country != null">AND country = #{country}</if>
              <if test="status != null">AND status = #{status}</if>
            </where>
            ORDER BY created_at DESC, id DESC
            </script>
            """)
    IPage<Merchant> search(@Param("keyword") String keyword,
                           @Param("country") String country,
                           @Param("status") Enums.MerchantStatus status,
                           Page<Merchant> page);

    /**
     * 下拉选项：按关键字模糊匹配，只取前 N 条，避免把万级商户全量推给前端。
     *
     * @param keyword 已拼成 %kw% 的小写关键字，可空
     * @param limit   返回条数
     */
    @Select("""
            <script>
            SELECT * FROM merchant
            <where>
              <if test="keyword != null">
                (LOWER(merchant_no) LIKE #{keyword} OR LOWER(name) LIKE #{keyword})
              </if>
            </where>
            ORDER BY merchant_no ASC
            LIMIT #{limit}
            </script>
            """)
    List<Merchant> searchOptions(@Param("keyword") String keyword, @Param("limit") int limit);

    /**
     * 某国商户号的最大顺序号。商户号规则：MER + ISO 国家码 + 国家内顺序号。
     * 用 CAST 取数值而不是字符串比较，号码进位到 5 位后仍然取得到真正的最大值。
     *
     * @param prefix 前缀，如 MERUS
     * @param offset 顺序号的起始位置（MySQL SUBSTRING 从 1 开始）
     */
    @Select("""
            SELECT COALESCE(MAX(CAST(SUBSTRING(merchant_no, #{offset}) AS UNSIGNED)), 0)
            FROM merchant
            WHERE merchant_no LIKE CONCAT(#{prefix}, '%')
            """)
    int maxSeqByPrefix(@Param("prefix") String prefix, @Param("offset") int offset);
}
