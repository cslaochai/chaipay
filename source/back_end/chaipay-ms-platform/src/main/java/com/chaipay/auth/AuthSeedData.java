package com.chaipay.auth;

import com.chaipay.auth.entity.SysMenu;
import com.chaipay.auth.entity.SysPermission;
import com.chaipay.auth.entity.SysRole;
import com.chaipay.auth.entity.SysRolePermission;
import com.chaipay.auth.entity.SysUser;
import com.chaipay.auth.entity.SysUserRole;
import com.chaipay.auth.repository.SysMenuRepository;
import com.chaipay.auth.repository.SysPermissionRepository;
import com.chaipay.auth.repository.SysRolePermissionRepository;
import com.chaipay.auth.repository.SysRoleRepository;
import com.chaipay.auth.repository.SysUserRepository;
import com.chaipay.auth.repository.SysUserRoleRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 运营台账号与权限铺底。只补缺，不覆盖：已存在的权限点、角色、用户都原样保留。
 * 初始口令仅用于首次登录，上线前应强制改密。
 */
@Component
@Order(1)
public class AuthSeedData implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(AuthSeedData.class);

    private static final List<Perm> PERMISSIONS = List.of(
            new Perm("dashboard:view", "运行总览", "MENU", "dashboard", 10),
            new Perm("flow:view", "资金流向", "MENU", "flow", 20),
            new Perm("payment:view", "交易查询", "MENU", "payment", 30),
            new Perm("payment:operate", "交易操作（请款/撤销/重试）", "BUTTON", "payment", 31),
            new Perm("refund:view", "退款查询", "MENU", "refund", 40),
            new Perm("refund:create", "发起退款", "BUTTON", "refund", 41),
            new Perm("anomaly:view", "异常交易", "MENU", "anomaly", 50),
            new Perm("chaipay:view", "财付宝支付", "MENU", "chaipay", 60),
            new Perm("chaipay:operate", "财付宝下单/关单/退款", "BUTTON", "chaipay", 61),
            new Perm("merchant:view", "商户查询", "MENU", "merchant", 70),
            new Perm("merchant:create", "商户进件", "BUTTON", "merchant", 71),
            new Perm("merchant:edit", "商户状态与费率", "BUTTON", "merchant", 72),
            new Perm("settlement:view", "清算与结算", "MENU", "settlement", 80),
            new Perm("settlement:run", "跑清算批", "BUTTON", "settlement", 81),
            new Perm("settlement:payout", "发起打款", "BUTTON", "settlement", 82),
            new Perm("account:view", "支付账户", "MENU", "account", 90),
            new Perm("account:operate", "开户/充值/提现/冻结", "BUTTON", "account", 91),
            new Perm("fx:view", "汇率与锁汇", "MENU", "fx", 100),
            new Perm("fx:quote", "发起锁汇报价", "BUTTON", "fx", 101),
            new Perm("recon:view", "对账查询", "MENU", "recon", 110),
            new Perm("recon:run", "跑对账", "BUTTON", "recon", 111),
            new Perm("recon:resolve", "差错处理", "BUTTON", "recon", 112),
            new Perm("ledger:view", "账本查询", "MENU", "ledger", 120),
            new Perm("risk:view", "风控事件", "MENU", "risk", 130),
            new Perm("dispute:view", "拒付与争议", "MENU", "dispute", 140),
            new Perm("dispute:operate", "拒付举证/裁决", "BUTTON", "dispute", 141),
            new Perm("notify:view", "通知日志", "MENU", "notify", 150),
            new Perm("notify:retry", "通知重投", "BUTTON", "notify", 151),
            new Perm("channel:view", "通道与路由", "MENU", "channel", 160),
            new Perm("channel:edit", "通道状态与熔断", "BUTTON", "channel", 161),
            new Perm("simulation:run", "流量仿真", "BUTTON", "simulation", 170),
            new Perm("system:user:view", "用户管理", "MENU", "system", 200),
            new Perm("system:user:edit", "用户维护", "BUTTON", "system", 201),
            new Perm("system:role:view", "角色权限", "MENU", "system", 210),
            new Perm("system:role:edit", "角色维护", "BUTTON", "system", 211),
            new Perm("system:log:view", "登录日志", "MENU", "system", 220)
    );

    private static final List<MenuSeed> MENUS = List.of(
            new MenuSeed("G_OVERVIEW", "总览", "", null, "Odometer", null, 10),
            new MenuSeed("G_TRADE", "交易", "", null, "Tickets", null, 20),
            new MenuSeed("G_MERCHANT", "商户", "", null, "Shop", null, 30),
            new MenuSeed("G_FUND", "资金", "", null, "Money", null, 40),
            new MenuSeed("G_RECON", "核对", "", null, "DocumentChecked", null, 50),
            new MenuSeed("G_RISK", "风险与争议", "", null, "Aim", null, 60),
            new MenuSeed("G_ACCESS", "接入与配置", "", null, "Message", null, 70),
            new MenuSeed("G_SYSTEM", "系统管理", "", null, "Setting", null, 80),

            new MenuSeed("dashboard", "运行总览", "/dashboard", "G_OVERVIEW", "Odometer", "dashboard:view", 10),
            new MenuSeed("flow-global", "全球跨境结算流向", "/flow/global", "G_OVERVIEW", "Connection", "flow:view", 20),
            new MenuSeed("flow-domestic", "国内支付流转", "/flow/domestic", "G_OVERVIEW", "MapLocation", "flow:view", 30),
            new MenuSeed("payments", "交易", "/payments", "G_TRADE", "Tickets", "payment:view", 10),
            new MenuSeed("refunds", "退款管理", "/refunds", "G_TRADE", "RefreshLeft", "refund:view", 20),
            new MenuSeed("anomalies", "异常交易", "/anomalies", "G_TRADE", "WarningFilled", "anomaly:view", 30),
            new MenuSeed("chaipay", "财付宝支付", "/chaipay", "G_TRADE", "Wallet", "chaipay:view", 40),
            new MenuSeed("merchants", "商户管理", "/merchants", "G_MERCHANT", "Shop", "merchant:view", 10),
            new MenuSeed("settlement", "清算与结算", "/settlement", "G_FUND", "Money", "settlement:view", 10),
            new MenuSeed("accounts", "支付账户", "/accounts", "G_FUND", "Wallet", "account:view", 20),
            new MenuSeed("fx", "汇率与锁汇", "/fx", "G_FUND", "Coin", "fx:view", 30),
            new MenuSeed("recon", "对账", "/recon", "G_RECON", "DocumentChecked", "recon:view", 10),
            new MenuSeed("ledger", "账本", "/ledger", "G_RECON", "Notebook", "ledger:view", 20),
            new MenuSeed("risk", "风控事件", "/risk", "G_RISK", "Aim", "risk:view", 10),
            new MenuSeed("disputes", "拒付与争议", "/disputes", "G_RISK", "ChatDotSquare", "dispute:view", 20),
            new MenuSeed("notify", "通知与日志", "/notify", "G_ACCESS", "Message", "notify:view", 10),
            new MenuSeed("channels", "通道与路由", "/channels", "G_ACCESS", "Connection", "channel:view", 20),
            new MenuSeed("users", "用户管理", "/system/users", "G_SYSTEM", "User", "system:user:view", 10),
            new MenuSeed("roles", "角色权限", "/system/roles", "G_SYSTEM", "UserFilled", "system:role:view", 20),
            new MenuSeed("login-logs", "登录日志", "/system/login-logs", "G_SYSTEM", "Document", "system:log:view", 30)
    );

    private static final Map<String, List<String>> ROLE_PERMS = new LinkedHashMap<>();

    static {
        ROLE_PERMS.put("10001", PERMISSIONS.stream().map(Perm::code).toList());
        ROLE_PERMS.put("10002", List.of(
                "dashboard:view", "flow:view",
                "payment:view", "payment:operate", "refund:view", "refund:create", "anomaly:view",
                "chaipay:view", "chaipay:operate",
                "merchant:view", "merchant:create", "merchant:edit",
                "settlement:view", "account:view", "fx:view",
                "recon:view", "ledger:view",
                "risk:view", "dispute:view", "dispute:operate",
                "notify:view", "notify:retry", "channel:view", "simulation:run"
        ));
        ROLE_PERMS.put("10003", List.of(
                "dashboard:view", "flow:view",
                "payment:view", "refund:view", "refund:create", "anomaly:view",
                "settlement:view", "settlement:run", "settlement:payout",
                "account:view", "account:operate",
                "fx:view", "fx:quote",
                "recon:view", "recon:run", "recon:resolve", "ledger:view",
                "channel:view", "notify:view"
        ));
        ROLE_PERMS.put("10004", List.of(
                "dashboard:view", "flow:view",
                "payment:view", "payment:operate", "refund:view", "anomaly:view",
                "risk:view", "dispute:view", "dispute:operate",
                "recon:view", "ledger:view"
        ));
    }

    private static final List<RoleSeed> ROLES = List.of(
            new RoleSeed("10001", "超级管理员", "平台全部功能，含用户与角色维护"),
            new RoleSeed("10002", "运营专员", "交易、商户、通知与仿真；不含资金出款与系统管理"),
            new RoleSeed("10003", "财务专员", "清算、出款、对账、账户与锁汇"),
            new RoleSeed("10004", "风控专员", "风控事件、拒付争议与交易处置")
    );

    private static final List<UserSeed> USERS = List.of(
            new UserSeed("admin", "系统管理员", "运营中心", "Admin@123", "10001"),
            new UserSeed("ops", "运营专员", "运营中心", "Ops@123", "10002"),
            new UserSeed("finance", "财务专员", "财务中心", "Fin@123", "10003"),
            new UserSeed("risk", "风控专员", "风控中心", "Risk@123", "10004")
    );

    /** 体验账号：一键登录只对这些账号放开，且可在配置里整体关闭 */
    public static final java.util.Set<String> DEMO_USERNAMES = USERS.stream()
            .map(UserSeed::username)
            .collect(java.util.stream.Collectors.toUnmodifiableSet());

    private final SysPermissionRepository permissions;
    private final SysMenuRepository menus;
    private final SysRoleRepository roles;
    private final SysRolePermissionRepository rolePermissions;
    private final SysUserRepository users;
    private final SysUserRoleRepository userRoles;
    private final PasswordEncoder passwordEncoder;

    public AuthSeedData(SysPermissionRepository permissions, SysMenuRepository menus, SysRoleRepository roles,
                        SysRolePermissionRepository rolePermissions, SysUserRepository users,
                        SysUserRoleRepository userRoles, PasswordEncoder passwordEncoder) {
        this.permissions = permissions;
        this.menus = menus;
        this.roles = roles;
        this.rolePermissions = rolePermissions;
        this.users = users;
        this.userRoles = userRoles;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public void run(String... args) {
        seedPermissions();
        seedMenus();
        seedRoles();
        seedUsers();
    }

    private void seedPermissions() {
        Map<String, SysPermission> existing = permissions.findAllByOrderBySortNoAsc().stream()
                .collect(java.util.stream.Collectors.toMap(SysPermission::getPermCode, p -> p, (a, b) -> a));
        int created = 0;
        for (Perm seed : PERMISSIONS) {
            if (existing.containsKey(seed.code())) {
                continue;
            }
            SysPermission entity = new SysPermission();
            entity.setPermCode(seed.code());
            entity.setPermName(seed.name());
            entity.setPermType(seed.type());
            entity.setParentCode(seed.parent());
            entity.setSortNo(seed.sort());
            permissions.save(entity);
            created++;
        }
        if (created > 0) {
            log.info("auth seed: {} permissions created", created);
        }
    }

    private void seedMenus() {
        Map<String, SysMenu> existing = menus.findAllByOrderBySortNoAsc().stream()
                .collect(java.util.stream.Collectors.toMap(SysMenu::getMenuCode, m -> m, (a, b) -> a));
        int created = 0;
        for (MenuSeed seed : MENUS) {
            if (existing.containsKey(seed.code())) {
                continue;
            }
            SysMenu entity = new SysMenu();
            entity.setMenuCode(seed.code());
            entity.setMenuName(seed.name());
            entity.setPath(seed.path());
            entity.setParentCode(seed.parent());
            entity.setIcon(seed.icon());
            entity.setPermCode(seed.perm());
            entity.setSortNo(seed.sort());
            entity.setVisible(true);
            menus.save(entity);
            created++;
        }
        if (created > 0) {
            log.info("auth seed: {} menus created", created);
        }
    }

    private void seedRoles() {
        for (RoleSeed seed : ROLES) {
            roles.findByRoleCode(seed.code()).orElseGet(() -> {
                SysRole entity = new SysRole();
                entity.setRoleCode(seed.code());
                entity.setRoleName(seed.name());
                entity.setRoleType("PLATFORM");
                entity.setStatus("ENABLED");
                entity.setRemark(seed.remark());
                return roles.save(entity);
            });
            if (rolePermissions.countByRoleCode(seed.code()) == 0) {
                for (String permCode : ROLE_PERMS.get(seed.code())) {
                    SysRolePermission link = new SysRolePermission();
                    link.setRoleCode(seed.code());
                    link.setPermCode(permCode);
                    rolePermissions.save(link);
                }
                log.info("auth seed: role {} granted {} permissions", seed.code(), ROLE_PERMS.get(seed.code()).size());
            }
        }
    }

    private void seedUsers() {
        for (UserSeed seed : USERS) {
            if (users.existsByUsername(seed.username())) {
                continue;
            }
            SysUser user = new SysUser();
            user.setUsername(seed.username());
            user.setRealName(seed.realName());
            user.setDept(seed.dept());
            user.setStatus("ACTIVE");
            user.setPasswordHash(passwordEncoder.encode(seed.password()));
            user.setPasswordUpdatedAt(LocalDateTime.now());
            user.setLoginCount(0);
            users.save(user);

            SysUserRole link = new SysUserRole();
            link.setUserId(user.getId());
            link.setRoleCode(seed.roleCode());
            userRoles.save(link);
            log.info("auth seed: user {} created with role {}", seed.username(), seed.roleCode());
        }
    }

    private record Perm(String code, String name, String type, String parent, int sort) {
    }

    private record MenuSeed(String code, String name, String path, String parent, String icon,
                            String perm, int sort) {
    }

    private record RoleSeed(String code, String name, String remark) {
    }

    private record UserSeed(String username, String realName, String dept, String password, String roleCode) {
    }
}
