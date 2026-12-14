package com.chaipay.channel.chaibank;

import org.springframework.boot.web.client.ClientHttpRequestFactories;
import org.springframework.boot.web.client.ClientHttpRequestFactorySettings;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * ChaiBank 适配配置：一个带超时的 RestClient，超时短一点，
 * 银行慢不能把平台的线程池一起拖死。
 *
 * <p>ChaiBankProperties 由启动类的 @ConfigurationPropertiesScan 扫描注册，这里不再重复声明。
 */
@Configuration
public class ChaiBankConfig {

    /**
     * 银行调用专用 RestClient。
     *
     * @param properties 连接参数
     * @return RestClient
     */
    @Bean("chaiBankRestClient")
    public RestClient chaiBankRestClient(ChaiBankProperties properties) {
        ClientHttpRequestFactory factory = ClientHttpRequestFactories.get(
                ClientHttpRequestFactorySettings.DEFAULTS
                        .withConnectTimeout(java.time.Duration.ofMillis(properties.connectTimeout()))
                        .withReadTimeout(java.time.Duration.ofMillis(properties.readTimeout())));
        RestClient.Builder builder = RestClient.builder()
                .baseUrl(properties.baseUrl())
                .requestFactory(factory);
        // 配了私钥才签名：本机不配也能联调，配了之后银行侧一律验签
        if (properties.signed()) {
            builder.requestInterceptor(new ChaiBankSigner(properties));
        }
        // 配了银行公钥才验响应；不配则兼容老版本银行
        if (properties.verifiesResponse()) {
            builder.requestInterceptor(new ChaiBankResponseVerifier(properties));
        }
        return builder.build();
    }
}