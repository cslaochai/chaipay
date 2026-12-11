package com.chaipay.platform.seed;

import com.chaipay.channel.entity.Channel;
import com.chaipay.channel.repository.ChannelRepository;
import com.chaipay.common.enums.Enums;
import com.chaipay.common.util.id.Snowflake;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 铺底数据：商户与通道。
 * 商户清单在 resources/seed/merchants.csv（20000 家，覆盖 38 个国家/地区），
 * CSV 与 docs/02-铺底基础数据/02-商户铺底.sql 同源，改数据只改 CSV 一处。
 */
@Component
public class SeedData implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(SeedData.class);
    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final String MERCHANT_CSV = "seed/merchants.csv";

    /** 单批插入条数：1.2 万行分 24 批，启动铺底控制在秒级 */
    private static final int BATCH_SIZE = 500;

    private static final String INSERT_MERCHANT = """
            INSERT IGNORE INTO merchant
                (id, merchant_no, name, country, settlement_currency, mcc,
                 fee_rate_bps, fixed_fee_minor, risk_level, status, created_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """;

    /** 通道清单与 docs/02-铺底基础数据/01-商户与通道.sql 同源：38 个走廊全覆盖，EUR/GBP 另有本地清算轨道 */
    private static final List<ChannelSeed> CHANNELS = List.of(
            new ChannelSeed("CH_US_CARD", "US Card Acquiring", Enums.ChannelType.CARD_ACQUIRER,
                            "US,GB,DE,FR,HK", "USD,EUR,GBP,HKD", 180, 0.94, 9, Enums.ChannelStatus.ACTIVE, true),
            new ChannelSeed("CH_EU_CARD", "EU Card Acquiring", Enums.ChannelType.CARD_ACQUIRER,
                            "DE,FR,ES,IT,NL", "EUR,USD,GBP", 150, 0.91, 8, Enums.ChannelStatus.ACTIVE, true),
            new ChannelSeed("CH_SEA_WALLET", "SEA Local Wallet", Enums.ChannelType.LOCAL_WALLET,
                            "TH,ID,MY,SG,PH", "THB,IDR,MYR,SGD,PHP", 90, 0.96, 7, Enums.ChannelStatus.ACTIVE, true),
            new ChannelSeed("CH_SEPA_RAIL", "SEPA Bank Rail", Enums.ChannelType.BANK_RAIL,
                            "DE,FR,NL,ES", "EUR,GBP", 60, 0.98, 6, Enums.ChannelStatus.ACTIVE, true),
            new ChannelSeed("CH_STRIPE", "Stripe (adapter reserved)", Enums.ChannelType.CARD_ACQUIRER,
                    "*", "USD,EUR,GBP", 200, 0.93, 5, Enums.ChannelStatus.DOWN, true),
            new ChannelSeed("CH_CHAIPAY", "chaipay Wallet", Enums.ChannelType.LOCAL_WALLET,
                            "*", "USD,CNY,EUR,GBP,HKD,SGD,JPY", 100, 0.99, 20, Enums.ChannelStatus.ACTIVE, false),
            new ChannelSeed("CH_JP_CARD", "JP Card Acquiring", Enums.ChannelType.CARD_ACQUIRER,
                            "JP,TW", "JPY,TWD,USD", 170, 0.95, 7, Enums.ChannelStatus.ACTIVE, true),
            new ChannelSeed("CH_KR_CARD", "KR Card Acquiring", Enums.ChannelType.CARD_ACQUIRER,
                            "KR", "KRW,USD", 175, 0.94, 6, Enums.ChannelStatus.ACTIVE, true),
            new ChannelSeed("CH_APAC_CARD", "APAC Card Acquiring", Enums.ChannelType.CARD_ACQUIRER,
                            "AU,NZ,IN,VN", "AUD,INR,VND,USD", 165, 0.93, 6, Enums.ChannelStatus.ACTIVE, true),
            new ChannelSeed("CH_CN_UNIONPAY", "UnionPay Domestic Acquiring", Enums.ChannelType.BANK_RAIL,
                            "CN", "CNY,USD", 70, 0.97, 8, Enums.ChannelStatus.ACTIVE, true),
            new ChannelSeed("CH_LATAM_CARD", "LATAM Card Acquiring", Enums.ChannelType.CARD_ACQUIRER,
                            "BR,MX", "BRL,MXN,USD", 210, 0.89, 5, Enums.ChannelStatus.ACTIVE, true),
            new ChannelSeed("CH_AMER_CARD", "CA Card Acquiring", Enums.ChannelType.CARD_ACQUIRER,
                            "CA", "CAD,USD", 185, 0.93, 6, Enums.ChannelStatus.ACTIVE, true),
            new ChannelSeed("CH_UK_FASTER", "UK Faster Payments Rail", Enums.ChannelType.BANK_RAIL,
                            "GB", "GBP", 55, 0.98, 9, Enums.ChannelStatus.ACTIVE, true),
            new ChannelSeed("CH_EU_LOCAL", "EU Local Bank Rail", Enums.ChannelType.BANK_RAIL,
                            "BE,PT,IE,AT,FI,GR,PL,SE,NO,DK,CH", "EUR,SEK,NOK,DKK,PLN,CHF", 65, 0.97, 7, Enums.ChannelStatus.ACTIVE, true),
            new ChannelSeed("CH_MEA_CARD", "MEA Card Acquiring", Enums.ChannelType.CARD_ACQUIRER,
                            "AE,SA,ZA,TR", "AED,SAR,ZAR,TRY,USD", 195, 0.90, 5, Enums.ChannelStatus.ACTIVE, true)
    );

    private final ChannelRepository channels;
    private final JdbcTemplate jdbc;

    public SeedData(ChannelRepository channels, JdbcTemplate jdbc) {
        this.channels = channels;
        this.jdbc = jdbc;
    }

    /**
     * 初始化演示用的商户与通道数据。
     */
    @Override
    public void run(String... args) {
        seedMerchants();
        seedChannels();
    }

    /**
     * 按商户号补齐：空库铺满，老库只补缺的，已在库里的不动（改过的名称、费率不会被覆盖）。
     * 用 INSERT IGNORE 批量写，2000 家扩到 1.2 万家时不必逐条查重。
     */
    private void seedMerchants() {
        long existing = jdbc.queryForObject("SELECT COUNT(*) FROM merchant", Long.class);
        List<SeedMerchant> seeds = loadMerchants();
        if (existing >= seeds.size()) {
            return;
        }
        List<Object[]> batch = new ArrayList<>(BATCH_SIZE);
        int added = 0;
        for (SeedMerchant s : seeds) {
            batch.add(new Object[]{
                    Snowflake.next(), s.merchantNo(), s.name(), s.country(), s.currency(), s.mcc(),
                    s.feeRateBps(), s.fixedFeeMinor(), s.riskLevel(), s.status(),
                    LocalDateTime.parse(s.createdAt(), TS)
            });
            if (batch.size() == BATCH_SIZE) {
                jdbc.batchUpdate(INSERT_MERCHANT, batch);
                added += batch.size();
                batch.clear();
            }
        }
        if (!batch.isEmpty()) {
            jdbc.batchUpdate(INSERT_MERCHANT, batch);
            added += batch.size();
        }
        log.info("seeded merchants up to {} 家（本次写入 {} 行，含已存在被忽略的）", seeds.size(), added);
    }

    private List<SeedMerchant> loadMerchants() {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                new ClassPathResource(MERCHANT_CSV).getInputStream(), StandardCharsets.UTF_8))) {
            return reader.lines()
                    .filter(line -> !line.isBlank() && !line.startsWith("#"))
                    .skip(1L) // 表头
                    .map(line -> line.split(",", -1))
                    .map(c -> new SeedMerchant(c[0], c[1], c[2], c[3], c[4],
                            Integer.parseInt(c[5]), Long.parseLong(c[6]), c[7], c[8], c[9]))
                    .toList();
        } catch (IOException e) {
            throw new IllegalStateException("读取商户铺底数据失败：" + MERCHANT_CSV, e);
        }
    }

    private void seedChannels() {
        Set<String> existing = new HashSet<>();
        channels.findAll().forEach(c -> existing.add(c.getCode()));
        int added = 0;
        for (ChannelSeed s : CHANNELS) {
            if (existing.contains(s.code())) {
                continue;
        }
            Channel c = channel(s.code(), s.name(), s.type(), s.currencies(), s.countries(), s.costBps(),
                    s.authRate(), s.priority(), s.status());
            // chaipay 是专属支付产品通道：不参与通用路由，只能由 chaipay 产品模块指定
            c.setRoutable(s.routable());
            channels.save(c);
            added++;
        }
        if (added > 0) {
            log.info("seeded {} channels (库内共 {} 条)", added, existing.size() + added);
        }
    }

    private Channel channel(String code, String name, Enums.ChannelType type, String currencies,
                            String countries, int costBps, double authRate, int priority, Enums.ChannelStatus status) {
        Channel c = new Channel();
        c.setCode(code);
        c.setName(name);
        c.setType(type);
        c.setSupportedCurrencies(currencies);
        c.setSupportedCountries(countries);
        c.setCostBps(costBps);
        c.setAuthRate(authRate);
        c.setPriority(priority);
        c.setStatus(status);
        c.setCircuitOpen(false);
        c.setCreatedAt(LocalDateTime.now());
        return c;
    }

    private record ChannelSeed(String code, String name, Enums.ChannelType type, String countries,
                               String currencies, int costBps, double authRate, int priority,
                               Enums.ChannelStatus status, boolean routable) {
    }

    private record SeedMerchant(String merchantNo, String name, String country, String currency, String mcc,
                                int feeRateBps, long fixedFeeMinor, String riskLevel, String status,
                                String createdAt) {
    }
}