package com.chaipay.auth.repository;

import com.chaipay.auth.entity.SysMenu;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
/**
 * 菜单仓储：按排序取全部菜单，服务端再按权限过滤成树。
 */

public interface SysMenuRepository extends JpaRepository<SysMenu, Long> {

    List<SysMenu> findAllByOrderBySortNoAsc();

    List<SysMenu> findByVisibleTrueOrderBySortNoAsc();
}
