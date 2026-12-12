package com.chaipay.auth.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.auth.entity.SysRolePermission;
import com.chaipay.common.mybatis.BaseRepository;

import java.util.Collection;
import java.util.List;

/**
 * 角色-权限关联仓储：按角色查已授权限、按角色删除后重建。
 */
public interface SysRolePermissionRepository extends BaseRepository<SysRolePermission> {

    /** 某角色的全部权限关联。 */
    default List<SysRolePermission> findByRoleCode(String roleCode) {
        return selectList(Wrappers.<SysRolePermission>lambdaQuery()
                .eq(SysRolePermission::getRoleCode, roleCode));
    }

    /** 多个角色的权限关联，一次取回避免循环查库。 */
    default List<SysRolePermission> findByRoleCodeIn(Collection<String> roleCodes) {
        if (roleCodes == null || roleCodes.isEmpty()) {
            return List.of();
        }
        return selectList(Wrappers.<SysRolePermission>lambdaQuery()
                .in(SysRolePermission::getRoleCode, roleCodes));
    }

    /** 某权限点被多少角色引用，用于删除前校验。 */
    default long countByPermCode(String permCode) {
        Long total = selectCount(Wrappers.<SysRolePermission>lambdaQuery()
                .eq(SysRolePermission::getPermCode, permCode));
        return total == null ? 0L : total;
    }

    /** 某角色挂了多少权限点。 */
    default long countByRoleCode(String roleCode) {
        Long total = selectCount(Wrappers.<SysRolePermission>lambdaQuery()
                .eq(SysRolePermission::getRoleCode, roleCode));
        return total == null ? 0L : total;
    }

    /** 重建授权前先按角色清空。 */
    default void deleteByRoleCode(String roleCode) {
        delete(Wrappers.<SysRolePermission>lambdaQuery()
                .eq(SysRolePermission::getRoleCode, roleCode));
    }
}
