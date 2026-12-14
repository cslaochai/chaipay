package com.chaipay.auth.seed;

import com.chaipay.auth.entity.SysMenu;
import com.chaipay.common.enums.Enums;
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
import java.util.Set;

/**
 * 运营台账号与权限铺底。权限点只补缺不改已有记录；菜单的文案/路径/图标/排序、
 * 内置角色的名称与说明、以及角色权限，都以本文件的清单为准对齐，改完重启即生效
 * （角色权限见 ROLE_PERMS，菜单见 alignMenu，角色见 alignRole）。
 * 三层账号：PLATFORM 平台内部 10 个岗位、MERCHANT 商户端 3 个岗位、AGENT 代理与服务商 2 个岗位，
 * 与 docs/02-铺底基础数据/03-运营台账号与权限.sql 同源，改清单两处一起改。
 * 登录名口径：三层一律取本人姓名全拼（admin 例外），商户端 3 个账号是 3 个不同的人，不用商户号派生。
 * 10001 平台管理员是系统管理岗：全量查看，另加用户与角色权限两处维护权，
 * 业务写动作（请款、跑批、审批、凭证轮换）仍归各业务岗位。
 * 登门与做事分开记：登录日志在「日志 · 登录日志」，写接口留痕在「日志 · 操作审计」。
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
                     new Perm("payment:operate", "交易操作（请款/撤销）", "BUTTON", "payment", 31),
            new Perm("payment:retry", "通道重试/换道", "BUTTON", "payment", 32),
            new Perm("refund:view", "退款查询", "MENU", "refund", 40),
            new Perm("refund:create", "发起退款", "BUTTON", "refund", 41),
            new Perm("anomaly:view", "异常交易", "MENU", "anomaly", 50),
            new Perm("anomaly:handle", "异常补单/冲正", "BUTTON", "anomaly", 51),
            new Perm("chaipay:view", "财付宝交易", "MENU", "chaipay", 60),
            new Perm("chaipay:operate", "财付宝下单/关单/退款", "BUTTON", "chaipay", 61),
            new Perm("merchant:view", "商户查询", "MENU", "merchant", 70),
            new Perm("merchant:create", "商户进件", "BUTTON", "merchant", 71),
            new Perm("merchant:edit", "商户状态与费率", "BUTTON", "merchant", 72),
            new Perm("merchant:rate:approve", "费率变更审核", "BUTTON", "merchant", 75),
            new Perm("merchant:review", "进件审核/补件", "BUTTON", "merchant", 73),
                     new Perm("merchant:freeze", "商户冻结/解冻", "BUTTON", "merchant", 74),
            new Perm("settlement:view", "清算与结算", "MENU", "settlement", 80),
            new Perm("settlement:run", "跑清算批", "BUTTON", "settlement", 81),
            new Perm("settlement:payout", "发起打款", "BUTTON", "settlement", 82),
                     new Perm("settlement:approve", "出款复核（第二签）", "BUTTON", "settlement", 83),
            new Perm("settlement:return", "银行退票与重划", "BUTTON", "settlement", 84),
            new Perm("account:view", "支付账户", "MENU", "account", 90),
            new Perm("account:operate", "开户/充值/提现", "BUTTON", "account", 91),
                     new Perm("account:freeze", "账户冻结/解冻", "BUTTON", "account", 92),
            new Perm("fx:view", "汇率与锁汇", "MENU", "fx", 100),
            new Perm("fx:quote", "发起锁汇报价", "BUTTON", "fx", 101),
            new Perm("fx:deal", "锁汇成交确认", "BUTTON", "fx", 102),
            new Perm("declaration:view", "涉外申报", "MENU", "declaration", 105),
            new Perm("declaration:submit", "申报报送与受理", "BUTTON", "declaration", 106),
            new Perm("recon:view", "对账查询", "MENU", "recon", 110),
            new Perm("recon:run", "跑对账", "BUTTON", "recon", 111),
            new Perm("recon:resolve", "差错处理", "BUTTON", "recon", 112),
            new Perm("recon:rule", "对账规则与文件模板", "BUTTON", "recon", 113),
            new Perm("fee:view", "计费中心", "MENU", "fee", 114),
            new Perm("fee:rule", "计费规则维护与补定价", "BUTTON", "fee", 115),
            new Perm("fee:bill", "生成商户账单", "BUTTON", "fee", 116),
            new Perm("accounting:view", "会计中心", "MENU", "accounting", 121),
            new Perm("accounting:post", "补凭证/记账", "BUTTON", "accounting", 122),
            new Perm("accounting:adjust", "提交调账申请", "BUTTON", "accounting", 123),
            new Perm("accounting:approve", "调账审批", "BUTTON", "accounting", 124),
            new Perm("ledger:view", "账本查询", "MENU", "ledger", 120),
            new Perm("risk:view", "风控事件", "MENU", "risk", 130),
            new Perm("risk:rule", "风控规则维护", "BUTTON", "risk", 131),
                     new Perm("risk:case", "案件处置", "BUTTON", "risk", 132),
            new Perm("risk:approve", "风控审批（解冻/放行）", "BUTTON", "risk", 133),
            new Perm("dispute:view", "拒付与争议", "MENU", "dispute", 140),
            new Perm("dispute:operate", "拒付举证/材料提交", "BUTTON", "dispute", 141),
            new Perm("dispute:handle", "拒付流程推进（调单/举证）", "BUTTON", "dispute", 143),
                     new Perm("dispute:arbitrate", "裁决与申诉", "BUTTON", "dispute", 142),
            new Perm("notify:view", "通知日志", "MENU", "notify", 150),
            new Perm("notify:retry", "通知重投", "BUTTON", "notify", 151),
            new Perm("channel:view", "通道与路由", "MENU", "channel", 160),
            new Perm("channel:edit", "通道状态与熔断", "BUTTON", "channel", 161),
            new Perm("channel:credential", "通道凭证轮换", "BUTTON", "channel", 162),
            new Perm("apm:view", "本地支付方式", "MENU", "apm", 165),
            new Perm("apm:operate", "PIX 收款与 SEPA 授权操作", "BUTTON", "apm", 166),
            new Perm("ticket:view", "客服工单", "MENU", "ticket", 180),
                     new Perm("ticket:handle", "工单处理", "BUTTON", "ticket", 181),
            new Perm("ticket:close", "工单归档", "BUTTON", "ticket", 182),
                     new Perm("audit:view", "审计日志", "MENU", "log", 190),
            new Perm("log:view", "日志", "MENU", "log", 185),
            new Perm("report:view", "报表中心", "MENU", "report", 230),
                     new Perm("report:export", "报表导出", "BUTTON", "report", 231),
            new Perm("system:user:view", "用户管理", "MENU", "system", 200),
            new Perm("system:user:edit", "用户维护", "BUTTON", "system", 201),
            new Perm("system:role:view", "角色权限", "MENU", "system", 210),
            new Perm("system:role:edit", "角色维护", "BUTTON", "system", 211),
            new Perm("system:param", "系统参数维护", "BUTTON", "system", 202),
                     new Perm("system:job", "调度任务维护", "BUTTON", "system", 203),
            new Perm("system:log:view", "登录日志", "MENU", "log", 186),
                     new Perm("mch:dashboard:view", "商户总览", "MENU", "mch", 10),
            new Perm("mch:trade:view", "交易查询", "MENU", "mch", 20),
                     new Perm("mch:refund:create", "发起退款", "BUTTON", "mch", 21),
            new Perm("mch:recon:view", "对账与账单", "MENU", "mch", 30),
                     new Perm("mch:bill:export", "账单下载", "BUTTON", "mch", 31),
            new Perm("mch:account:view", "结算账户", "MENU", "mch", 40),
                     new Perm("mch:user:manage", "子账号管理", "BUTTON", "mch", 50),
            new Perm("mch:dispute:view", "拒付与争议", "MENU", "mch", 60),
                     new Perm("mch:dispute:evidence", "拒付举证", "BUTTON", "mch", 61),
            new Perm("agent:merchant:view", "名下商户", "MENU", "agent", 10),
                     new Perm("agent:apply:review", "进件代审", "BUTTON", "agent", 11),
            new Perm("agent:commission:view", "分佣明细", "MENU", "agent", 20),
                     new Perm("agent:settle:view", "代理结算", "MENU", "agent", 30),
            new Perm("agent:user:manage", "子账号管理", "BUTTON", "agent", 40),
            // 菜单入口权限：只管「侧栏是否出现这一项」，与接口/按钮权限解耦。
            // 业务接口仍按 payment:view / settlement:view 这类数据权限收口，
            // 这样财务专员和资金复核可以共用同一批接口权限，却拿到两套不同的侧栏。
            new Perm("menu:trade", "交易查询入口", "MENU", "menu", 300),
            new Perm("menu:merchant", "商户档案入口", "MENU", "menu", 301),
            new Perm("menu:settlement", "清算台入口", "MENU", "menu", 302),
            new Perm("menu:settlement-reserve", "保证金入口", "MENU", "menu", 303),
            new Perm("menu:risk", "风控台入口", "MENU", "menu", 304),
            new Perm("menu:dispute", "拒付台入口", "MENU", "menu", 305),
            new Perm("menu:review-payout", "出款单据入口", "MENU", "menu", 306),
            new Perm("menu:review-reserve", "保证金释放入口", "MENU", "menu", 307),
            new Perm("menu:approve-rate", "费率审批入口", "MENU", "menu", 308),
            new Perm("menu:approve-dispute", "拒付裁决入口", "MENU", "menu", 309)
    );

    /**
     * 平台管理员（10001）的边界：全量查看 + 系统管理两处写权限。
     * 菜单级权限全开，另加报表导出，以及用户维护、角色维护这两个按钮权限；
     * 请款、退款、跑批、审批、冻结、凭证轮换等业务写动作一律不给，归各业务岗位。
     * 改这里就等于改 10001 的权限。
     */
    private static final List<String> ADMIN_PERMS = buildAdminPerms();

    private static List<String> buildAdminPerms() {
        List<String> codes = new java.util.ArrayList<>(PERMISSIONS.stream()
                .filter(p -> "MENU".equals(p.type()) || "report:export".equals(p.code()))
                .map(Perm::code)
                .toList());
        codes.add("system:user:edit");
        codes.add("system:role:edit");
        return List.copyOf(codes);
    }

    private static final List<MenuSeed> MENUS = List.of(
            new MenuSeed("G_OVERVIEW", "总览", "", null, "Odometer", null, 10),
            new MenuSeed("G_TRADE", "交易", "", null, "Tickets", null, 20),
            new MenuSeed("G_MERCHANT", "商户", "", null, "Shop", null, 30),
            new MenuSeed("G_AGENT", "代理服务", "", null, "Share", null, 35),
            new MenuSeed("G_FUND", "资金", "", null, "Money", null, 40),
            new MenuSeed("G_REVIEW", "复核中心", "", null, "Finished", null, 37),
            new MenuSeed("G_RECON", "核对", "", null, "DocumentChecked", null, 50),
            new MenuSeed("G_APPROVE", "审批中心", "", null, "Operation", null, 58),
            new MenuSeed("G_RISK", "风险与争议", "", null, "Aim", null, 60),
            new MenuSeed("G_REPORT", "报表", "", null, "DataLine", null, 65),
            new MenuSeed("G_ACCESS", "接入与配置", "", null, "Message", null, 70),
            new MenuSeed("G_SYSTEM", "系统管理", "", null, "Setting", null, 80),
            new MenuSeed("G_LOG", "日志", "", null, "Document", null, 90),
            new MenuSeed("dashboard", "运行总览", "/dashboard", "G_OVERVIEW", "Odometer", "dashboard:view", 10),
            new MenuSeed("flow-global", "全球跨境结算流向", "/flow/global", "G_OVERVIEW", "Connection", "flow:view", 20),
            new MenuSeed("flow-domestic", "国内支付流转", "/flow/domestic", "G_OVERVIEW", "MapLocation", "flow:view", 30),
            new MenuSeed("payments", "交易", "/payments", "G_TRADE", "Tickets", "menu:trade", 10),
            new MenuSeed("refunds", "退款管理", "/refunds", "G_TRADE", "RefreshLeft", "refund:view", 20),
            new MenuSeed("anomalies", "异常交易", "/anomalies", "G_TRADE", "WarningFilled", "anomaly:view", 30),
            new MenuSeed("chaipay", "财付宝交易", "/chaipay", "G_TRADE", "Wallet", "chaipay:view", 40),
            new MenuSeed("trace", "交易链路", "/trace", "G_TRADE", "Link", "menu:trade", 50),
            new MenuSeed("merchants", "商户管理", "/merchants", "G_MERCHANT", "Shop", "menu:merchant", 10),
            new MenuSeed("merchant-applies", "进件管理", "/merchants/applies", "G_MERCHANT", "DocumentAdd", "menu:merchant", 5),
            new MenuSeed("agent-merchants", "名下商户", "/agent/merchants", "G_AGENT", "Shop", "agent:merchant:view", 10),
            new MenuSeed("agent-commissions", "分佣明细", "/agent/commissions", "G_AGENT", "Coin", "agent:commission:view", 20),
            new MenuSeed("agent-settles", "代理结算", "/agent/settles", "G_AGENT", "Wallet", "agent:settle:view", 30),
            new MenuSeed("settlement", "清算与结算", "/settlement", "G_FUND", "Money", "menu:settlement", 10),
            new MenuSeed("settlement-reserve", "结算保证金", "/settlement/reserve", "G_FUND", "Lock", "menu:settlement-reserve", 15),
            new MenuSeed("fee", "计费中心", "/fee", "G_FUND", "Coin", "fee:view", 25),
            new MenuSeed("accounting", "会计中心", "/accounting", "G_FUND", "Notebook", "accounting:view", 26),
            new MenuSeed("accounts", "支付账户", "/accounts", "G_FUND", "Wallet", "account:view", 20),
            new MenuSeed("fx", "汇率与换汇", "/fx", "G_FUND", "Coin", "fx:view", 30),
            new MenuSeed("declarations", "涉外申报", "/declarations", "G_FUND", "Document", "declaration:view", 35),
            new MenuSeed("review-payouts", "出款单据", "/review/payouts", "G_REVIEW", "Money", "menu:review-payout", 10),
            new MenuSeed("review-reserve", "保证金释放", "/review/reserve", "G_REVIEW", "Lock", "menu:review-reserve", 20),
            new MenuSeed("recon", "对账", "/recon", "G_RECON", "DocumentChecked", "recon:view", 10),
            new MenuSeed("recon-rules", "对账规则", "/recon/rules", "G_RECON", "Setting", "recon:view", 12),
            new MenuSeed("recon-cases", "差错工单", "/recon/cases", "G_RECON", "ChatLineSquare", "recon:view", 14),
            new MenuSeed("ledger", "账本", "/ledger", "G_RECON", "Notebook", "ledger:view", 20),
            new MenuSeed("risk", "风控事件", "/risk", "G_RISK", "Aim", "menu:risk", 10),
            new MenuSeed("risk-rules", "风控规则", "/risk/rules", "G_RISK", "Operation", "menu:risk", 15),
            new MenuSeed("disputes", "拒付与争议", "/disputes", "G_RISK", "ChatDotSquare", "menu:dispute", 20),
            new MenuSeed("dispute-flow", "拒付流程", "/disputes/flow", "G_RISK", "Timer", "menu:dispute", 22),
            new MenuSeed("approve-rate", "费率审批", "/approvals/rate", "G_APPROVE", "Coin", "menu:approve-rate", 10),
            new MenuSeed("approve-disputes", "拒付裁决", "/approvals/disputes", "G_APPROVE", "ChatDotSquare", "menu:approve-dispute", 20),
            new MenuSeed("reports", "报表中心", "/reports", "G_REPORT", "DataLine", "report:view", 10),
            new MenuSeed("notify", "通知与日志", "/notify", "G_ACCESS", "Message", "notify:view", 10),
            new MenuSeed("channels", "通道与路由", "/channels", "G_ACCESS", "Connection", "channel:view", 20),
            new MenuSeed("apm", "本地支付方式", "/apm", "G_ACCESS", "CreditCard", "apm:view", 25),
            new MenuSeed("sandbox", "跨境联调台", "/sandbox", "G_ACCESS", "Promotion", "chaipay:operate", 15),
            new MenuSeed("tickets", "客服工单", "/tickets", "G_ACCESS", "ChatLineSquare", "ticket:view", 30),
            new MenuSeed("users", "用户管理", "/system/users", "G_SYSTEM", "User", "system:user:view", 10),
            new MenuSeed("roles", "角色权限", "/system/roles", "G_SYSTEM", "UserFilled", "system:role:view", 20),
            new MenuSeed("logs", "登录与审计", "/logs", "G_LOG", "DocumentChecked", "log:view", 10)
    );

    private static final Map<String, List<String>> ROLE_PERMS = new LinkedHashMap<>();

    /**
     * 已合并进其它页面的旧菜单：登录日志与操作审计并成「日志 · 登录与审计」一页两签，
     * 启动时把这两条旧菜单置为不可见，免得侧栏同时出现新旧两个入口。
     */
    private static final Set<String> RETIRED_MENUS = Set.of("login-logs", "audit-logs");

    static {
        // 10001 平台管理员：系统管理岗，全量查看 + 用户/角色维护，业务写动作全部收回给各业务岗位
        ROLE_PERMS.put("10001", ADMIN_PERMS);
        // 10002 运营专员：交易、商户、客服、通知；不含资金、对账、风控规则与系统配置
        ROLE_PERMS.put("10002", List.of(
                "dashboard:view", "flow:view", "payment:view", "payment:operate", "payment:retry",
                "refund:view", "refund:create", "anomaly:view", "anomaly:handle",
                "chaipay:view", "chaipay:operate", "merchant:view", "merchant:create",
                "merchant:edit", "merchant:freeze", "notify:view", "notify:retry",
                "ticket:view", "ticket:handle", "report:view", "report:export",
                "menu:trade", "menu:merchant"
        ));
        // 10003 财务专员：清算、出款、账户、锁汇、对账、账本；不碰进件、风控与通道
        ROLE_PERMS.put("10003", List.of(
                "dashboard:view", "flow:view", "payment:view", "refund:view", "merchant:view",
                "settlement:view", "settlement:run", "settlement:payout",
                "account:view", "account:operate", "fx:view", "fx:quote", "fx:deal",
                "declaration:view", "declaration:submit",
                "recon:view", "recon:run", "recon:resolve", "ledger:view",
                "recon:rule", "fee:view", "fee:rule", "fee:bill",
                "accounting:view", "accounting:post", "accounting:adjust",
                "report:view", "report:export",
                "menu:trade", "menu:merchant", "menu:settlement", "menu:settlement-reserve"
        ));
        // 10004 风控专员：规则、案件、拒付与异常处置；只看交易与商户档案，不碰资金。
        // 商户档案是只读的姓名、地区、MCC、风控等级——风控判断天然是「商户 × 交易 × 行为」三维，
        // 拿不到商户维度就只能看单笔，规则也无从按商户配。费率与结算仍归财务，这里给不到。
        ROLE_PERMS.put("10004", List.of(
                "dashboard:view", "payment:view", "payment:operate", "refund:view", "merchant:view",
                "anomaly:view", "anomaly:handle", "risk:view", "risk:rule",
                "risk:case", "dispute:view", "dispute:operate", "dispute:handle",
                "menu:trade", "menu:merchant", "menu:risk", "menu:dispute"
        ));
        // 10005 商户运营：进件审核、费率与冻结、客服；不看资金与对账
        ROLE_PERMS.put("10005", List.of(
                "dashboard:view", "payment:view", "merchant:view", "merchant:create",
                "merchant:edit", "merchant:review", "merchant:freeze", "merchant:rate:approve",
                "ticket:view", "ticket:handle", "notify:view",
                "menu:trade", "menu:merchant"
        ));
        // 10006 资金复核：复核中心的出款复核与保证金释放两个入口，只查不发起打款
        ROLE_PERMS.put("10006", List.of(
                "dashboard:view", "payment:view", "merchant:view", "settlement:view", "settlement:approve",
                "settlement:return", "account:view", "account:freeze",
                "recon:view", "recon:resolve", "ledger:view", "report:view", "report:export",
                "accounting:view", "accounting:approve", "fee:view",
                "menu:review-payout", "menu:review-reserve"
        ));
        // 10007 风控审批：审批中心只放两个真正可审的动作——费率变更、拒付裁决
        ROLE_PERMS.put("10007", List.of(
                "dashboard:view", "payment:view", "merchant:view", "merchant:rate:approve",
                "risk:view", "risk:rule", "risk:approve", "dispute:view",
                "dispute:arbitrate", "log:view", "audit:view",
                "menu:approve-rate", "menu:approve-dispute"
        ));
        // 10008 客服专员：查交易退款、处理工单、重投通知；无资金与配置
        ROLE_PERMS.put("10008", List.of(
                "dashboard:view", "payment:view", "refund:view", "refund:create",
                "merchant:view", "notify:view", "notify:retry",
                "ticket:view", "ticket:handle", "ticket:close",
                "menu:trade", "menu:merchant"
        ));
        // 10009 审计只读：全量查看与导出，一条写权限都不给
        ROLE_PERMS.put("10009", List.of(
                "dashboard:view", "flow:view", "payment:view", "refund:view",
                "anomaly:view", "chaipay:view", "merchant:view", "settlement:view",
                "account:view", "fx:view", "recon:view", "ledger:view",
                "fee:view", "accounting:view", "apm:view",
                "declaration:view",
                "risk:view", "dispute:view", "notify:view", "channel:view",
                "ticket:view", "report:view", "report:export", "log:view", "audit:view",
                "system:user:view", "system:role:view", "system:log:view",
                "menu:trade", "menu:merchant", "menu:settlement", "menu:settlement-reserve",
                "menu:risk", "menu:dispute"
        ));
        // 10010 系统运维：用户角色、通道凭证、日志审计；不碰任何业务资金
        ROLE_PERMS.put("10010", List.of(
                "dashboard:view", "notify:view", "notify:retry", "channel:view",
                "channel:edit", "channel:credential", "system:user:view", "system:user:edit",
                "apm:view", "apm:operate",
                "system:role:view", "system:role:edit", "system:param", "system:job",
                "system:log:view", "log:view", "audit:view"
        ));
        ROLE_PERMS.put("20001", List.of(
                "mch:dashboard:view", "mch:trade:view", "mch:refund:create", "mch:recon:view",
                "mch:bill:export", "mch:account:view", "mch:user:manage",
                "mch:dispute:view", "mch:dispute:evidence"
        ));
        ROLE_PERMS.put("20002", List.of(
                "mch:dashboard:view", "mch:trade:view", "mch:refund:create", "mch:recon:view",
                "mch:bill:export", "mch:account:view",
                "mch:dispute:view", "mch:dispute:evidence"
        ));
        ROLE_PERMS.put("20003", List.of(
                "mch:dashboard:view", "mch:trade:view", "mch:recon:view", "mch:bill:export",
                "mch:dispute:view"
        ));
        ROLE_PERMS.put("30001", List.of(
                "agent:merchant:view", "agent:apply:review", "agent:commission:view", "agent:settle:view",
                "agent:user:manage"
        ));
        ROLE_PERMS.put("30002", List.of(
                "agent:merchant:view", "agent:apply:review", "agent:commission:view"
        ));
    }

    private static final List<RoleSeed> ROLES = List.of(
            new RoleSeed("10001", "平台管理员", "PLATFORM", "全平台查看 + 系统管理：用户与角色权限可维护；请款、跑批、审批等业务写动作仍归各业务岗位"),
                         new RoleSeed("10002", "运营专员", "PLATFORM", "交易、商户、通知；不含资金出款与系统管理"),
            new RoleSeed("10003", "财务专员", "PLATFORM", "清算、发起出款、对账、账户与锁汇；出款需资金复核第二签"),
                         new RoleSeed("10004", "风控专员", "PLATFORM", "风控规则与案件处置、拒付举证、异常交易处置"),
            new RoleSeed("10005", "商户运营", "PLATFORM", "商户进件、资质审核、费率与冻结；只看交易，不碰资金"),
                         new RoleSeed("10006", "资金复核", "PLATFORM", "复核中心：出款复核、保证金释放；不发起打款，只复核"),
            new RoleSeed("10007", "风控审批", "PLATFORM", "审批中心：费率变更与拒付裁决；可查审计留痕"),
                         new RoleSeed("10008", "客服专员", "PLATFORM", "工单受理与归档、交易与退款查询、通知重投；无资金权限"),
            new RoleSeed("10009", "审计只读", "PLATFORM", "全量查看与导出，不能改任何数据，供内审与合规取证"),
                         new RoleSeed("10010", "系统运维", "PLATFORM", "用户角色、参数、调度、通道与凭证维护；不碰交易与资金"),
            new RoleSeed("20001", "商户管理员", "MERCHANT", "商户自助后台管理员：交易、退款、账单、结算户与子账号"),
                         new RoleSeed("20002", "商户财务", "MERCHANT", "商户侧对账与退款操作，可下载账单，不管子账号"),
            new RoleSeed("20003", "商户对账只读", "MERCHANT", "只查交易与对账结果、下载账单，不能退款"),
                         new RoleSeed("30001", "代理管理员", "AGENT", "代理/服务商后台：名下商户、进件代审、分佣与结算"),
            new RoleSeed("30002", "服务商 ISV", "AGENT", "只读名下商户与分佣，代审进件，不看结算金额")
    );

    private static final List<UserSeed> USERS = List.of(
            new UserSeed("admin", "平台管理员", "平台治理中心", "admin123", "10001", "PLATFORM", null),
                         new UserSeed("lichengyu", "李承宇", "交易运营部", "admin123", "10002", "PLATFORM", null),
            new UserSeed("suhang", "苏航", "商户运营部", "admin123", "10002", "PLATFORM", null),
                         new UserSeed("hejiashu", "何嘉树", "交易运营部", "admin123", "10002", "PLATFORM", null),
            new UserSeed("tangtang", "唐棠", "运营中心", "admin123", "10002", "PLATFORM", null),
                         new UserSeed("gaozhiqian", "高子谦", "交易运营部", "admin123", "10002", "PLATFORM", null),
            new UserSeed("wangjianjun", "王建军", "结算管理部", "admin123", "10003", "PLATFORM", null),
                         new UserSeed("zhaocen", "赵岑", "资金管理部", "admin123", "10003", "PLATFORM", null),
            new UserSeed("shenjianing", "沈佳宁", "账务核算部", "admin123", "10003", "PLATFORM", null),
                         new UserSeed("zhuliheng", "周立恒", "结算管理部", "admin123", "10003", "PLATFORM", null),
            new UserSeed("hanzhenyu", "韩振宇", "风控策略部", "admin123", "10004", "PLATFORM", null),
                         new UserSeed("qinlang", "秦朗", "争议处理部", "admin123", "10004", "PLATFORM", null),
            new UserSeed("guxiaofeng", "顾晓峰", "风控策略部", "admin123", "10004", "PLATFORM", null),
                         new UserSeed("linsiyuan", "林思远", "商户运营部", "admin123", "10005", "PLATFORM", null),
            new UserSeed("surui", "苏芮", "进件审核组", "admin123", "10005", "PLATFORM", null),
                         new UserSeed("haomingxuan", "郝明轩", "进件审核组", "admin123", "10005", "PLATFORM", null),
            new UserSeed("chengjingming", "程景明", "商户运营部", "admin123", "10005", "PLATFORM", null),
                         new UserSeed("gaowenbo", "高文博", "资金复核中心", "admin123", "10006", "PLATFORM", null),
            new UserSeed("jiangchuan", "蒋川", "资金复核中心", "admin123", "10006", "PLATFORM", null),
                         new UserSeed("lujingyi", "卢静宜", "资金复核中心", "admin123", "10006", "PLATFORM", null),
            new UserSeed("weichengze", "卫承泽", "风控策略部", "admin123", "10007", "PLATFORM", null),
                         new UserSeed("miaoqing", "苗青", "风控审批组", "admin123", "10007", "PLATFORM", null),
            new UserSeed("xuqinghe", "许清和", "客户服务部", "admin123", "10008", "PLATFORM", null),
                         new UserSeed("fanjing", "范婧", "客户服务部", "admin123", "10008", "PLATFORM", null),
            new UserSeed("zuoxiaoning", "左晓宁", "客户服务部", "admin123", "10008", "PLATFORM", null),
                         new UserSeed("jixiaodong", "纪晓东", "内审合规部", "admin123", "10009", "PLATFORM", null),
            new UserSeed("shaobin", "邵斌", "内审合规部", "admin123", "10009", "PLATFORM", null),
                         new UserSeed("qizeyu", "祁泽宇", "技术运维部", "admin123", "10010", "PLATFORM", null),
            new UserSeed("huangqifan", "黄启帆", "技术运维部", "admin123", "10010", "PLATFORM", null),
                         new UserSeed("chenjiayou", "陈嘉佑", "极光环球百货（美国）", "admin123", "20001", "MERCHANT", "MERUS0001"),
            new UserSeed("linwanting", "林婉婷", "极光环球百货（美国）", "admin123", "20002", "MERCHANT", "MERUS0001"),
                         new UserSeed("guomin", "郭敏", "极光环球百货（美国）", "admin123", "20003", "MERCHANT", "MERUS0001"),
            new UserSeed("huangzhiyuan", "黄志远", "海峡数码（新加坡）", "admin123", "20001", "MERCHANT", "MERSG0001"),
                         new UserSeed("zhouyuqing", "周雨晴", "海峡数码（新加坡）", "admin123", "20002", "MERCHANT", "MERSG0001"),
            new UserSeed("wuwei", "吴伟", "海峡数码（新加坡）", "admin123", "20003", "MERCHANT", "MERSG0001"),
                         new UserSeed("xuhaoran", "徐浩然", "长江出口贸易（中国）", "admin123", "20001", "MERCHANT", "MERCN0001"),
            new UserSeed("jiangnan", "姜楠", "长江出口贸易（中国）", "admin123", "20002", "MERCHANT", "MERCN0001"),
                         new UserSeed("shenzhiqiang", "沈志强", "长江出口贸易（中国）", "admin123", "20003", "MERCHANT", "MERCN0001"),
            new UserSeed("ouyanglin", "欧阳琳", "伦敦买手集合店（英国）", "admin123", "20001", "MERCHANT", "MERGB0001"),
                         new UserSeed("tanxue", "谭雪", "伦敦买手集合店（英国）", "admin123", "20002", "MERCHANT", "MERGB0001"),
            new UserSeed("dengzihao", "邓子豪", "伦敦买手集合店（英国）", "admin123", "20003", "MERCHANT", "MERGB0001"),
                         new UserSeed("luojiayi", "罗嘉怡", "维港跨境药房（中国香港）", "admin123", "20001", "MERCHANT", "MERHK0001"),
            new UserSeed("suqing", "苏晴", "维港跨境药房（中国香港）", "admin123", "20002", "MERCHANT", "MERHK0001"),
                         new UserSeed("hejunxi", "何俊熙", "维港跨境药房（中国香港）", "admin123", "20003", "MERCHANT", "MERHK0001"),
            new UserSeed("fangzhe", "方哲", "云启支付服务商", "admin123", "30001", "AGENT", "AG0001"),
                         new UserSeed("qinyalin", "秦雅琳", "星链科技", "admin123", "30001", "AGENT", "AG0002"),
            new UserSeed("dengyuhang", "邓宇航", "星链科技", "admin123", "30002", "AGENT", "AG0002")
    );

    /** 曾经写进姓名列的占位值（角色名与早前批次的姓名），启动时按当前清单纠正 */
    private static final java.util.Set<String> STALE_REAL_NAMES = java.util.Set.of(
            "管理员", "系统管理员", "运营专员", "财务专员", "风控专员", "陈默",
            "林泽宇", "赵一帆", "孙浩然", "周晓雯", "陈佳怡", "黄志强",
            "王雨晴", "吴静怡", "郑凯文", "何书颖", "徐博文", "马嘉欣", "罗欣怡"
    );

    /** 早前铺过、现已不在清单里的体验账号，启动时清掉，免得用户列表里留一堆假人 */
    private static final java.util.Set<String> OBSOLETE_USERNAMES = java.util.Set.of(
            "ops", "finance", "risk",
            "zhaoyifan", "sunhaoran", "chenjiayi", "huangzhiqiang", "wangyuqing",
            "zhengkaiwen", "heshuying", "majiaxin", "luoxinyi",
            // 按商户号派生的商户/代理账号
            "merus0001", "merus0001_fin", "merus0001_ro",
            "mersg0001", "mersg0001_fin", "mersg0001_ro",
            "mercn0001", "mercn0001_fin", "mercn0001_ro",
            "mergb0001", "mergb0001_fin", "mergb0001_ro",
            "merhk0001", "merhk0001_fin", "merhk0001_ro",
            "yunqi", "xinglian", "vlink",
            // 曾用过的两字姓名（部分又被新清单启用，清单里有的不删）
            "lixiang", "suxing", "hechuan", "tangtang", "gaoyuan",
            "wangkai", "zhaocen", "shenqing", "zhouhang",
            "hanzheng", "qinlang", "guqing",
            "linmo", "surui", "haoran", "chengxi",
            "gaoming", "jiangchuan", "lushan",
            "weining", "miaoqing",
            "xule", "fanjing", "zuoyi",
            "jiran", "shaobin",
            "qisi", "huangxu",
            // 第一版三字姓名（含陈曦/周洋等两字）
            "zhangyanbo", "chenxi", "guominzhi", "huangweiliang", "linjiayi", "zhouyang",
            "xuliqun", "jiangnan", "shenlei", "ouyangqing", "tanxue", "dengchaoran",
            "luojiaxin", "suqing", "hejunyan", "fangzhe", "qinhua", "dengyifan",
            // 全三字那一版里被换回两字的
            "suyihang", "tangyutong", "zhaomingyuan", "qinzhiwei", "sutingting",
            "jiangzekai", "miaoyuxin", "fanyawen", "shaojiaming", "guosiyuan",
            "wujiawei", "jiangyumeng", "tanxiaowen", "sumeiling", "fangqiming"
    );

    /**
     * 一键登录白名单，须与登录页 demoAccounts 清单完全一致：10 个平台岗位各有若干账号，
     * 换一个岗位登录就能看到不一样的侧栏，这是演示权限边界最直接的方式。
     * 末尾四个是 MERCHANT 主体账号，登进去是商户控制台，看不到任何运营台菜单。
     */
    public static final java.util.Set<String> DEMO_USERNAMES = java.util.Set.of(
            "admin",
            "lichengyu", "suhang", "hejiashu", "tangtang", "gaozhiqian",
            "wangjianjun", "zhaocen", "shenjianing", "zhuliheng",
            "hanzhenyu", "qinlang", "guxiaofeng",
            "linsiyuan", "surui", "haomingxuan", "chengjingming",
            "gaowenbo", "jiangchuan", "lujingyi",
            "weichengze", "miaoqing",
            "xuqinghe", "fanjing", "zuoxiaoning",
            "jixiaodong", "shaobin",
            "qizeyu", "huangqifan",
            // 商户控制台体验账号：一键登录后只看到商户侧菜单
            "chenjiayou", "huangzhiyuan", "linwanting", "guomin"
    );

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

    /**
     * 首次启动时初始化权限、角色、菜单与管理员账号。
     */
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
        int aligned = 0;
        for (Perm seed : PERMISSIONS) {
            SysPermission entity = existing.get(seed.code());
            if (entity == null) {
                entity = new SysPermission();
                entity.setPermCode(seed.code());
                entity.setPermName(seed.name());
                entity.setPermType(seed.type());
                entity.setParentCode(seed.parent());
                entity.setSortNo(seed.sort());
                permissions.save(entity);
                created++;
                continue;
            }
            if (alignPermission(entity, seed)) {
                permissions.save(entity);
                aligned++;
            }
        }
        if (created > 0) {
            log.info("auth seed: {} permissions created", created);
        }
        if (aligned > 0) {
            log.info("auth seed: {} permissions aligned to seed", aligned);
        }
    }

    /**
     * 权限点的名称与归属分组以清单为准：权限点只在角色授权页被引用，没有别的维护入口，
     * 所以这里可以放心对齐（如「审计日志」从 audit 组挪到日志组），不必手工改库。
     */
    private boolean alignPermission(SysPermission entity, Perm seed) {
        boolean changed = false;
        if (!seed.name().equals(entity.getPermName())) {
            entity.setPermName(seed.name());
            changed = true;
        }
        if (!seed.type().equals(entity.getPermType())) {
            entity.setPermType(seed.type());
            changed = true;
        }
        if (!java.util.Objects.equals(seed.parent(), entity.getParentCode())) {
            entity.setParentCode(seed.parent());
            changed = true;
        }
        if (seed.sort() != entity.getSortNo()) {
            entity.setSortNo(seed.sort());
            changed = true;
        }
        return changed;
    }

    private void seedMenus() {
        Map<String, SysMenu> existing = menus.findAllByOrderBySortNoAsc().stream()
                .collect(java.util.stream.Collectors.toMap(SysMenu::getMenuCode, m -> m, (a, b) -> a));
        int created = 0;
        int aligned = 0;
        retireMenus(existing);
        for (MenuSeed seed : MENUS) {
            SysMenu entity = existing.get(seed.code());
            if (entity == null) {
                entity = new SysMenu();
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
                continue;
            }
            if (alignMenu(entity, seed)) {
                menus.save(entity);
                aligned++;
            }
        }
        if (created > 0) {
            log.info("auth seed: {} menus created", created);
        }
        if (aligned > 0) {
            log.info("auth seed: {} menus aligned to seed", aligned);
        }
    }

    /**
     * 旧菜单下线：只把 visible 置 0，不删行，历史留痕与回滚都还在。
     */
    private void retireMenus(Map<String, SysMenu> existing) {
        for (String code : RETIRED_MENUS) {
            SysMenu menu = existing.get(code);
            if (menu == null || !menu.isVisible()) {
                continue;
            }
            menu.setVisible(false);
            menus.save(menu);
            log.info("auth seed: menu {} retired", code);
        }
    }

    /**
     * 菜单文案与层级以清单为准：改名（如「商户进件」→「进件管理」）、调排序、换图标后重启即生效，
     * 不必手工改库；visible 不在这里动，避免把运营手工隐藏的菜单又翻出来。
     */
    private boolean alignMenu(SysMenu entity, MenuSeed seed) {
        boolean changed = false;
        if (!seed.name().equals(entity.getMenuName())) {
            entity.setMenuName(seed.name());
            changed = true;
        }
        if (!seed.path().equals(entity.getPath())) {
            entity.setPath(seed.path());
            changed = true;
        }
        if (!java.util.Objects.equals(seed.parent(), entity.getParentCode())) {
            entity.setParentCode(seed.parent());
            changed = true;
        }
        if (!java.util.Objects.equals(seed.icon(), entity.getIcon())) {
            entity.setIcon(seed.icon());
            changed = true;
        }
        if (!java.util.Objects.equals(seed.perm(), entity.getPermCode())) {
            entity.setPermCode(seed.perm());
            changed = true;
        }
        if (seed.sort() != entity.getSortNo()) {
            entity.setSortNo(seed.sort());
            changed = true;
        }
        return changed;
    }

    private void seedRoles() {
        for (RoleSeed seed : ROLES) {
            SysRole role = roles.findByRoleCode(seed.code()).orElse(null);
            if (role == null) {
                role = new SysRole();
                role.setRoleCode(seed.code());
                role.setRoleName(seed.name());
                role.setRoleType(Enums.SubjectType.valueOf(seed.type()));
                role.setStatus(Enums.RoleStatus.ENABLED);
                role.setRemark(seed.remark());
                roles.save(role);
            } else if (alignRole(role, seed)) {
                roles.save(role);
                log.info("auth seed: role {} aligned to {} / {}", seed.code(), seed.name(), seed.remark());
            }
            syncRolePermissions(seed.code());
        }
    }

    /** 内置角色的名称与说明也以清单为准，岗位改叫法时老库跟着改；状态留给运营手工控制 */
    private boolean alignRole(SysRole role, RoleSeed seed) {
        boolean changed = false;
        if (!seed.name().equals(role.getRoleName())) {
            role.setRoleName(seed.name());
            changed = true;
        }
        if (!java.util.Objects.equals(seed.remark(), role.getRemark())) {
            role.setRemark(seed.remark());
            changed = true;
        }
        return changed;
    }

    /**
     * 角色权限以 ROLE_PERMS 清单为准：缺的补上、多的删掉。这样调整岗位边界后重启即生效，
     * 不必手工清库。代价是在角色页面手工改过的内置角色授权，下次启动会被清单覆盖。
     */
    private void syncRolePermissions(String roleCode) {
        List<String> expected = ROLE_PERMS.getOrDefault(roleCode, List.of());
        Set<String> current = rolePermissions.findByRoleCode(roleCode).stream()
                .map(SysRolePermission::getPermCode)
                .collect(java.util.stream.Collectors.toSet());
        if (current.size() == expected.size() && current.containsAll(expected)) {
            return;
        }
        rolePermissions.deleteByRoleCode(roleCode);
        // MyBatis-Plus 每条语句即时下发，DELETE 已经落库，重建时不会再撞 uk_sys_role_perm。
        for (String permCode : expected) {
            SysRolePermission link = new SysRolePermission();
            link.setRoleCode(roleCode);
            link.setPermCode(permCode);
            rolePermissions.save(link);
        }
        log.info("auth seed: role {} permissions aligned to {} codes", roleCode, expected.size());
    }

    private void seedUsers() {
        removeObsoleteUsers();
        for (UserSeed seed : USERS) {
            SysUser user = users.findByUsername(seed.username()).orElse(null);
            if (user == null) {
                user = new SysUser();
                user.setUsername(seed.username());
                user.setRealName(seed.realName());
                user.setDept(seed.dept());
                user.setSubjectType(Enums.SubjectType.valueOf(seed.subjectType()));
                user.setSubjectNo(seed.subjectNo());
                user.setStatus(Enums.UserStatus.ACTIVE);
                user.setPasswordHash(passwordEncoder.encode(seed.password()));
                user.setPasswordUpdatedAt(LocalDateTime.now());
                user.setLoginCount(0);
                users.save(user);
                log.info("auth seed: user {} created with role {}", seed.username(), seed.roleCode());
            } else if (syncExisting(user, seed)) {
                users.save(user);
            }
            ensureRoleLink(user.getId(), seed.username(), seed.roleCode());
        }
    }

    /**
     * 老库对齐：姓名字段还是占位值时，换成当前清单里的姓名与部门，并把口令归一到统一初始口令。
     * 只在需要改动时返回 true，避免每次启动都白写一遍。
     */
    private boolean syncExisting(SysUser user, UserSeed seed) {
        boolean changed = false;
        String realName = user.getRealName() == null ? "" : user.getRealName().trim();
        if (STALE_REAL_NAMES.contains(realName)) {
        user.setRealName(seed.realName());
        user.setPasswordHash(passwordEncoder.encode(seed.password()));
        user.setPasswordUpdatedAt(LocalDateTime.now());
            changed = true;
        log.info("auth seed: user {} corrected to {} and demo default password", seed.username(), seed.realName());
        }
        if (!seed.dept().equals(user.getDept())) {
            user.setDept(seed.dept());
            changed = true;
            log.info("auth seed: user {} dept aligned to {}", seed.username(), seed.dept());
        }
        if (!seed.subjectType().equals(user.getSubjectType().name())) {
            user.setSubjectType(Enums.SubjectType.valueOf(seed.subjectType()));
            user.setSubjectNo(seed.subjectNo());
            changed = true;
            log.info("auth seed: user {} subject set to {} {}", seed.username(), seed.subjectType(), seed.subjectNo());
        }
        return changed;
    }

    /** 早前批次铺过、现已不在清单里的体验账号：连同角色关联一起清掉 */
    private void removeObsoleteUsers() {
        for (String username : OBSOLETE_USERNAMES) {
            // 登录名可能被新一版清单重新用上（比如 tangtang 换回两字姓名），这种一律不删
            if (USERS.stream().anyMatch(seed -> seed.username().equals(username))) {
                continue;
            }
            users.findByUsername(username).ifPresent(user -> {
                userRoles.deleteByUserId(user.getId());
                users.deleteById(user.getId());
                log.info("auth seed: obsolete demo user {} removed", username);
            });
        }
    }

    /** 账号的角色以清单为准：多出来的角色关联清掉，缺的补上 */
    private void ensureRoleLink(Long userId, String username, String roleCode) {
        List<SysUserRole> links = userRoles.findByUserId(userId);
        List<SysUserRole> stale = links.stream()
                .filter(link -> !roleCode.equals(link.getRoleCode()))
                .toList();
        if (!stale.isEmpty()) {
            userRoles.deleteBatchIds(stale.stream().map(SysUserRole::getId).toList());
            log.info("auth seed: user {} dropped roles {}", username,
                     stale.stream().map(SysUserRole::getRoleCode).toList());
        }
        boolean linked = links.stream().anyMatch(link -> roleCode.equals(link.getRoleCode()));
        if (linked) {
            return;
        }
        SysUserRole link = new SysUserRole();
        link.setUserId(userId);
        link.setRoleCode(roleCode);
        userRoles.save(link);
        log.info("auth seed: user {} linked to role {}", username, roleCode);
    }

    private record Perm(String code, String name, String type, String parent, int sort) {
    }

    private record MenuSeed(String code, String name, String path, String parent, String icon,
                            String perm, int sort) {
    }

    private record RoleSeed(String code, String name, String type, String remark) {
    }

    private record UserSeed(String username, String realName, String dept, String password, String roleCode,
                            String subjectType, String subjectNo) {
    }
}


