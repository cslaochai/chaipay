package com.chaipay.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
/**
 * 接口文档配置：声明 OpenAPI 基本信息与 JWT 认证方式，方便在 Swagger 里直接带令牌调试。
 */

@Configuration
public class OpenApiConfig {

    /**
     * 接口文档基础信息与 JWT 认证方式。
     */
    @Bean
    public OpenAPI ChaiPayOpenAPI() {
        return new OpenAPI().info(new Info()
                .title("chaipay 跨境支付编排与清算平台")
                .version("1.0")
                .description("收单 → 智能路由 → 授权/请款 → 多币种结算 → 三方对账 → 退款/拒付，全链路可回放"));
    }
}
