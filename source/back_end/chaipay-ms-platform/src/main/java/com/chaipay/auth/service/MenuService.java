package com.chaipay.auth.service;

import com.chaipay.auth.entity.SysMenu;
import com.chaipay.auth.repository.SysMenuRepository;
import com.chaipay.auth.vo.AuthVo;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 菜单不是前端写死的，而是按当前账号的权限码过滤后下发。
 * 分组没有权限码，只有当它下面还有可见子项时才返回。
 */
@Service
public class MenuService {

    private final SysMenuRepository menus;

    public MenuService(SysMenuRepository menus) {
        this.menus = menus;
    }

    public List<AuthVo.MenuVo> treeFor(Set<String> permissions) {
        List<SysMenu> all = menus.findByVisibleTrueOrderBySortNoAsc();
        Map<String, List<SysMenu>> byParent = all.stream()
                .filter(m -> m.getParentCode() != null)
                .collect(Collectors.groupingBy(SysMenu::getParentCode));

        return all.stream()
                .filter(m -> m.getParentCode() == null)
                .sorted(Comparator.comparingInt(SysMenu::getSortNo))
                .map(group -> {
                    List<AuthVo.MenuVo> children = byParent.getOrDefault(group.getMenuCode(), List.of()).stream()
                            .filter(item -> item.getPermCode() == null || item.getPermCode().isBlank()
                                    || permissions.contains(item.getPermCode()))
                            .sorted(Comparator.comparingInt(SysMenu::getSortNo))
                            .map(item -> new AuthVo.MenuVo(item.getMenuCode(), item.getMenuName(), item.getPath(),
                                    item.getIcon(), List.of()))
                            .toList();
                    if (children.isEmpty()) {
                        return null;
                    }
                    return new AuthVo.MenuVo(group.getMenuCode(), group.getMenuName(), group.getPath(),
                            group.getIcon(), children);
                })
                .filter(Objects::nonNull)
                .toList();
    }
}
