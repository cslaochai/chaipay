package com.chaipay.portal;

import com.chaipay.auth.entity.SysUser;
import com.chaipay.auth.entity.SysUserRole;
import com.chaipay.auth.repository.SysUserRepository;
import com.chaipay.auth.repository.SysUserRoleRepository;
import com.chaipay.common.enums.Enums;
import com.chaipay.common.exception.BizException;
import com.chaipay.dispute.entity.Dispute;
import com.chaipay.dispute.repository.DisputeRepository;
import com.chaipay.dispute.service.DisputeService;
import com.chaipay.merchant.entity.Merchant;
import com.chaipay.merchant.entity.MerchantSettleAccount;
import com.chaipay.merchant.repository.MerchantRepository;
import com.chaipay.merchant.repository.MerchantSettleAccountRepository;
import com.chaipay.open.wallet.account.entity.PayAccount;
import com.chaipay.open.wallet.account.repository.PayAccountRepository;
import com.chaipay.outbox.OutboxEvent;
import com.chaipay.outbox.OutboxRepository;
import com.chaipay.payment.entity.PaymentIntent;
import com.chaipay.payment.entity.Refund;
import com.chaipay.payment.repository.PaymentIntentRepository;
import com.chaipay.payment.repository.RefundRepository;
import com.chaipay.payment.service.PaymentService;
import com.chaipay.payment.vo.PaymentDetailVO;
import com.chaipay.settlement.service.SettlementService;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 商户控制台的读模型。
 *
 * <p>口径按主流支付机构的商户后台来定，不另造一套：
 * <ul>
 *   <li>销售额看「已请款」的结算金额，和清算、账本用的是同一个数；</li>
 *   <li>资金分三段——待结算（账本科目 L-PAYABLE）、已打款（MERCHANT_PAYOUT 分录）、可用余额（支付账户），
 *       不合并成一个「总资产」，商户最常问的是「这笔钱什么时候到」；</li>
 *   <li>成功率只按终态单算，未完结的单不参与，避免把「还在授权」算成失败。</li>
 * </ul>
 *
 * <p>所有查询都以登录态里的商户号为条件，控制器不接收商户号参数。
 */
@Service
public class MchPortalService {

    /** 计入销售额的终态：已请款、部分退款、已退款。 */
    private static final Set<Enums.PaymentStatus> CAPTURED = Set.of(
            Enums.PaymentStatus.CAPTURED,
            Enums.PaymentStatus.PARTIALLY_REFUNDED,
            Enums.PaymentStatus.REFUNDED);

    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /** 商户端可选角色：编码与 sys_role 一致，商户管理员/财务/对账只读。 */
    private static final Map<String, String> MCH_ROLES = Map.of(
            "20001", "商户管理员",
            "20002", "商户财务",
            "20003", "商户对账只读");

    private final MerchantRepository merchants;
    private final PaymentIntentRepository intents;
    private final RefundRepository refunds;
    private final SettlementService settlementService;
    private final PayAccountRepository accounts;
    private final PaymentService paymentService;
    private final MerchantSettleAccountRepository settleCards;
    private final SysUserRepository users;
    private final SysUserRoleRepository userRoles;
    private final PasswordEncoder passwordEncoder;
    private final DisputeRepository disputes;
    private final DisputeService disputeService;
    private final OutboxRepository outbox;

    public MchPortalService(MerchantRepository merchants, PaymentIntentRepository intents,
                            RefundRepository refunds, SettlementService settlementService,
                            PayAccountRepository accounts, PaymentService paymentService,
                            MerchantSettleAccountRepository settleCards, SysUserRepository users,
                            SysUserRoleRepository userRoles, PasswordEncoder passwordEncoder,
                            DisputeRepository disputes, DisputeService disputeService,
                            OutboxRepository outbox) {
        this.merchants = merchants;
        this.intents = intents;
        this.refunds = refunds;
        this.settlementService = settlementService;
        this.accounts = accounts;
        this.paymentService = paymentService;
        this.settleCards = settleCards;
        this.users = users;
        this.userRoles = userRoles;
        this.passwordEncoder = passwordEncoder;
        this.disputes = disputes;
        this.disputeService = disputeService;
        this.outbox = outbox;
    }

    /**
     * 商户档案：主体信息 + 结算设置 + 账户，页面顶部与「账户与结算」共用。
     */
    public Profile profile(String merchantNo) {
        Merchant m = merchant(merchantNo);
        List<AccountView> accountViews = accounts
                .findByOwnerTypeAndOwnerIdOrderByCurrencyAsc("MERCHANT", merchantNo)
                .stream().map(AccountView::of).toList();
        return new Profile(m.getMerchantNo(), m.getName(), m.getCountry(), m.getSettlementCurrency(),
                m.getMcc(), m.getFeeRateBps(), m.getFixedFeeMinor(), m.getStatus().name(),
                m.getRiskLevel().name(), m.getReserveRateBps(), m.getReserveHoldDays(),
                m.getCreatedAt(), accountViews);
    }

    /**
     * 商户总览：今日经营 + 资金三段 + 成功率 + 近 14 天趋势 + 最近 5 笔。
     */
    public Overview overview(String merchantNo) {
        Merchant m = merchant(merchantNo);
        LocalDate today = LocalDate.now();
        LocalDateTime todayStart = today.atStartOfDay();
        LocalDateTime monthStart = today.withDayOfMonth(1).atStartOfDay();
        LocalDateTime trendStart = today.minusDays(13).atStartOfDay();
        LocalDateTime since = monthStart.isBefore(trendStart) ? monthStart : trendStart;

        List<PaymentIntent> captured = intents.findByMerchantNoCapturedSince(merchantNo, since);
        long todayAmount = 0;
        long todayCount = 0;
        long monthAmount = 0;
        long monthCount = 0;
        Map<String, long[]> byDay = new LinkedHashMap<>();
        for (int i = 13; i >= 0; i--) {
            byDay.put(today.minusDays(i).toString(), new long[2]);
        }
        for (PaymentIntent p : captured) {
            LocalDateTime at = p.getCapturedAt();
            if (at == null) {
                continue;
            }
            monthAmount += p.getSettleAmountMinor();
            monthCount++;
            if (!at.isBefore(todayStart)) {
                todayAmount += p.getSettleAmountMinor();
                todayCount++;
            }
            long[] slot = byDay.get(at.toLocalDate().toString());
            if (slot != null) {
                slot[0] += p.getSettleAmountMinor();
                slot[1]++;
            }
        }
        List<TrendPoint> trend = byDay.entrySet().stream()
                .map(e -> new TrendPoint(e.getKey(), e.getValue()[0], e.getValue()[1]))
                .toList();

        // 成功率：今日终态单里成功与失败的比值，未完结的不参与
        int success = 0;
        int failed = 0;
        for (PaymentIntent p : intents.findByMerchantNoCreatedSince(merchantNo, todayStart)) {
            if (CAPTURED.contains(p.getStatus())) {
                success++;
            } else if (p.getStatus() == Enums.PaymentStatus.FAILED) {
                failed++;
            }
        }
        double rate = success + failed == 0 ? 0d : (double) success / (success + failed);

        long refundAmount = 0;
        long refundCount = 0;
        Map<String, Object> refundSum = refunds.summarizeSince(merchantNo, todayStart);
        refundCount = ((Number) refundSum.get("cnt")).longValue();
        refundAmount = ((Number) refundSum.get("amount")).longValue();

        List<CurrencyAmount> payables = new ArrayList<>();
        for (SettlementService.PayableRow row : settlementService.payablesOf(merchantNo)) {
            payables.add(new CurrencyAmount(row.currency(), row.payableMinor()));
        }
        long pending = payables.stream()
                .filter(p -> p.currency().equals(m.getSettlementCurrency()))
                .mapToLong(CurrencyAmount::amountMinor).sum();

        long paidOut = settlementService.paidOutOf(merchantNo);

        List<PayAccount> own = accounts.findByOwnerTypeAndOwnerIdOrderByCurrencyAsc("MERCHANT", merchantNo);
        long available = own.stream()
                .filter(a -> a.getCurrency().equals(m.getSettlementCurrency()))
                .mapToLong(PayAccount::getAvailableMinor).sum();
        long frozen = own.stream()
                .filter(a -> a.getCurrency().equals(m.getSettlementCurrency()))
                .mapToLong(PayAccount::getFrozenMinor).sum();

        // 首页只给「收到钱」的单：授权中/失败会让商户误以为出错，明细去交易页看
        List<PaymentIntent> recent = intents.findByMerchantNoCreatedSince(merchantNo, today.minusDays(90).atStartOfDay())
                .stream().filter(p -> CAPTURED.contains(p.getStatus())).limit(5).toList();

        return new Overview(m.getMerchantNo(), m.getName(), m.getSettlementCurrency(), m.getStatus().name(),
                todayAmount, todayCount, refundAmount, refundCount,
                monthAmount, monthCount, pending, paidOut, available, frozen,
                rate, failed, payables, trend, recent);
    }

    /**
     * 到账播报：本商户窗口内已收款的交易，只给播报需要的字段。
     * 返回按请款时间升序（先收到的在前），商户中心轮询后只对没播报过的单提示「收款到账」。
     *
     * @param merchantNo 商户号
     * @param days 回看天数，1 表示今天
     * @param limit 最多返回条数
     */
    public List<ReceiptView> receipts(String merchantNo, int days, int limit) {
        LocalDateTime since = LocalDate.now().minusDays(Math.max(days, 1) - 1L).atStartOfDay();
        List<PaymentIntent> rows = new ArrayList<>(intents.findReceiptsSince(merchantNo, since, Math.max(limit, 1)));
        Collections.reverse(rows);
        return rows.stream().map(ReceiptView::of).toList();
    }

    /**
     * 交易分页：本商户窗口内按条件切页，不再遍历内存截断。
     *
     * @param merchantNo 商户号
     * @param status     状态，可空
     * @param keyword    单号关键字，可空
     * @param days       回看天数
     * @param pageNum    页码
     * @param pageSize   每页条数
     * @return 分页结果
     */
    public com.chaipay.common.base.PageResult<PaymentIntent> paymentsPage(String merchantNo, String status,
                                                                          String keyword, int days,
                                                                          int pageNum, int pageSize) {
        Enums.PaymentStatus wanted = null;
        if (status != null && !status.isBlank()) {
            try {
                wanted = Enums.PaymentStatus.valueOf(status);
            } catch (IllegalArgumentException ex) {
                throw new BizException(HttpStatus.BAD_REQUEST, "未知的交易状态：" + status);
            }
        }
        LocalDateTime since = LocalDate.now().minusDays(Math.max(days, 1)).atStartOfDay();
        int size = Math.max(1, Math.min(200, pageSize));
        int no = Math.max(1, pageNum);
        com.baomidou.mybatisplus.extension.plugins.pagination.Page<PaymentIntent> page =
                new com.baomidou.mybatisplus.extension.plugins.pagination.Page<>(no, size);
        return com.chaipay.common.base.PageResult.of(
                intents.searchPage(merchantNo, wanted, since, null, keyword, page));
    }

    /**
     * 交易列表：只返回本商户的单，支持状态、关键字与时间窗口过滤。
     */
    public List<PaymentIntent> payments(String merchantNo, String status, String keyword, int days, int limit) {
        LocalDateTime since = LocalDate.now().minusDays(Math.max(days, 1)).atStartOfDay();
        String key = keyword == null ? "" : keyword.trim().toUpperCase();
        Enums.PaymentStatus wanted = null;
        if (status != null && !status.isBlank()) {
            try {
                wanted = Enums.PaymentStatus.valueOf(status);
            } catch (IllegalArgumentException ex) {
                throw new BizException(HttpStatus.BAD_REQUEST, "未知的交易状态：" + status);
            }
        }
        List<PaymentIntent> result = new ArrayList<>();
        for (PaymentIntent p : intents.findByMerchantNoCreatedSince(merchantNo, since)) {
            if (wanted != null && p.getStatus() != wanted) {
                continue;
            }
            if (!key.isEmpty()
                    && !p.getIntentNo().toUpperCase().contains(key)
                    && !p.getOrderNo().toUpperCase().contains(key)) {
                continue;
            }
            result.add(p);
            if (result.size() >= limit) {
                break;
            }
        }
        return result;
    }

    /**
     * 交易详情：先验归属，再走运营台同一套聚合，避免商户端另造一份详情。
     */
    public PaymentDetailVO paymentDetail(String merchantNo, String intentNo) {
        PaymentIntent p = intents.findByIntentNo(intentNo)
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND, "交易不存在：" + intentNo));
        MchContext.requireOwn(p.getMerchantNo());
        return paymentService.detail(intentNo);
    }

    /**
     * 退款单列表。
     */
    public List<Refund> refunds(String merchantNo, int limit) {
        return refunds.findRecent(merchantNo, null, Math.max(1, limit));
    }

    /**
     * 结算单：批次 × 本商户的一份，字段与运营台结算页一致。
     */
    public List<SettlementService.StatementRow> statements(String merchantNo) {
        return settlementService.statements().stream()
                .filter(s -> merchantNo.equals(s.merchantNo()))
                .toList();
    }

    /**
     * 打款记录。
     */
    public List<SettlementService.PayoutRow> payouts(String merchantNo) {
        return settlementService.payouts().stream()
                .filter(p -> merchantNo.equals(p.merchantNo()))
                .sorted(Comparator.comparing(SettlementService.PayoutRow::createdAt,
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
    }

    /**
     * 账户列表：一个币种一个户。
     */
    public List<AccountView> accountViews(String merchantNo) {
        return accounts.findByOwnerTypeAndOwnerIdOrderByCurrencyAsc("MERCHANT", merchantNo)
                .stream().map(AccountView::of).toList();
    }

    /**
     * 结算卡列表：商户只看到脱敏后的卡号，历史卡保留。
     */
    public List<SettleCardView> settleCards(String merchantNo) {
        return settleCards.findByMerchantNoOrderByIdDesc(merchantNo).stream()
                .map(SettleCardView::of).toList();
    }

    /**
     * 商户提交结算卡变更：进「待审核」，平台运营核对后生效。
     *
     * <p>同一币种同时只允许一张在审的卡，避免运营看到一堆重复申请。
     */
    @Transactional
    public SettleCardView submitSettleCard(String merchantNo, SettleCardCmd cmd) {
        Merchant m = merchant(merchantNo);
        String currency = m.getSettlementCurrency();
        if (!settleCards.findByMerchantNoAndCurrencyAndStatusOrderByIdDesc(
                merchantNo, currency, Enums.SettleAccountStatus.PENDING).isEmpty()) {
            throw new BizException(HttpStatus.CONFLICT, "已有一张结算卡在审核中，请等待审核结果");
        }
        if (cmd.accountNo() == null || cmd.accountNo().trim().length() < 8) {
            throw new BizException(HttpStatus.BAD_REQUEST, "银行账号至少 8 位");
        }
        MerchantSettleAccount card = new MerchantSettleAccount();
        card.setMerchantNo(merchantNo);
        card.setCurrency(currency);
        card.setBankName(trimTo(cmd.bankName(), 80));
        card.setAccountName(trimTo(cmd.accountName(), 80));
        card.setAccountNo(cmd.accountNo().replaceAll("\\s", ""));
        card.setBankCountry(m.getCountry());
        card.setStatus(Enums.SettleAccountStatus.PENDING);
        card.setSubmittedBy(MchContext.current().getUsername());
        return SettleCardView.of(settleCards.save(card));
    }

    /**
     * 子账号列表：只看本商户的账号，平台账号不出现。
     */
    public List<MchUserView> users(String merchantNo) {
        List<SysUser> own = users.findBySubjectTypeAndSubjectNoOrderByCreatedAtAsc(
                Enums.SubjectType.MERCHANT, merchantNo);
        return own.stream().map(u -> {
            String roleCode = roleCodeOf(u.getId());
            return new MchUserView(u.getId(), u.getUsername(), u.getRealName(), roleCode,
                    MCH_ROLES.getOrDefault(roleCode, roleCode), u.getStatus().name(),
                    u.getLastLoginAt(), u.getCreatedAt());
        }).toList();
    }

    /**
     * 新增子账号：角色只能从三个商户角色里选，归属固定为当前商户。
     */
    @Transactional
    public MchUserView createUser(String merchantNo, MchUserCmd cmd) {
        if (cmd.username() == null || !cmd.username().trim().matches("[a-zA-Z0-9_]{4,40}")) {
            throw new BizException(HttpStatus.BAD_REQUEST, "登录名需为 4~40 位字母、数字或下划线");
        }
        if (cmd.password() == null || cmd.password().length() < 8) {
            throw new BizException(HttpStatus.BAD_REQUEST, "初始密码至少 8 位");
        }
        if (!MCH_ROLES.containsKey(cmd.roleCode())) {
            throw new BizException(HttpStatus.BAD_REQUEST, "角色只能是商户管理员、商户财务或商户对账只读");
        }
        String username = cmd.username().trim();
        if (users.existsByUsername(username)) {
            throw new BizException(HttpStatus.CONFLICT, "登录名已被占用：" + username);
        }
        Merchant m = merchant(merchantNo);
        SysUser user = new SysUser();
        user.setUsername(username);
        user.setRealName(trimTo(cmd.realName(), 40));
        user.setDept(m.getName());
        user.setSubjectType(Enums.SubjectType.MERCHANT);
        user.setSubjectNo(merchantNo);
        user.setStatus(Enums.UserStatus.ACTIVE);
        user.setPasswordHash(passwordEncoder.encode(cmd.password()));
        user.setPasswordUpdatedAt(LocalDateTime.now());
        users.save(user);

        SysUserRole link = new SysUserRole();
        link.setUserId(user.getId());
        link.setRoleCode(cmd.roleCode());
        userRoles.save(link);
        return new MchUserView(user.getId(), username, user.getRealName(), cmd.roleCode(),
                MCH_ROLES.get(cmd.roleCode()), user.getStatus().name(), null, user.getCreatedAt());
    }

    /**
     * 启用/停用子账号。不能停用自己，也不能停用同商户最后一个管理员。
     */
    @Transactional
    public void updateUserStatus(String merchantNo, Long userId, String status) {
        SysUser user = ownUser(merchantNo, userId);
        if (!"ACTIVE".equals(status) && !"DISABLED".equals(status)) {
            throw new BizException(HttpStatus.BAD_REQUEST, "账号状态只能是 ACTIVE 或 DISABLED");
        }
        if (user.getUsername().equals(MchContext.current().getUsername()) && !"ACTIVE".equals(status)) {
            throw new BizException(HttpStatus.BAD_REQUEST, "不能停用当前登录的账号");
        }
        if ("DISABLED".equals(status) && "20001".equals(roleCodeOf(userId))) {
            long admins = users.findBySubjectTypeAndSubjectNoOrderByCreatedAtAsc(
                            Enums.SubjectType.MERCHANT, merchantNo).stream()
                    .filter(u -> u.getStatus() == Enums.UserStatus.ACTIVE)
                    .filter(u -> "20001".equals(roleCodeOf(u.getId())))
                    .count();
            if (admins <= 1) {
                throw new BizException(HttpStatus.BAD_REQUEST, "至少保留一个可用的商户管理员");
            }
        }
        user.setStatus(Enums.UserStatus.valueOf(status));
        user.setUpdatedAt(LocalDateTime.now());
        users.save(user);
    }

    /**
     * 重置子账号密码。
     */
    @Transactional
    public void resetUserPassword(String merchantNo, Long userId, String password) {
        if (password == null || password.length() < 8) {
            throw new BizException(HttpStatus.BAD_REQUEST, "新密码至少 8 位");
        }
        SysUser user = ownUser(merchantNo, userId);
        user.setPasswordHash(passwordEncoder.encode(password));
        user.setPasswordUpdatedAt(LocalDateTime.now());
        user.setUpdatedAt(LocalDateTime.now());
        users.save(user);
    }

    /**
     * 开发者设置：应用号、密钥、回调地址。演示项目密钥明文返回。
     */
    public DeveloperView developer(String merchantNo) {
        Merchant m = merchant(merchantNo);
        return new DeveloperView(m.getAppId(), m.getApiSecret(), m.getWebhookUrl());
    }

    /**
     * 修改回调地址。空串表示清空，非空必须是 http/https。
     */
    @Transactional
    public DeveloperView updateWebhook(String merchantNo, String webhookUrl) {
        Merchant m = merchant(merchantNo);
        String url = webhookUrl == null ? "" : webhookUrl.trim();
        if (!url.isEmpty() && !url.matches("^https?://.+")) {
            throw new BizException(HttpStatus.BAD_REQUEST, "回调地址必须以 http:// 或 https:// 开头");
        }
        m.setWebhookUrl(url.length() > 300 ? url.substring(0, 300) : url);
        merchants.save(m);
        return new DeveloperView(m.getAppId(), m.getApiSecret(), m.getWebhookUrl());
    }

    /**
     * 重置 API 密钥：旧密钥立即失效，商户需要同步更新自己的服务端配置。
     */
    @Transactional
    public DeveloperView resetSecret(String merchantNo) {
        Merchant m = merchant(merchantNo);
        m.setApiSecret("sk_live_" + java.util.UUID.randomUUID().toString().replace("-", ""));
        merchants.save(m);
        return new DeveloperView(m.getAppId(), m.getApiSecret(), m.getWebhookUrl());
    }

    /**
     * 拒付案件：只返回本商户的，按新到旧。
     */
    public List<Dispute> disputes(String merchantNo) {
        return disputes.findByMerchantNoOrderByIdDesc(merchantNo);
    }

    /* ---------------- 结算设置 ---------------- */

    /**
     * 结算设置：周期、自动打款、起结金额。
     *
     * <p>Stripe 的 payout schedule、Adyen 的 payout speed 都在商户后台自助查看与申请，
     * 这里把它做成可改的三个字段：改完对下一周期生效，历史结算单不回改。
     */
    public SettlementSettings settlementSettings(String merchantNo) {
        Merchant m = merchant(merchantNo);
        return new SettlementSettings(m.getSettleCycle() == null ? "T1" : m.getSettleCycle(),
                Boolean.TRUE.equals(m.getAutoPayout()),
                m.getMinPayoutMinor(), m.getSettlementCurrency());
    }

    /**
     * 修改结算设置。周期只能取 T1 / T3 / WEEKLY；起结金额不能为负。
     */
    @Transactional
    public SettlementSettings updateSettlementSettings(String merchantNo, SettlementSettingsCmd cmd) {
        Merchant m = merchant(merchantNo);
        String cycle = cmd.settleCycle() == null ? m.getSettleCycle() : cmd.settleCycle().trim().toUpperCase();
        if (!Set.of("T1", "T3", "WEEKLY").contains(cycle)) {
            throw new BizException(HttpStatus.BAD_REQUEST, "结算周期只能是 T1 / T3 / WEEKLY");
        }
        if (cmd.minPayoutMinor() != null && cmd.minPayoutMinor() < 0) {
            throw new BizException(HttpStatus.BAD_REQUEST, "起结金额不能为负");
        }
        m.setSettleCycle(cycle);
        if (cmd.autoPayout() != null) {
            m.setAutoPayout(cmd.autoPayout());
        }
        if (cmd.minPayoutMinor() != null) {
            m.setMinPayoutMinor(cmd.minPayoutMinor());
        }
        merchants.save(m);
        return settlementSettings(merchantNo);
    }

    /* ---------------- 开发者：事件日志 ---------------- */

    /**
     * Webhook 投递记录：按事件报文里的商户号过滤，最近 30 条。
     *
     * <p>商户排查「钱到了、我的系统没收到通知」时，第一现场就是这张表：
     * 事件类型、关联单号、投递状态、重试次数、最近一次投递时间。
     */
    public List<WebhookEventView> webhookEvents(String merchantNo) {
        String needle = "\"merchantNo\":\"" + merchantNo + "\"";
        return outbox.findTop30ByPayloadContainingOrderByIdDesc(needle).stream()
                .map(WebhookEventView::of).toList();
    }

    /**
     * 重发一条事件：把状态改回待投递、重试次数清零，由外盒轮询器重新投一次。
     *
     * <p>只允许重发本商户的事件，避免越权重放别人的报文。
     */
    @Transactional
    public void resendEvent(String merchantNo, String eventId) {
        OutboxEvent event = outbox.findByEventId(eventId)
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND, "事件不存在：" + eventId));
        if (event.getPayload() == null || !event.getPayload().contains("\"merchantNo\":\"" + merchantNo + "\"")) {
            throw new BizException(HttpStatus.NOT_FOUND, "事件不存在：" + eventId);
        }
        event.setStatus(Enums.OutboxStatus.PENDING);
        event.setRetryCount(0);
        event.setSentAt(null);
        outbox.save(event);
    }

    /* ---------------- 报表导出 ---------------- */

    /**
     * 交易明细 CSV：与交易页同一份数据、同一套过滤条件，方便财务直接进 Excel 对账。
     */
    public String paymentsCsv(String merchantNo, String status, String keyword, int days) {
        List<PaymentIntent> list = payments(merchantNo, status, keyword, days, 5000);
        StringBuilder sb = new StringBuilder();
        sb.append("交易时间,平台单号,商户订单号,交易金额,币种,手续费,结算币种,结算金额,渠道,支付方式,状态\n");
        for (PaymentIntent p : list) {
            sb.append(csv(TS.format(p.getCreatedAt()))).append(',')
                    .append(csv(p.getIntentNo())).append(',')
                    .append(csv(p.getOrderNo())).append(',')
                    .append(major(p.getAmountMinor(), p.getCurrency())).append(',')
                    .append(csv(p.getCurrency())).append(',')
                    .append(major(p.getFeeMinor(), p.getCurrency())).append(',')
                    .append(csv(p.getSettleCurrency())).append(',')
                    .append(major(p.getSettleAmountMinor(), p.getSettleCurrency())).append(',')
                    .append(csv(p.getChannelCode())).append(',')
                    .append(csv(p.getPaymentMethod())).append(',')
                    .append(csv(p.getStatus() == null ? "" : p.getStatus().name())).append('\n');
        }
        return sb.toString();
    }

    /** CSV 字段转义：含逗号、引号、换行时整体加引号，内部引号翻倍。 */
    private String csv(String value) {
        String text = value == null ? "" : value;
        if (text.contains(",") || text.contains("\"") || text.contains("\n")) {
            return '"' + text.replace("\"", "\"\"") + '"';
        }
        return text;
    }

    /** 最小单位转主单位，零小数币种（JPY/KRW/VND 等）不补 .00。 */
    private String major(long minor, String currency) {
        int scale = zeroDecimal(currency) ? 0 : 2;
        return java.math.BigDecimal.valueOf(minor)
                .movePointLeft(scale)
                .setScale(scale, java.math.RoundingMode.HALF_UP)
                .toPlainString();
    }

    private boolean zeroDecimal(String currency) {
        return currency != null && Set.of("JPY", "KRW", "VND", "IDR", "CLP", "PYG", "ISK").contains(currency);
    }

    /**
     * 商户提交拒付举证。
     */
    @Transactional
    public Dispute submitEvidence(String merchantNo, String disputeNo, String note) {
        Dispute d = ownDispute(merchantNo, disputeNo);
        if (d.getStatus() != Enums.DisputeStatus.CHARGEBACK_OPENED) {
            throw new BizException(HttpStatus.CONFLICT, "当前案件状态不能举证：" + d.getStatus());
        }
        return disputeService.submitEvidence(disputeNo, note);
    }

    /**
     * 商户接受拒付，放弃申诉。
     */
    @Transactional
    public Dispute acceptDispute(String merchantNo, String disputeNo) {
        Dispute d = ownDispute(merchantNo, disputeNo);
        if (d.getStatus() != Enums.DisputeStatus.CHARGEBACK_OPENED
                && d.getStatus() != Enums.DisputeStatus.EVIDENCE_SUBMITTED) {
            throw new BizException(HttpStatus.CONFLICT, "当前案件状态不能接受拒付：" + d.getStatus());
        }
        return disputeService.accept(disputeNo);
    }

    /** 取本商户的账号，别人的一律 404，不暴露存在性。 */
    private SysUser ownUser(String merchantNo, Long userId) {
        return users.findById(userId)
                .filter(u -> u.getSubjectType() == Enums.SubjectType.MERCHANT
                        && merchantNo.equals(u.getSubjectNo()))
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND, "账号不存在：" + userId));
    }

    /** 取本商户的拒付案件。 */
    private Dispute ownDispute(String merchantNo, String disputeNo) {
        Dispute d = disputes.findByDisputeNo(disputeNo)
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND, "拒付案件不存在：" + disputeNo));
        MchContext.requireOwn(d.getMerchantNo());
        return d;
    }

    /** 账号的主角色编码。 */
    private String roleCodeOf(Long userId) {
        return userRoles.findByUserId(userId).stream()
                .map(SysUserRole::getRoleCode).findFirst().orElse("");
    }

    /** 字符串截断，避免超长入库报错。 */
    private String trimTo(String value, int max) {
        String text = value == null ? "" : value.trim();
        if (text.isEmpty()) {
            throw new BizException(HttpStatus.BAD_REQUEST, "必填项不能为空");
        }
        return text.length() > max ? text.substring(0, max) : text;
    }

    /**
     * 运营视角的商户账户汇总：资金、结算卡、子账号，一屏看完，用于商户详情抽屉。
     */
    public PlatformAccountView platformAccount(String merchantNo) {
        Merchant m = merchant(merchantNo);
        long pending = settlementService.payablesOf(merchantNo).stream()
                .filter(p -> p.currency().equals(m.getSettlementCurrency()))
                .mapToLong(SettlementService.PayableRow::payableMinor).sum();
        long paidOut = settlementService.paidOutOf(merchantNo);
        return new PlatformAccountView(m.getMerchantNo(), m.getName(), m.getSettlementCurrency(),
                m.getStatus().name(), m.getFeeRateBps(),
                pending, paidOut,
                accountViews(merchantNo), settleCards(merchantNo),
                users.findBySubjectTypeAndSubjectNoOrderByCreatedAtAsc(
                        Enums.SubjectType.MERCHANT, merchantNo).size(),
                m.getAppId(), m.getWebhookUrl());
    }

    /**
     * 平台审核结算卡：通过即停用同币种旧卡，驳回则记录原因。
     */
    @Transactional
    public SettleCardView reviewSettleCard(String merchantNo, Long cardId, boolean approve,
                                           String note, String reviewer) {
        MerchantSettleAccount card = settleCards.findById(cardId)
                .filter(c -> merchantNo.equals(c.getMerchantNo()))
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND, "结算卡不存在：" + cardId));
        if (card.getStatus() != Enums.SettleAccountStatus.PENDING) {
            throw new BizException(HttpStatus.CONFLICT, "只有待审核的结算卡可以审核");
        }
        if (approve) {
            for (MerchantSettleAccount old : settleCards.findByMerchantNoAndCurrencyAndStatusOrderByIdDesc(
                    merchantNo, card.getCurrency(), Enums.SettleAccountStatus.ACTIVE)) {
                old.setStatus(Enums.SettleAccountStatus.DISABLED);
                old.setUpdatedAt(LocalDateTime.now());
                settleCards.save(old);
            }
            card.setStatus(Enums.SettleAccountStatus.ACTIVE);
        } else {
            card.setStatus(Enums.SettleAccountStatus.REJECTED);
        }
        card.setReviewNote(note == null || note.isBlank() ? (approve ? "审核通过" : "审核驳回") : note);
        card.setReviewedBy(reviewer);
        card.setReviewedAt(LocalDateTime.now());
        card.setUpdatedAt(LocalDateTime.now());
        return SettleCardView.of(settleCards.save(card));
    }

    /**
     * 交易账单 CSV，按自然月导出。
     *
     * <p>列口径对齐主流商户后台：交易时间、商户订单号、平台单号、交易金额、结算金额、手续费、状态。
     * 文件带 UTF-8 BOM，Excel 直接双击不乱码。
     */
    public byte[] tradeBill(String merchantNo, String month) {
        YearMonth ym;
        try {
            ym = YearMonth.parse(month);
        } catch (Exception ex) {
            throw new BizException(HttpStatus.BAD_REQUEST, "账单月份格式应为 yyyy-MM");
        }
        LocalDateTime start = ym.atDay(1).atStartOfDay();
        LocalDateTime end = ym.plusMonths(1).atDay(1).atStartOfDay();

        StringBuilder csv = new StringBuilder();
        csv.append("交易时间,商户订单号,平台单号,交易金额,币种,结算金额,结算币种,手续费,状态,支付方式,渠道,国家\n");
        int rows = 0;
        for (PaymentIntent p : intents.findByMerchantNoCreatedSince(merchantNo, start)) {
            if (p.getCreatedAt() == null || !p.getCreatedAt().isBefore(end)) {
                continue;
            }
            csv.append(cell(p.getCreatedAt().format(TS))).append(',')
                    .append(cell(p.getOrderNo())).append(',')
                    .append(cell(p.getIntentNo())).append(',')
                    .append(minor(p.getAmountMinor())).append(',')
                    .append(cell(p.getCurrency())).append(',')
                    .append(minor(p.getSettleAmountMinor())).append(',')
                    .append(cell(p.getSettleCurrency())).append(',')
                    .append(minor(p.getFeeMinor())).append(',')
                    .append(cell(p.getStatus().name())).append(',')
                    .append(cell(p.getPaymentMethod())).append(',')
                    .append(cell(p.getChannelCode())).append(',')
                    .append(cell(p.getCountry())).append('\n');
            if (++rows >= 20000) {
                break;
            }
        }
        byte[] body = csv.toString().getBytes(StandardCharsets.UTF_8);
        byte[] withBom = new byte[body.length + 3];
        withBom[0] = (byte) 0xEF;
        withBom[1] = (byte) 0xBB;
        withBom[2] = (byte) 0xBF;
        System.arraycopy(body, 0, withBom, 3, body.length);
        return withBom;
    }

    /**
     * 取商户档案，不存在直接 404。
     */
    private Merchant merchant(String merchantNo) {
        return merchants.findByMerchantNo(merchantNo)
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND, "商户不存在：" + merchantNo));
    }

    /** 金额按分转成两位小数，账单里不带千分位，方便再次导入。 */
    private String minor(long value) {
        return String.format("%.2f", value / 100.0);
    }

    /** CSV 单元格：含逗号或引号时用双引号包起来，并把内部引号翻倍。 */
    private String cell(String value) {
        if (value == null) {
            return "";
        }
        if (value.contains(",") || value.contains("\"") || value.contains("\n")) {
            return "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }

    /** 商户档案视图。 */
    public record Profile(String merchantNo, String name, String country, String settlementCurrency,
                          String mcc, int feeRateBps, long fixedFeeMinor, String status,
                          String riskLevel, int reserveRateBps, int reserveHoldDays,
                          LocalDateTime createdAt, List<AccountView> accounts) {
    }

    /** 总览视图。 */
    public record Overview(String merchantNo, String merchantName, String currency, String status,
                           long todayAmountMinor, long todayCount,
                           long todayRefundMinor, long todayRefundCount,
                           long monthAmountMinor, long monthCount,
                           long pendingSettleMinor, long paidOutMinor,
                           long availableMinor, long frozenMinor,
                           double successRate, long todayFailedCount,
                           List<CurrencyAmount> payables, List<TrendPoint> trend,
                           List<PaymentIntent> recent) {
    }

    /** 币种金额。 */
    public record CurrencyAmount(String currency, long amountMinor) {
    }

    /** 到账播报视图：一笔已收款交易的最小口径，够念出「收款到账 XX 币种」。 */
    public record ReceiptView(String intentNo, String orderNo, long amountMinor, String currency,
                              String settleCurrency, long settleAmountMinor, LocalDateTime capturedAt) {
        static ReceiptView of(PaymentIntent p) {
            return new ReceiptView(p.getIntentNo(), p.getOrderNo(), p.getAmountMinor(), p.getCurrency(),
                    p.getSettleCurrency(), p.getSettleAmountMinor(), p.getCapturedAt());
        }
    }

    /** 趋势点：日期、金额、笔数。 */
    public record TrendPoint(String date, long amountMinor, long count) {
    }

    /** 支付账户视图。 */
    public record AccountView(String accountNo, String currency, long availableMinor,
                              long frozenMinor, String status) {
        static AccountView of(PayAccount a) {
            return new AccountView(a.getAccountNo(), a.getCurrency(), a.getAvailableMinor(),
                    a.getFrozenMinor(), a.getStatus().name());
        }
    }

    /** 结算卡视图：卡号只出后四位。 */
    public record SettleCardView(Long id, String currency, String bankName, String accountName,
                                 String accountNoMasked, String bankCountry, String status,
                                 String reviewNote, LocalDateTime createdAt, LocalDateTime reviewedAt) {
        static SettleCardView of(MerchantSettleAccount card) {
            return new SettleCardView(card.getId(), card.getCurrency(), card.getBankName(),
                    card.getAccountName(), card.maskedAccountNo(), card.getBankCountry(),
                    card.getStatus().name(), card.getReviewNote(), card.getCreatedAt(),
                    card.getReviewedAt());
        }
    }

    /** 结算卡提交入参。 */
    public record SettleCardCmd(String bankName, String accountName, String accountNo) {
    }

    /** 商户子账号视图。 */
    public record MchUserView(Long id, String username, String realName, String roleCode,
                              String roleName, String status, LocalDateTime lastLoginAt,
                              LocalDateTime createdAt) {
    }

    /** 子账号新增入参。 */
    public record MchUserCmd(String username, String realName, String roleCode, String password) {
    }

    /** 开发者设置视图。 */
    public record DeveloperView(String appId, String apiSecret, String webhookUrl) {
    }

    /** 结算设置视图。 */
    public record SettlementSettings(String settleCycle, boolean autoPayout,
                                     long minPayoutMinor, String currency) {
    }

    /** 结算设置入参：三个字段都可以只传一个。 */
    public record SettlementSettingsCmd(String settleCycle, Boolean autoPayout, Long minPayoutMinor) {
    }

    /** Webhook 投递记录视图。 */
    public record WebhookEventView(String eventId, String eventType, String refNo, String status,
                                   int retryCount, LocalDateTime createdAt, LocalDateTime sentAt) {
        static WebhookEventView of(OutboxEvent e) {
            return new WebhookEventView(e.getEventId(), e.getEventType(), e.getRefNo(),
                    e.getStatus().name(), e.getRetryCount(), e.getCreatedAt(), e.getSentAt());
        }
    }

    /** 运营视角的商户账户汇总。 */
    public record PlatformAccountView(String merchantNo, String merchantName, String currency,
                                      String status, int feeRateBps, long pendingSettleMinor,
                                      long paidOutMinor, List<AccountView> accounts,
                                      List<SettleCardView> settleCards, int userCount,
                                      String appId, String webhookUrl) {
    }
}