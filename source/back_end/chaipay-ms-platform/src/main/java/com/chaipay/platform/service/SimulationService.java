package com.chaipay.platform.service;

import com.chaipay.channel.entity.Channel;
import com.chaipay.channel.service.ChannelService;
import com.chaipay.common.enums.Enums;
import com.chaipay.common.exception.BizException;
import com.chaipay.fx.support.CurrencyMeta;
import com.chaipay.fx.support.FxRateProvider;
import com.chaipay.merchant.entity.Merchant;
import com.chaipay.merchant.service.MerchantService;
import com.chaipay.payment.dto.CreatePaymentDTO;
import com.chaipay.payment.service.PaymentService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 造真实感流量：多商户、多币种、多国家、多支付方式，并保留一部分手动请款/3DS 的样本，
 * 让看板、对账、账本都不是空表。
 */
@Service
public class SimulationService {

    private static final Logger log = LoggerFactory.getLogger(SimulationService.class);

    private final MerchantService merchantService;
    private final ChannelService channelService;
    private final PaymentService paymentService;
    private final FxRateProvider rateProvider;

    public SimulationService(MerchantService merchantService, ChannelService channelService,
                             PaymentService paymentService, FxRateProvider rateProvider) {
        this.merchantService = merchantService;
        this.channelService = channelService;
        this.paymentService = paymentService;
        this.rateProvider = rateProvider;
    }

    /**
     * 批量生成支付流水，可指定商户。
     */
    public SimResult generate(int count, String merchantNo) {
        List<Merchant> merchants = merchantNo == null || merchantNo.isBlank()
                ? merchantService.list()
                : List.of(merchantService.require(merchantNo));
        List<Channel> channels = channelService.list().stream()
                .filter(c -> c.getStatus() == com.chaipay.common.enums.Enums.ChannelStatus.ACTIVE && !c.isCircuitOpen())
                .toList();

        if (merchants.isEmpty() || channels.isEmpty()) {
            throw new BizException("缺少商户或可用通道，无法生成流量数据");
        }

        int captured = 0;
        int authorized = 0;
        int pending = 0;
        int failed = 0;
        int other = 0;
        long start = System.currentTimeMillis();

        for (int i = 0; i < count; i++) {
            Merchant merchant = merchants.get(ThreadLocalRandom.current().nextInt(merchants.size()));
            Channel channel = channels.get(ThreadLocalRandom.current().nextInt(channels.size()));

            String currency = pickCurrency(channel, merchant);
            if (currency == null) {
                continue;
            }
            String country = pickCountry(channel, merchant);
            String paymentMethod = switch (channel.getType()) {
                case LOCAL_WALLET -> "WALLET";
                case BANK_RAIL -> "BANK";
                default -> "CARD";
            };
            long amountMinor = randomAmountMinor(currency);

            CreatePaymentDTO request = new CreatePaymentDTO(
                    merchant.getMerchantNo(),
                    "SIM" + System.currentTimeMillis() + i,
                    amountMinor,
                    currency,
                    null,
                    null,
                    country,
                    paymentMethod,
                    null,
                    ThreadLocalRandom.current().nextBoolean() ? "BALANCED" : "SUCCESS_RATE_FIRST",
                    ThreadLocalRandom.current().nextInt(100) < 80,
                    true);

            try {
                Enums.PaymentStatus status = paymentService
                        .create(request, "SIM-" + request.orderNo())
                        .intent().getStatus();
                switch (status) {
                    case CAPTURED -> captured++;
                    case AUTHORIZED -> authorized++;
                    case AUTHORIZING -> pending++;
                    case FAILED -> failed++;
                    default -> other++;
                }
            } catch (Exception e) {
                failed++;
                log.warn("simulation order failed orderNo={} reason={}", request.orderNo(), e.getMessage());
            }
        }

        return new SimResult(count, captured, authorized, pending, failed, other,
                System.currentTimeMillis() - start);
    }

    /**
     * 按币种给出符合真实客单价的区间。日元、韩元、印尼盾、越南盾这类零小数币种的
     * 面值天然大，不能和 USD 用同一区间，否则会造出 0.04 元这种假数据。
     */
    private long randomAmountMinor(String currency) {
        int scale = (int) Math.pow(10, CurrencyMeta.decimals(currency));
        long major = switch (currency) {
            case "JPY" -> ThreadLocalRandom.current().nextLong(800, 60000);
            case "KRW" -> ThreadLocalRandom.current().nextLong(5000, 300000);
            case "IDR" -> ThreadLocalRandom.current().nextLong(20000, 2500000);
            case "VND" -> ThreadLocalRandom.current().nextLong(30000, 4000000);
            case "THB" -> ThreadLocalRandom.current().nextLong(200, 15000);
            case "KWD", "BHD", "JOD" -> ThreadLocalRandom.current().nextLong(5, 400);
            default -> ThreadLocalRandom.current().nextLong(20, 2500);
        };
        return major * scale;
    }

    private String pickCurrency(Channel channel, Merchant merchant) {
        List<String> candidates = channel.currencyList().stream()
                .filter(rateProvider::supports)
                .toList();
        if (candidates.isEmpty()) {
            return null;
        }
        // 70% 用商户结算币种（同币种，简单单），30% 用渠道其他币种（触发 FX 锁汇）
        if (candidates.contains(merchant.getSettlementCurrency())
                && ThreadLocalRandom.current().nextInt(100) < 70) {
            return merchant.getSettlementCurrency();
        }
        return candidates.get(ThreadLocalRandom.current().nextInt(candidates.size()));
    }

    private String pickCountry(Channel channel, Merchant merchant) {
        List<String> countries = channel.countryList();
        if (countries.contains("*")) {
            return merchant.getCountry();
        }
        return countries.get(ThreadLocalRandom.current().nextInt(countries.size()));
    }

    public record SimResult(int requested, int captured, int authorized, int pendingUnknown,
                            int failed, int other, long costMs) {
    }
}
