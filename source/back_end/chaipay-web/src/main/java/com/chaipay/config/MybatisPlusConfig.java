package com.chaipay.config;

import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * MyBatis-Plus 装配：目前只装分页插件，其余按默认。
 *
 * <p>Mapper 扫描在 {@code ChaiPayApplication} 上统一声明（{@code com.chaipay.**.mapper}），
 * 与 HIS 在 his-web 里的做法一致，这里不再重复扫。
 */
@Configuration
public class MybatisPlusConfig {

    /**
     * 分页插件：不装的话 {@code Page} 查询会退化成全表捞回来再内存分页。
     *
     * @return 插件链
     */
    @Bean
    public MybatisPlusInterceptor mybatisPlusInterceptor() {
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
        interceptor.addInnerInterceptor(new PaginationInnerInterceptor(DbType.MYSQL));
        return interceptor;
    }
}