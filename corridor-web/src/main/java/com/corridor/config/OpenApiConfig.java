package com.corridor.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI CorridorOpenAPI() {
        return new OpenAPI().info(new Info()
                .title("Corridor 跨境支付编排与清算平台")
                .version("1.0")
                .description("收单 → 智能路由 → 授权/请款 → 多币种结算 → 三方对账 → 退款/拒付，全链路可回放"));
    }
}
