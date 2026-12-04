package com.corridor.seed;

import com.corridor.channel.Channel;
import com.corridor.channel.ChannelRepository;
import com.corridor.common.Enums;
import com.corridor.merchant.Merchant;
import com.corridor.merchant.MerchantRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

@Component
public class SeedData implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(SeedData.class);

    private final MerchantRepository merchants;
    private final ChannelRepository channels;

    public SeedData(MerchantRepository merchants, ChannelRepository channels) {
        this.merchants = merchants;
        this.channels = channels;
    }

    @Override
    public void run(String... args) {
        if (merchants.count() == 0) {
            merchants.save(merchant("Aurora Global Store", "US", "USD", "5999", 250, 0, "NORMAL"));
            merchants.save(merchant("Straits Digital", "SG", "SGD", "5732", 280, 200, "NORMAL"));
            merchants.save(merchant("Yangtze Export", "CN", "CNY", "5045", 220, 0, "NORMAL"));
            log.info("seeded 3 merchants");
        }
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

    private Merchant merchant(String name, String country, String settleCurrency, String mcc,
                              int feeRateBps, long fixedFeeMinor, String riskLevel) {
        Merchant m = new Merchant();
        m.setMerchantNo("MER" + country + "0001");
        m.setName(name);
        m.setCountry(country);
        m.setSettlementCurrency(settleCurrency);
        m.setMcc(mcc);
        m.setFeeRateBps(feeRateBps);
        m.setFixedFeeMinor(fixedFeeMinor);
        m.setRiskLevel(riskLevel);
        m.setStatus("ACTIVE");
        m.setCreatedAt(LocalDateTime.now());
        return m;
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
}
