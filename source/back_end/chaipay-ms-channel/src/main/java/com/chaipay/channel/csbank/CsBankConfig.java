package com.chaipay.channel.csbank;

import org.springframework.boot.web.client.ClientHttpRequestFactories;
import org.springframework.boot.web.client.ClientHttpRequestFactorySettings;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * CS Bank 适配配置：一个带超时的 RestClient，超时短一点，
 * 银行慢不能把平台的线程池一起拖死。
 *
 * <p>CsBankProperties 由启动类的 @ConfigurationPropertiesScan 扫描注册，这里不再重复声明。
 */
@Configuration
public class CsBankConfig {

    /**
     * 银行调用专用 RestClient。
     *
     * @param properties 连接参数
     * @return RestClient
     */
    @Bean("csBankRestClient")
    public RestClient csBankRestClient(CsBankProperties properties) {
        ClientHttpRequestFactory factory = ClientHttpRequestFactories.get(
                ClientHttpRequestFactorySettings.DEFAULTS
                        .withConnectTimeout(java.time.Duration.ofMillis(properties.connectTimeout()))
                        .withReadTimeout(java.time.Duration.ofMillis(properties.readTimeout())));
        return RestClient.builder()
                .baseUrl(properties.baseUrl())
                .requestFactory(factory)
                .build();
    }
}