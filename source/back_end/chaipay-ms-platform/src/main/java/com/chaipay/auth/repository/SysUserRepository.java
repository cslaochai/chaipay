package com.chaipay.auth.repository;

import com.chaipay.auth.entity.SysUser;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
/**
 * 后台用户仓储：按账号查用户，登录鉴权与用户管理共用。
 */

public interface SysUserRepository extends JpaRepository<SysUser, Long> {

    Optional<SysUser> findByUsername(String username);

    boolean existsByUsername(String username);

    List<SysUser> findAllByOrderByCreatedAtDesc();
}
