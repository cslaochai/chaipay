package com.chaipay.auth.repository;

import com.chaipay.auth.entity.SysPermission;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
/**
 * 权限点仓储：取全部权限点供角色授权勾选。
 */

public interface SysPermissionRepository extends JpaRepository<SysPermission, Long> {

    List<SysPermission> findAllByOrderBySortNoAsc();
}
