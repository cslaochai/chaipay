package com.chaipay.seed;

import com.chaipay.channel.Channel;
import com.chaipay.channel.ChannelRepository;
import com.chaipay.common.Enums;
import com.chaipay.merchant.Merchant;
import com.chaipay.merchant.MerchantRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 铺底数据：商户与通道。
 * 商户清单在 resources/seed/merchants.csv（1500 家，覆盖 38 个国家/地区），
 * CSV 与 docs/02-铺底基础数据/02-商户铺底.sql 同源，改数据只改 CSV 一处。
 */
@Component
public class SeedData implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(SeedData.class);
    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final String MERCHANT_CSV = "seed/merchants.csv";

    private final MerchantRepository merchants;
    private final ChannelRepository channels;

    public SeedData(MerchantRepository merchants, ChannelRepository channels) {
        this.merchants = merchants;
        this.channels = channels;
    }

    @Override
    public void run(String... args) {
        seedMerchants();
        seedChannels();
    }

    /** 按商户号补齐：空库铺满，老库只补缺的，已在库里的不动（改过的名称、费率不会被覆盖） */
    private void seedMerchants() {
        List<SeedMerchant> seeds = loadMerchants();
        Set<String> existing = new HashSet<>();
        merchants.findAll().forEach(m -> existing.add(m.getMerchantNo()));
        if (existing.size() >= seeds.size()) {
            return;
        }
        int added = 0;
        for (SeedMerchant s : seeds) {
            if (existing.contains(s.merchantNo())) continue;
            merchants.save(merchant(s));
            added++;
        }
        log.info("seeded {} merchants (库内共 {} 家)", added, existing.size() + added);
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

    private Merchant merchant(SeedMerchant s) {
        Merchant m = new Merchant();
        m.setMerchantNo(s.merchantNo());
        m.setName(s.name());
        m.setCountry(s.country());
        m.setSettlementCurrency(s.currency());
        m.setMcc(s.mcc());
        m.setFeeRateBps(s.feeRateBps());
        m.setFixedFeeMinor(s.fixedFeeMinor());
        m.setRiskLevel(s.riskLevel());
        m.setStatus(s.status());
        m.setCreatedAt(LocalDateTime.parse(s.createdAt(), TS));
        return m;
    }

    private void seedChannels() {
        if (channels.count() == 0) {
            channels.save(channel("CH_US_CARD", "US Card Acquiring", Enums.ChannelType.CARD_ACQUIRER,
                    "USD,EUR,GBP,HKD", "US,GB,DE,FR,HK", 180, 0.94, 9, "ACTIVE"));
            channels.save(channel("CH_EU_CARD", "EU Card Acquiring", Enums.ChannelType.CARD_ACQUIRER,
                    "EUR,USD,GBP", "DE,FR,ES,IT,NL", 150, 0.91, 8, "ACTIVE"));
            channels.save(channel("CH_SEA_WALLET", "SEA Local Wallet", Enums.ChannelType.LOCAL_WALLET,
                    "THB,IDR,MYR,SGD,PHP", "TH,ID,MY,SG,PH", 90, 0.96, 7, "ACTIVE"));
            channels.save(channel("CH_SEPA_RAIL", "SEPA Bank Rail", Enums.ChannelType.BANK_RAIL,
                    "EUR,GBP", "DE,FR,NL,ES", 60, 0.98, 6, "ACTIVE"));
            channels.save(channel("CH_STRIPE", "Stripe (adapter reserved)", Enums.ChannelType.CARD_ACQUIRER,
                    "USD,EUR,GBP", "*", 200, 0.93, 5, "DOWN"));
            log.info("seeded 5 channels");
        }
        // chaipay 是专属支付产品通道：不参与通用路由，只能由 chaipay 产品模块指定。
        // 单独判断而不并进上面的 count==0，老库升级时也能补上。
        if (channels.findAll().stream().noneMatch(c -> "CH_CHAIPAY".equals(c.getCode()))) {
            Channel chaipay = channel("CH_CHAIPAY", "chaipay Wallet", Enums.ChannelType.LOCAL_WALLET,
                    "USD,CNY,EUR,GBP,HKD,SGD,JPY", "*", 100, 0.99, 20, "ACTIVE");
            chaipay.setRoutable(false);
            channels.save(chaipay);
            log.info("seeded chaipay channel");
        }
    }

    private Channel channel(String code, String name, Enums.ChannelType type, String currencies,
                            String countries, int costBps, double authRate, int priority, String status) {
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

    private record SeedMerchant(String merchantNo, String name, String country, String currency, String mcc,
                                int feeRateBps, long fixedFeeMinor, String riskLevel, String status,
                                String createdAt) {
    }
}
