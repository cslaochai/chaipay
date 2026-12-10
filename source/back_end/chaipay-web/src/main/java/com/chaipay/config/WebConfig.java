package com.chaipay.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
/**
 * Web 全局配置：跨域规则与静态资源映射，前端联调时放开本地域名。
 */

@Configuration
public class WebConfig implements WebMvcConfigurer {

    /**
     * 放开前端本地调试的跨域访问。
     */
    @Override
    public void addCorsMappings(CorsRegistry registry) {
        // 本地演示：控制台跑在 5173，后端跑在 8080
        registry.addMapping("/**")
                .allowedOriginPatterns("*")
                .allowedMethods("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS")
                .allowedHeaders("*")
                .maxAge(3600);
    }
}
