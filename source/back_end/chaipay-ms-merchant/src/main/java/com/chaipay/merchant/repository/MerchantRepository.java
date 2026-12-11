package com.chaipay.merchant.repository;

import com.chaipay.merchant.entity.Merchant;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * 商户仓储。
 */
public interface MerchantRepository extends JpaRepository<Merchant, Long> {

    /** 按商户号查询。 */
    Optional<Merchant> findByMerchantNo(String merchantNo);

    /** 批量按商户号取，用于列表补商户名称。 */
    List<Merchant> findAllByMerchantNoIn(Collection<String> merchantNos);

    /** 后台列表：按进件时间倒序，同一时刻的再按主键倒序。 */
    List<Merchant> findAllByOrderByCreatedAtDescIdDesc();

    /**
     * 后台分页检索：关键字同时匹配商户号、名称、MCC。
     * 关键字为空时不参与过滤，三个条件都可以单独使用。
     */
    @Query("""
            SELECT m FROM Merchant m
            WHERE (:keyword IS NULL
                   OR LOWER(m.merchantNo) LIKE :keyword
                   OR LOWER(m.name) LIKE :keyword
                   OR m.mcc LIKE :keyword)
              AND (:country IS NULL OR m.country = :country)
              AND (:status IS NULL OR m.status = :status)
            ORDER BY m.created_at DESC, m.id DESC
            """)
    Page<Merchant> search(@Param("keyword") String keyword,
                          @Param("country") String country,
                          @Param("status") com.chaipay.common.enums.Enums.MerchantStatus status,
                          Pageable pageable);

    /** 下拉选项：按关键字模糊匹配，只取前 N 条，避免把万级商户全量推给前端。 */
    @Query("""
            SELECT m FROM Merchant m
            WHERE (:keyword IS NULL
                   OR LOWER(m.merchantNo) LIKE :keyword
                   OR LOWER(m.name) LIKE :keyword)
            ORDER BY m.merchant_no ASC
            """)
    List<Merchant> searchOptions(@Param("keyword") String keyword, Pageable pageable);

    /**
     * 某国商户号的最大顺序号。商户号规则：MER + ISO 国家码 + 国家内顺序号。
     * 用 CAST 取数值而不是字符串比较，号码进位到 5 位后仍然取得到真正的最大值。
     *
     * @param prefix 前缀，如 MERUS
     * @param offset 顺序号的起始位置（MySQL SUBSTRING 从 1 开始）
     */
    @Query(value = """
            SELECT COALESCE(MAX(CAST(SUBSTRING(merchant_no, :offset) AS UNSIGNED)), 0)
            FROM merchant
            WHERE merchant_no LIKE CONCAT(:prefix, '%')
            """, nativeQuery = true)
    int maxSeqByPrefix(@Param("prefix") String prefix, @Param("offset") int offset);
}