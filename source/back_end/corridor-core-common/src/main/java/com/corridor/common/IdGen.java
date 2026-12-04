package com.corridor.common;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.ThreadLocalRandom;

public final class IdGen {

    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS");

    private IdGen() {
    }

    /**
     * 业务单号：前缀 + 毫秒时间戳 + 3 位随机，既可读又不需要中心化发号器。
     * 生产上会换成号段/雪花，这里保留可读性方便面试演示。
     */
    public static String next(String prefix) {
        return prefix + TS.format(LocalDateTime.now()) + ThreadLocalRandom.current().nextInt(100, 999);
    }
}
