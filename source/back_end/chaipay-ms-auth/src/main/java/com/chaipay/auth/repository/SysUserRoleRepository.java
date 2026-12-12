package com.chaipay.auth.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.auth.entity.SysUserRole;
import com.chaipay.common.mybatis.BaseRepository;

import java.util.Collection;
import java.util.List;

/**
 * 用户-角色关联仓储：按用户查角色、按用户删除后重建。
 */
public interface SysUserRoleRepository extends BaseRepository<SysUserRole> {

    /** 某用户的全部角色关联。 */
    default List<SysUserRole> findByUserId(Long userId) {
        return selectList(Wrappers.<SysUserRole>lambdaQuery().eq(SysUserRole::getUserId, userId));
    }

    /** 多个用户的角色关联，批量取。 */
    default List<SysUserRole> findByUserIdIn(Collection<Long> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return List.of();
        }
        return selectList(Wrappers.<SysUserRole>lambdaQuery().in(SysUserRole::getUserId, userIds));
    }

    /** 某角色下挂了多少用户，删除角色前校验。 */
    default long countByRoleCode(String roleCode) {
        Long total = selectCount(Wrappers.<SysUserRole>lambdaQuery().eq(SysUserRole::getRoleCode, roleCode));
        return total == null ? 0L : total;
    }

    /** 重置某用户的角色前先清空。 */
    default void deleteByUserId(Long userId) {
        delete(Wrappers.<SysUserRole>lambdaQuery().eq(SysUserRole::getUserId, userId));
    }
}
