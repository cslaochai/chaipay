package com.chaipay;

import com.chaipay.open.gateway.ChaipayProperties;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 启动壳：只做装配，不放业务。
 *
 * <p>实体与仓储现在分散在各 ms-* 模块的 jar 里，默认扫描只看启动类所在包的同包路径，
 * 所以这里显式把 entity / repository 的扫描根都指到 com.chaipay —— 与 HIS 在 his-web 里
 * 统一声明 Mapper 扫描是同一个意思。
 */
@SpringBootApplication(scanBasePackages = "com.chaipay")
@EntityScan(basePackages = "com.chaipay")
@EnableJpaRepositories(basePackages = "com.chaipay")
@MapperScan("com.chaipay.**.mapper")
@ConfigurationPropertiesScan(basePackages = "com.chaipay")
@EnableConfigurationProperties(ChaipayProperties.class)
@EnableScheduling
public class ChaiPayApplication {

    /**
     * 应用入口。
     */
    public static void main(String[] args) {
        SpringApplication.run(ChaiPayApplication.class, args);
    }
}
