package com.chaipay.auth.repository;

import com.chaipay.auth.entity.SysMenu;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SysMenuRepository extends JpaRepository<SysMenu, Long> {

    List<SysMenu> findAllByOrderBySortNoAsc();

    List<SysMenu> findByVisibleTrueOrderBySortNoAsc();
}
