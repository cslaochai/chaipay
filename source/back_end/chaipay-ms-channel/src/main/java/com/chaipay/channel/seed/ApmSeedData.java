package com.chaipay.channel.seed;

import com.chaipay.channel.entity.ApmMethod;
import com.chaipay.channel.entity.ApmProvider;
import com.chaipay.channel.repository.ApmMethodRepository;
import com.chaipay.channel.repository.ApmProviderRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * 本地支付方式铺底：空库时灌四条最常用的本地清算线路。
 *
 * <p>选这四条的理由是市场覆盖：巴西 PIX、欧洲 SEPA 直接借记、印度 UPI、日本便利店现金，
 * 四家覆盖了跨境收单里「卡之外」的主要付款习惯，演示时也能立刻讲清业务差异。
 */
@Component
@Order(32)
public class ApmSeedData implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(ApmSeedData.class);

    private final ApmProviderRepository providers;
    private final ApmMethodRepository methods;

    public ApmSeedData(ApmProviderRepository providers, ApmMethodRepository methods) {
        this.providers = providers;
        this.methods = methods;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (providers.count() > 0) {
            return;
        }
        seed("APP_PIX_BR", "Banco Central PIX", "BR", "SCHEME", "PIX", "PIX", "A2A", "BRL");
        seed("APP_SEPA_DE", "SEPA Clearing House", "DE", "SCHEME", "SEPA_DD", "SEPA 直接借记", "DIRECT_DEBIT", "EUR");
        seed("APP_UPI_IN", "NPCI UPI", "IN", "SCHEME", "UPI", "UPI 收款", "A2A", "INR");
        seed("APP_KONBINI_JP", "Konbini Payment", "JP", "PSP", "KONBINI", "便利店付款", "CASH", "JPY");
        log.info("apm seed: 本地支付方式铺底完成");
    }

    /**
     * 灌一个提供方 + 一个支付方式。
     *
     * @param providerCode 提供方编码
     * @param providerName 提供方名称
     * @param country      国家二字码
     * @param providerType 提供方类型
     * @param methodCode   方式编码
     * @param methodName   方式名称
     * @param methodType   方式类型
     * @param currency     币种
     */
    private void seed(String providerCode, String providerName, String country, String providerType,
                      String methodCode, String methodName, String methodType, String currency) {
        ApmProvider provider = new ApmProvider();
        provider.setProviderCode(providerCode);
        provider.setProviderName(providerName);
        provider.setCountryCode(country);
        provider.setProviderType(providerType);
        provider.setStatus("ACTIVE");
        providers.save(provider);

        ApmMethod method = new ApmMethod();
        method.setMethodCode(methodCode);
        method.setProviderCode(providerCode);
        method.setMethodName(methodName);
        method.setMethodType(methodType);
        method.setCurrency(currency);
        method.setStatus("ACTIVE");
        methods.save(method);
    }
}