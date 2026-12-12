package com.chaipay.auth.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.auth.entity.SysMenu;
import com.chaipay.common.mybatis.BaseRepository;

import java.util.List;
import java.util.Optional;

/**
 * 菜单仓储：按排序取全部菜单，服务端再按权限过滤成树。
 */
public interface SysMenuRepository extends BaseRepository<SysMenu> {

    /** 全部菜单，按排序号升序。 */
    default List<SysMenu> findAllByOrderBySortNoAsc() {
        return selectList(Wrappers.<SysMenu>lambdaQuery().orderByAsc(SysMenu::getSortNo));
    }

    /** 可见菜单，按排序号升序。 */
    default List<SysMenu> findByVisibleTrueOrderBySortNoAsc() {
        return selectList(Wrappers.<SysMenu>lambdaQuery()
                .eq(SysMenu::isVisible, true)
                .orderByAsc(SysMenu::getSortNo));
    }

    /** 按菜单编码查询。 */
    default Optional<SysMenu> findByMenuCode(String menuCode) {
        return Optional.ofNullable(selectOne(Wrappers.<SysMenu>lambdaQuery()
                .eq(SysMenu::getMenuCode, menuCode)));
    }
}
