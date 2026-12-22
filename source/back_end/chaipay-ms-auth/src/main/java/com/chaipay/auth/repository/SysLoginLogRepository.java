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

    /**
     * 登录日志分页：账号模糊、结果精确，条件与总数都在库里算。
     *
     * @param username 账号关键字，可空
     * @param result   登录结果，可空
     * @param page     分页对象
     * @return 分页结果
     */
    default com.baomidou.mybatisplus.core.metadata.IPage<SysLoginLog> page(
            String username, String result,
            com.baomidou.mybatisplus.extension.plugins.pagination.Page<SysLoginLog> page) {
        return selectPage(page, Wrappers.<SysLoginLog>lambdaQuery()
                .like(username != null && !username.isBlank(), SysLoginLog::getUsername,
                        username == null ? null : username.trim().toLowerCase())
                .eq(result != null && !result.isBlank(), SysLoginLog::getResult, result)
                .orderByDesc(SysLoginLog::getLoggedAt));
    }
}
