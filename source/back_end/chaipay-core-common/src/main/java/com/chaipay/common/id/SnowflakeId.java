package com.chaipay.common.id;

import com.chaipay.common.id.SnowflakeId;
import org.hibernate.annotations.IdGeneratorType;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 主键由雪花算法生成，替代 {@code @SnowflakeId}。
 *
 * <p>用法：实体主键字段上写 {@code @Id @SnowflakeId private Long id;}，
 * insert 前由 {@link SnowflakeIdGenerator} 取号，建表脚本里对应列不带 AUTO_INCREMENT。
 */
@IdGeneratorType(SnowflakeIdGenerator.class)
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.FIELD, ElementType.METHOD})
public @interface SnowflakeId {
}
