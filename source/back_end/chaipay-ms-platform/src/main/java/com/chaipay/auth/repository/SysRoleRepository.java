package com.chaipay.auth.repository;

import com.chaipay.auth.entity.SysRole;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
/**
 * 角色仓储：按编码查角色，新增前校验编码唯一。
 */

public interface SysRoleRepository extends JpaRepository<SysRole, Long> {

    Optional<SysRole> findByRoleCode(String roleCode);

    boolean existsByRoleCode(String roleCode);

    List<SysRole> findAllByOrderByRoleCodeAsc();
}
