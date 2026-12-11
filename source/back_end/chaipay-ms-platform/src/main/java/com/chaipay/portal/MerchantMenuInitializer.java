package com.chaipay.portal;

import com.chaipay.auth.entity.SysMenu;
import com.chaipay.auth.repository.SysMenuRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 商户控制台菜单的幂等铺底。
 *
 * <p>菜单由 sys_menu 驱动，前端不写死；老库已经存在平台菜单，重新导整份权限脚本会覆盖人工调整，
 * 所以这里只补缺失的四项，已存在的跳过。商户账号能看到哪些菜单，仍由角色上的 mch:** 权限决定。
 */
@Component
@Order(40)
public class MerchantMenuInitializer implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(MerchantMenuInitializer.class);

    /** 商户中心：分组 + 四个页面，编码与前端路由一一对应。 */
    private static final List<Menu> MENUS = List.of(
            new Menu("G_MCH", "商户中心", "", null, "Shop", null, 90),
            new Menu("mch-dashboard", "账户总览", "/mch/dashboard", "G_MCH", "Odometer", "mch:dashboard:view", 10),
            new Menu("mch-payments", "交易与退款", "/mch/payments", "G_MCH", "Tickets", "mch:trade:view", 20),
            new Menu("mch-bills", "对账与账单", "/mch/bills", "G_MCH", "DocumentChecked", "mch:recon:view", 30),
            new Menu("mch-accounts", "账户与结算", "/mch/accounts", "G_MCH", "Wallet", "mch:account:view", 40),
            new Menu("mch-disputes", "拒付与争议", "/mch/disputes", "G_MCH", "Warning", "mch:dispute:view", 50)
    );

    private final SysMenuRepository menus;

    public MerchantMenuInitializer(SysMenuRepository menus) {
        this.menus = menus;
    }

    @Override
    public void run(String... args) {
        int added = 0;
        for (Menu seed : MENUS) {
            if (menus.findByMenuCode(seed.code()).isPresent()) {
                continue;
            }
            SysMenu entity = new SysMenu();
            entity.setMenuCode(seed.code());
            entity.setMenuName(seed.name());
            entity.setPath(seed.path());
            entity.setParentCode(seed.parent());
            entity.setIcon(seed.icon());
            entity.setPermCode(seed.perm());
            entity.setSortNo(seed.sortNo());
            entity.setVisible(true);
            menus.save(entity);
            added++;
        }
        if (added > 0) {
            log.info("商户控制台菜单已补齐 {} 项", added);
        }
    }

    /** 菜单种子。 */
    private record Menu(String code, String name, String path, String parent, String icon,
                        String perm, int sortNo) {
    }
}