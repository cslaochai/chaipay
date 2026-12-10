package com.chaipay.common.util.id;

/**
 * 雪花发号器：41 位毫秒时间戳 + 10 位机器号 + 12 位序列号。
 *
 * <p>主键不再交给数据库自增，原因有三：建表脚本里不出现 AUTO_INCREMENT，库表可以随分库分表挪；
 * 号段在应用侧就已确定，插入前就能拿到主键，幂等与对账不用等回填；单机每秒可发 400 万上下，够这套系统跑。
 *
 * <p>机器号默认 0，多实例部署时用 -Dchaipay.snowflake.worker-id=N 或环境变量 CHAIPAY_WORKER_ID 覆盖，
 * 取值 0~1023，同一套库里的实例不要重号。
 */
public final class Snowflake {

    /** 起始纪元 2023-11-15 06:13:20 UTC，取一个比系统上线早的整点，时间戳就从这里算起。 */
    private static final long EPOCH = 1_700_000_000_000L;
    private static final long WORKER_BITS = 10L;
    private static final long SEQUENCE_BITS = 12L;
    private static final long MAX_WORKER_ID = (1L << WORKER_BITS) - 1;
    private static final long MAX_SEQUENCE = (1L << SEQUENCE_BITS) - 1;
    private static final long WORKER_SHIFT = SEQUENCE_BITS;
    private static final long TIMESTAMP_SHIFT = SEQUENCE_BITS + WORKER_BITS;
    private static final long MAX_BACKWARD_MS = 5L;

    private static final Snowflake INSTANCE = new Snowflake(resolveWorkerId());

    private final long workerId;
    private long lastMillis = -1L;
    private long sequence = 0L;

    private Snowflake(long workerId) {
        this.workerId = workerId;
    }

    /** 全局唯一入口，返回 19 位长整型主键。 */
    public static long next() {
        return INSTANCE.nextId();
    }

    private synchronized long nextId() {
        long now = System.currentTimeMillis();
        if (now < lastMillis) {
            long backward = lastMillis - now;
            if (backward > MAX_BACKWARD_MS) {
                throw new IllegalStateException("系统时钟回拨 " + backward + "ms，雪花发号暂停");
            }
            // 小幅回拨就等一会儿，保证时间戳单调
            now = waitUntil(lastMillis);
        }
        if (now == lastMillis) {
            sequence = (sequence + 1) & MAX_SEQUENCE;
            if (sequence == 0) {
                now = waitUntil(lastMillis + 1);
            }
        } else {
            sequence = 0L;
        }
        lastMillis = now;
        return ((now - EPOCH) << TIMESTAMP_SHIFT) | (workerId << WORKER_SHIFT) | sequence;
    }

    private long waitUntil(long target) {
        long now = System.currentTimeMillis();
        while (now < target) {
            Thread.onSpinWait();
            now = System.currentTimeMillis();
        }
        return now;
    }

    private static long resolveWorkerId() {
        String raw = System.getProperty("chaipay.snowflake.worker-id");
        if (raw == null || raw.isBlank()) {
            raw = System.getenv("CHAIPAY_WORKER_ID");
        }
        if (raw == null || raw.isBlank()) {
            return 0L;
        }
        try {
            long id = Long.parseLong(raw.trim());
            if (id < 0 || id > MAX_WORKER_ID) {
                throw new IllegalArgumentException("机器号必须在 0~" + MAX_WORKER_ID + " 之间：" + raw);
            }
            return id;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("机器号不是数字：" + raw, e);
        }
    }
}
