package com.chaipay.auth.repository;

import com.chaipay.auth.entity.SysUserRole;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
/**
 * 用户-角色关联仓储：按用户查角色、按用户删除后重建。
 */

public interface SysUserRoleRepository extends JpaRepository<SysUserRole, Long> {

    List<SysUserRole> findByUserId(Long userId);

    List<SysUserRole> findByUserIdIn(Collection<Long> userIds);

    long countByRoleCode(String roleCode);

    void deleteByUserId(Long userId);
}
