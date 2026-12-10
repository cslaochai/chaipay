package com.chaipay.common.config;

import com.fasterxml.jackson.datatype.jsr310.deser.LocalDateDeserializer;
import com.fasterxml.jackson.datatype.jsr310.deser.LocalDateTimeDeserializer;
import com.fasterxml.jackson.datatype.jsr310.deser.LocalTimeDeserializer;
import com.fasterxml.jackson.datatype.jsr310.ser.LocalDateSerializer;
import com.fasterxml.jackson.datatype.jsr310.ser.LocalDateTimeSerializer;
import com.fasterxml.jackson.datatype.jsr310.ser.LocalTimeSerializer;
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

/**
 * 全局时间格式：接口里一律输出 {@code yyyy-MM-dd HH:mm:ss}，不再出现 ISO 的 T 分隔。
 *
 * <p>application.yml 里的 {@code spring.jackson.date-format} 只对 {@link java.util.Date} 生效，
 * java.time 的类型由 JavaTimeModule 按 ISO-8601 输出，所以列表里的 createdAt 才会长成
 * {@code 2026-12-10T10:20:30}。这里把 LocalDateTime / LocalDate / LocalTime 的序列化与反序列化
 * 都固定成库里、页面上一眼能读的格式，前后端不用各写一遍格式化。
 */
@Configuration
public class ChaipayJacksonConfig {

    /** 日期时间：yyyy-MM-dd HH:mm:ss */
    public static final String DATE_TIME_PATTERN = "yyyy-MM-dd HH:mm:ss";

    /** 日期：yyyy-MM-dd */
    public static final String DATE_PATTERN = "yyyy-MM-dd";

    /** 时间：HH:mm:ss */
    public static final String TIME_PATTERN = "HH:mm:ss";

    /**
     * 统一时间序列化格式，避免前端拿到数组形式的时间戳。
     */
    @Bean
    public Jackson2ObjectMapperBuilderCustomizer chaipayTimeCustomizer() {
        DateTimeFormatter dateTime = DateTimeFormatter.ofPattern(DATE_TIME_PATTERN);
        DateTimeFormatter date = DateTimeFormatter.ofPattern(DATE_PATTERN);
        DateTimeFormatter time = DateTimeFormatter.ofPattern(TIME_PATTERN);

        return builder -> builder
                .serializerByType(LocalDateTime.class, new LocalDateTimeSerializer(dateTime))
                .deserializerByType(LocalDateTime.class, new LocalDateTimeDeserializer(dateTime))
                .serializerByType(LocalDate.class, new LocalDateSerializer(date))
                .deserializerByType(LocalDate.class, new LocalDateDeserializer(date))
                .serializerByType(LocalTime.class, new LocalTimeSerializer(time))
                .deserializerByType(LocalTime.class, new LocalTimeDeserializer(time));
    }
}
