package com.chaipay.config;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 启动必需配置校验：仓库不提供任何兜底密钥，缺参时一次性列出全部缺失项并终止启动。
 *
 * <p>密钥与口令已移到用户目录 {@code ~/.chaipay/application-local.yml}（由 spring.config.import 引入）
 * 或同名环境变量。这里不做任何默认值填充、不打印配置值，只报告配置键与对应的环境变量名，
 * 避免「缺一个参启动一次、再缺一个再启动一次」的逐个踩坑，也避免静默使用弱密钥。
 *
 * <p>放在 ApplicationRunner 是为了与其他初始化器保持同一装配方式；{@code @Value} 类占位符
 * 若无法解析会在更早的 Bean 创建阶段失败，两者互补，共同保证缺参不放行。
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequiredConfigValidator implements ApplicationRunner {

    /** 配置键 -> 环境变量名，LinkedHashMap 保证报错顺序稳定 */
    private static final Map<String, String> REQUIRED = new LinkedHashMap<>();

    static {
        REQUIRED.put("spring.datasource.url", "CHAIPAY_DB_URL");
        REQUIRED.put("spring.datasource.username", "CHAIPAY_DB_USERNAME");
        REQUIRED.put("spring.datasource.password", "CHAIPAY_DB_PASSWORD");
        REQUIRED.put("chaipay.auth.jwt-secret", "CHAIPAY_JWT_SECRET");
        REQUIRED.put("chaipay.app-private-key", "CHAIPAY_APP_PRIVATE_KEY");
        REQUIRED.put("chaipay.chaipay-public-key", "CHAIPAY_PUBLIC_KEY");
        REQUIRED.put("chaipay.platform-private-key", "CHAIPAY_PLATFORM_PRIVATE_KEY");
        REQUIRED.put("chaipay.app-public-key", "CHAIPAY_APP_PUBLIC_KEY");
    }

    private final Environment env;

    public RequiredConfigValidator(Environment env) {
        this.env = env;
    }

    @Override
    public void run(ApplicationArguments args) {
        List<String> missing = new ArrayList<>();
        for (Map.Entry<String, String> entry : REQUIRED.entrySet()) {
            String value = env.getProperty(entry.getKey());
            // 未解析的占位符也算缺失：环境变量没注入时 Environment 里存的是原始 ${...}
            if (!StringUtils.hasText(value) || value.startsWith("${")) {
                missing.add("  - " + entry.getKey() + "  <- " + entry.getValue());
            }
        }
        if (!missing.isEmpty()) {
            throw new IllegalStateException("ChaiPay 启动中止：以下必需配置缺失或未解析（仓库不提供默认密钥）\n"
                    + String.join("\n", missing)
                    + "\n修复方式（二选一）：\n"
                    + "  1) 在 ~/.chaipay/application-local.yml 提供同名配置键（本机由 spring.config.import 引入）；\n"
                    + "  2) 以同名环境变量注入。");
        }
    }
}
