package com.chaipay.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.MutablePropertySources;
import org.springframework.core.env.PropertySource;
import org.springframework.core.env.PropertySourcesPropertyResolver;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.env.Environment;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 配置基线的行为测试：主配置只携带非敏感项与环境变量占位，密钥不入库、不进 jar，缺参即失败。
 * 只使用虚构测试值，不复制、不打印任何本机敏感配置。
 */
class ApplicationConfigurationTest {

    private PropertySource<?> mainConfig() throws Exception {
        YamlPropertySourceLoader loader = new YamlPropertySourceLoader();
        List<PropertySource<?>> sources = loader.load("application", new ClassPathResource("application.yml"));
        assertEquals(1, sources.size(), "主配置应能正常解析为单一 YAML 源");
        return sources.get(0);
    }

    @Test
    void 敏感键均为环境变量占位且不含明文() throws Exception {
        PropertySource<?> yaml = mainConfig();
        Map<String, String> envKeys = Map.of(
                "spring.datasource.url", "CHAIPAY_DB_URL",
                "spring.datasource.username", "CHAIPAY_DB_USERNAME",
                "spring.datasource.password", "CHAIPAY_DB_PASSWORD",
                "chaipay.auth.jwt-secret", "CHAIPAY_JWT_SECRET",
                "chaipay.app-private-key", "CHAIPAY_APP_PRIVATE_KEY",
                "chaipay.chaipay-public-key", "CHAIPAY_PUBLIC_KEY",
                "chaipay.platform-private-key", "CHAIPAY_PLATFORM_PRIVATE_KEY",
                "chaipay.app-public-key", "CHAIPAY_APP_PUBLIC_KEY");
        envKeys.forEach((key, env) -> {
            Object value = yaml.getProperty(key);
            assertTrue(value instanceof String, key + " 应为字符串占位");
            assertEquals("${" + env + "}", value, key + " 必须来自指定环境变量占位");
            assertFalse(((String) value).contains("MIIE"), key + " 不得含 PEM 明文");
        });
    }

    @Test
    void 主配置通过用户目录外置本地配置() throws Exception {
        PropertySource<?> yaml = mainConfig();
        assertEquals("optional:file:${user.home}/.chaipay/application-local.yml",
                yaml.getProperty("spring.config.import"));
    }

    @Test
    void 环境变量缺失与提供两态() throws Exception {
        MutablePropertySources sources = new MutablePropertySources();
        sources.addLast(mainConfig());
        PropertySourcesPropertyResolver resolver = new PropertySourcesPropertyResolver(sources);

        // 未注入环境变量：占位符不可解析，等价于启动缺参失败
        assertThrows(IllegalArgumentException.class,
                () -> resolver.getProperty("chaipay.auth.jwt-secret"));

        // 注入后：解析为注入值
        sources.addFirst(new MapPropertySource("test-env",
                Map.of("CHAIPAY_JWT_SECRET", "unit-test-secret-value-32bytes-min")));
        assertEquals("unit-test-secret-value-32bytes-min",
                resolver.getProperty("chaipay.auth.jwt-secret"));
    }

    @Test
    void 本地敏感配置不在resources下因而不会打进jar() {
        assertFalse(new ClassPathResource("application-local.yml").exists(),
                "application-local.yml 必须外置到用户目录，不能出现在 classpath");
    }

    @Test
    void 缺参时启动校验一次性列出全部键名() {
        Environment env = mock(Environment.class);
        when(env.getProperty(anyString())).thenReturn(null);
        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> new RequiredConfigValidator(env).run(null));
        for (String key : List.of("spring.datasource.url", "chaipay.auth.jwt-secret",
                "chaipay.app-private-key", "chaipay.app-public-key", "CHAIPAY_JWT_SECRET")) {
            assertTrue(ex.getMessage().contains(key), "错误信息应包含 " + key);
        }
    }

    @Test
    void 未解析占位符同样视为缺参() {
        Environment env = mock(Environment.class);
        when(env.getProperty(anyString())).thenReturn("${CHAIPAY_DB_URL}");
        assertThrows(IllegalStateException.class,
                () -> new RequiredConfigValidator(env).run(null));
    }

    @Test
    void 配置齐备时校验放行() {
        Environment env = mock(Environment.class);
        when(env.getProperty(anyString())).thenReturn("unit-test-value");
        assertDoesNotThrow(() -> new RequiredConfigValidator(env).run(null));
    }
}
