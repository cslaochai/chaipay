package com.chaipay.auth.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.auth.entity.SysRole;
import com.chaipay.common.mybatis.BaseRepository;

import java.util.List;
import java.util.Optional;

/**
 * 角色仓储：按编码查角色，新增前校验编码唯一。
 */
public interface SysRoleRepository extends BaseRepository<SysRole> {

    /** 按角色编码查询。 */
    default Optional<SysRole> findByRoleCode(String roleCode) {
        return Optional.ofNullable(selectOne(Wrappers.<SysRole>lambdaQuery()
                .eq(SysRole::getRoleCode, roleCode)));
    }

    /** 角色编码是否已存在。 */
    default boolean existsByRoleCode(String roleCode) {
        Long total = selectCount(Wrappers.<SysRole>lambdaQuery().eq(SysRole::getRoleCode, roleCode));
        return total != null && total > 0;
    }

    /** 全部角色，按编码升序。 */
    default List<SysRole> findAllByOrderByRoleCodeAsc() {
        return selectList(Wrappers.<SysRole>lambdaQuery().orderByAsc(SysRole::getRoleCode));
    }
}
