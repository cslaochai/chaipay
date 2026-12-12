package com.chaipay.auth.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.auth.entity.SysLoginLog;
import com.chaipay.common.mybatis.BaseRepository;

import java.util.List;

/**
 * 登录日志仓储：按账号与结果筛选，倒序取最近记录。
 */
public interface SysLoginLogRepository extends BaseRepository<SysLoginLog> {

    /** 最近 200 条登录记录，新记录在前。 */
    default List<SysLoginLog> findTop200ByOrderByLoggedAtDesc() {
        return selectList(Wrappers.<SysLoginLog>lambdaQuery()
                .orderByDesc(SysLoginLog::getLoggedAt)
                .last("LIMIT 200"));
    }
}
