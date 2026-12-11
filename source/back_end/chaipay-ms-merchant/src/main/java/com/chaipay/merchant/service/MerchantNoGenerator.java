package com.chaipay.merchant.service;

import com.chaipay.merchant.repository.MerchantRepository;
import org.springframework.stereotype.Component;

/**
 * 商户号发号器。
 *
 * <p>规则：{@code MER + 两位 ISO-3166 注册国 + 国家内顺序号}，顺序号至少 4 位（MERUS0001），
 * 超过 9999 后自然进位为 5 位（MERUS10000）。号段按国家独立递增，因此从号码就能看出注册地，
 * 对账、路由和客服排查时不必再回表查国家。
 *
 * <p>取号方式是该国当前最大号 +1，唯一索引 {@code uk_merchant_no} 兜底；
 * 并发进件撞号时重试三次。单机演示够用，多实例部署时把这里换成号段表或 Redis 自增即可。
 */
@Component
public class MerchantNoGenerator {

    private static final String PREFIX = "MER";
    private static final int MIN_SEQ_WIDTH = 4;

    private final MerchantRepository repository;

    public MerchantNoGenerator(MerchantRepository repository) {
        this.repository = repository;
    }

    /**
     * 按注册国取下一个商户号。同一个 JVM 内串行取号，避免同一毫秒并发进件拿到同一个号。
     *
     * @param country ISO-3166 alpha-2 注册国
     * @return 商户号，形如 MERUS0001
     */
    public synchronized String next(String country) {
        String cc = country == null ? "" : country.trim().toUpperCase();
        if (cc.length() != 2) {
            throw new IllegalArgumentException("注册国必须是两位 ISO-3166 代码：" + country);
        }
        String prefix = PREFIX + cc;
        int max = repository.maxSeqByPrefix(prefix, prefix.length() + 1);
        return prefix + String.format("%0" + MIN_SEQ_WIDTH + "d", max + 1);
    }
}