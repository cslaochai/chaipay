package com.chaipay.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 历史库补丁：H2 的 check 约束不会跟着 ddl-auto=update 扩展。
 *
 * <p>踩过的坑：给 {@code AttemptStatus} 加了 PENDING_PAY 之后，启动一切正常，
 * 等到真去插一条这种状态的数据才报 check 约束冲突——因为建表时生成的
 * {@code check (status in ('SUCCEEDED', ...))} 还钉在库文件里，ddl-auto 只加列不改约束。
 *
 * <p>这次账户流水要往 ledger_entry.biz_type 写 ACCOUNT_RECHARGE 等新值，同一个坑。
 * 处理办法：启动后按元数据找出该列上的 check 约束，直接 drop 掉，让业务层自己控制取值。
 * 生产上不会这么干（生产要出迁移脚本、走审批），这里是为了本地演示库能平滑升级。
 */
@Component
public class LedgerSchemaPatch {

    private static final Logger log = LoggerFactory.getLogger(LedgerSchemaPatch.class);

    private final JdbcTemplate jdbc;

    public LedgerSchemaPatch(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * 启动时清掉 H2 旧版本遗留的 check 约束，避免新增业务类型被拦。
     */
    @EventListener(ApplicationReadyEvent.class)
    public void dropBizTypeCheckConstraints() {
        try {
            List<String> constraints = jdbc.queryForList(
                    "select constraint_name from information_schema.constraint_column_usage "
                            + "where table_name = 'LEDGER_ENTRY' and column_name = 'BIZ_TYPE'", String.class);
            for (String name : constraints) {
                jdbc.execute("alter table \"LEDGER_ENTRY\" drop constraint \"" + name + "\"");
                log.info("已移除 ledger_entry.biz_type 的历史 check 约束：{}", name);
            }
        } catch (Exception e) {
            log.warn("检查 ledger_entry.biz_type 约束失败，若是新库可忽略：{}", e.getMessage());
        }
    }
}
