package com.chaipay.auth.repository;

import com.chaipay.auth.entity.SysRolePermission;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface SysRolePermissionRepository extends JpaRepository<SysRolePermission, Long> {

    List<SysRolePermission> findByRoleCode(String roleCode);

    List<SysRolePermission> findByRoleCodeIn(Collection<String> roleCodes);

    long countByPermCode(String permCode);

    long countByRoleCode(String roleCode);

    void deleteByRoleCode(String roleCode);
}
