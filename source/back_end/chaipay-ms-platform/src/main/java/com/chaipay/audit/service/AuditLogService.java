package com.chaipay.audit.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.audit.entity.AuditLog;
import com.chaipay.audit.mapper.AuditLogMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 操作审计：写入走拦截器自动采集，查询给运营台列表用。
 * 写审计失败只告警不外抛——日志不能反过来把业务打死。
 */
@Service
public class AuditLogService {

    private static final Logger log = LoggerFactory.getLogger(AuditLogService.class);

    /** 列表最多回多少条，避免演示库越跑越大时页面被拖慢 */
    private static final int MAX_ROWS = 500;

    private final AuditLogMapper logs;

    public AuditLogService(AuditLogMapper logs) {
        this.logs = logs;
    }

    /**
     * 落一条审计。
     *
     * @param entry 已填好的审计行
     */
    public void record(AuditLog entry) {
        try {
            logs.insert(entry);
        } catch (RuntimeException e) {
            log.warn("audit write failed uri={} operator={} cause={}",
                    entry.getTargetNo(), entry.getOperator(), e.toString());
        }
    }

    /**
     * 审计列表：按操作人、模块、结果过滤，关键字匹配对象号与摘要。
     *
     * @param operator 操作人账号，模糊
     * @param module   模块
     * @param result   SUCCESS / FAILED
     * @param keyword  关键字，匹配对象号或摘要
     * @return 审计行，按时间倒序
     */
    public List<AuditLog> list(String operator, String module, String result, String keyword) {
        var query = Wrappers.<AuditLog>lambdaQuery();
        if (hasText(operator)) {
            query.like(AuditLog::getOperator, operator.trim());
        }
        if (hasText(module)) {
            query.eq(AuditLog::getModule, module.trim().toUpperCase());
        }
        if (hasText(result)) {
            query.eq(AuditLog::getResult, result.trim().toUpperCase());
        }
        if (hasText(keyword)) {
            String key = keyword.trim();
            query.and(w -> w.like(AuditLog::getTargetNo, key).or().like(AuditLog::getAfterDigest, key));
        }
        query.orderByDesc(AuditLog::getId).last("limit " + MAX_ROWS);
        return logs.selectList(query);
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
