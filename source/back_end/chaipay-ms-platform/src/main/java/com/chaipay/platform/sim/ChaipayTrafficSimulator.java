package com.chaipay.platform.sim;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 仿真节拍器：让运营台的每个页面都有正在发生的数据。
 *
 * <p>交易流水由外部仿真（simlab 收单流量 / 开放网关）持续打进来，这里不再造支付单，
 * 只负责周边那些「必须有人干活才会产生」的单据：退款、拒付、进件、费率变更、
 * 保证金暂扣与释放审批、客服工单、风控事件、代理分佣与结算。
 *
 * <p>启动时先回补一段历史（只在对应表为空时做，幂等），此后每 10 秒推进一拍。
 * 顺带做一件真实网关一定会做的事：把挂超 30 分钟还在 AUTHORIZING 的单自动关掉，
 * 否则异常池会被几万笔「僵尸授权」淹没，运营根本没法用。
 *
 * <p>生产演示用，置 chaipay.sim.enabled=false 即整套停掉。
 */
@Component
public class ChaipayTrafficSimulator {

    private static final Logger log = LoggerFactory.getLogger(ChaipayTrafficSimulator.class);

    private static final DateTimeFormatter NO_TS = DateTimeFormatter.ofPattern("yyMMddHHmmss");

    private static final String[] CITIES = {"长沙", "深圳", "上海", "杭州", "广州", "成都", "厦门", "苏州", "武汉", "南京"};

    private static final String[] BRANDS = {"云启", "星河", "远洋", "恒晟", "米格", "青禾", "联创", "天工", "海拓", "亦禾",
            "南屿", "一格", "光年", "沐光", "山海", "兰亭", "清和", "极光", "临溪", "空谷"};

    private static final String[] SUFFIXES = {"科技有限公司", "电子商务有限公司", "贸易有限公司", "供应链管理有限公司", "网络科技有限公司"};

    private static final String[] CONTACTS = {"陈默", "林知远", "周予安", "赵屿", "沈听澜", "许清和", "顾南声", "苏晚",
            "程屿川", "叶澄", "陆知夏", "方圆", "何一诺", "郑书禾"};

    private static final String[] TICKET_TITLES = {
            "结算款未到账，商户催问", "退款已扣款但渠道未回执", "进件审核超过 3 个工作日",
            "费率调整后账单金额对不上", "拒付举证材料上传失败", "账户被风控拦截，申请复核",
            "批量付款失败，提示银行退票", "对账单缺少昨日交易"
    };

    private static final String[] RISK_REASONS = {
            "同卡多商户短时高频", "设备指纹异常", "单笔金额远超历史均值", "IP 与注册地不符",
            "触发黑名单商户关联", "夜间交易占比异常", "退款率突增", "多地登录下单"
    };

    private static final String[] DISPUTE_CODES = {"4855", "4863", "4837", "4840", "4859", "4900"};

    private final JdbcTemplate jdbc;

    private final Random random = new Random();

    private final AtomicBoolean busy = new AtomicBoolean();

    private long seq;

    @Value("${chaipay.sim.enabled:true}")
    private boolean enabled;

    public ChaipayTrafficSimulator(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** 启动后异步回补，不占用启动时间。 */
    @EventListener(ApplicationReadyEvent.class)
    public void bootstrap() {
        if (!enabled) {
            return;
        }
        Thread thread = new Thread(() -> {
            try {
                backfill();
            } catch (Exception e) {
                log.warn("仿真数据回补失败：{}", e.toString());
            }
        }, "chaipay-sim-bootstrap");
        thread.setDaemon(true);
        thread.start();
    }

    /** 每 10 秒一拍。 */
    @Scheduled(initialDelay = 25_000, fixedDelay = 10_000)
    public void tick() {
        if (!enabled || !busy.compareAndSet(false, true)) {
            return;
        }
        try {
            closeStaleAuthorizing();
            tickPayments(30);
            tickRefunds(2);
            tickDisputes();
            tickApplies();
            tickRateChanges();
            tickHolds();
            tickTickets();
            tickRiskEvents(4);
            tickCommissions(6);
            tickSettles();
        } catch (Exception e) {
            log.warn("仿真节拍异常：{}", e.toString());
        } finally {
            busy.set(false);
        }
    }

    /* ------------------------------------------------------------ 回补 */

    private void backfill() {
        // 先把历史空窗的流水补上，后面退款、拒付、对账都依赖这几天的单
        backfillPayments(20_000, 8);
        int refunds = count("refund");
        if (refunds == 0) {
            backfillRefunds(3000);
        }
        if (count("dispute") < 100) {
            backfillDisputes(260);
        }
        if (count("merchant_apply") == 0) {
            backfillApplies(360);
        }
        if (count("merchant_rate_change") < 50) {
            backfillRateChanges(90);
        }
        if (count("settlement_hold") < 30) {
            backfillHolds(48);
        }
        if (count("approval_ticket") < 40) {
            backfillApprovalTickets(60);
        }
        if (count("support_ticket") == 0) {
            backfillTickets(70);
        }
        if (count("risk_event") < 2000) {
            backfillRiskEvents(1500);
        }
        if (count("agent_merchant_rel") < 200) {
            backfillAgentRels(1200);
        }
        if (count("agent_commission") < 500) {
            backfillCommissions(4000);
        }
        if (count("agent_settle") < 10) {
            backfillSettles(24);
        }
        log.info("仿真数据回补完成：退款 {} 笔、拒付 {} 笔、进件 {} 张、工单 {} 张、代理绑定 {} 户",
                count("refund"), count("dispute"), count("merchant_apply"),
                count("support_ticket"), count("agent_merchant_rel"));
    }

    /**
     * 补齐历史交易流水。
     *
     * <p>simlab 只从它启动那一刻开始打流量，前面几天是空窗：交易菜单点「最近 7 天」能看到断档、
     * 日对账单某天直接 0 笔。这里按天检查，缺的那天补到目标笔数，已经有了就跳过，重复启动不会叠加。
     */
    private void backfillPayments(int perDay, int days) {
        List<Map<String, Object>> merchants = jdbc.queryForList(
                "SELECT merchant_no, name, settlement_currency FROM merchant WHERE status = 'ACTIVE' "
                        + "ORDER BY RAND() LIMIT 3000");
        if (merchants.isEmpty()) {
            return;
        }
        String[] channels = {"CH_STRIPE", "CH_ADYEN", "CH_CHAIPAY", "CH_US_CARD", "CH_HK_CARD", "CH_SG_CARD"};
        for (int d = 1; d <= days; d++) {
            LocalDate day = LocalDate.now().minusDays(d);
            Integer exist = jdbc.queryForObject("SELECT COUNT(*) FROM payment_intent "
                            + "WHERE created_at >= ? AND created_at < ?", Integer.class,
                    Timestamp.valueOf(day.atStartOfDay()), Timestamp.valueOf(day.plusDays(1).atStartOfDay()));
            int have = exist == null ? 0 : exist;
            if (have >= perDay) {
                continue;
            }
            int need = perDay - have;
            List<Object[]> rows = new ArrayList<>(need);
            for (int i = 0; i < need; i++) {
                int hour = random.nextInt(100) < 80 ? 9 + random.nextInt(13) : random.nextInt(24);
                LocalDateTime at = day.atTime(hour, random.nextInt(60), random.nextInt(60));
                rows.add(paymentRow(merchants.get(random.nextInt(merchants.size())), at, channels));
                if (rows.size() % 2000 == 0) {
                    flushPayments(rows);
                }
            }
            flushPayments(rows);
            log.info("仿真数据回补：{} 交易流水补到 {} 笔", day, perDay);
        }
    }

    /**
     * 当日实时流水。simlab 停掉的时候运营台不能一条新单都没有，
     * 节拍器每拍补一小批，按秒均摊大约是日均二十几万笔的量级。
     */
    private void tickPayments(int n) {
        List<Map<String, Object>> merchants = jdbc.queryForList(
                "SELECT merchant_no, name, settlement_currency FROM merchant WHERE status = 'ACTIVE' "
                        + "ORDER BY RAND() LIMIT 200");
        if (merchants.isEmpty()) {
            return;
        }
        String[] channels = {"CH_STRIPE", "CH_ADYEN", "CH_CHAIPAY", "CH_US_CARD", "CH_HK_CARD", "CH_SG_CARD"};
        List<Object[]> rows = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            rows.add(paymentRow(merchants.get(random.nextInt(merchants.size())), LocalDateTime.now(), channels));
        }
        flushPayments(rows);
    }

    private Object[] paymentRow(Map<String, Object> m, LocalDateTime at, String[] channels) {
        String currency = str(m, "settlement_currency");
        if (currency == null) {
            currency = "CNY";
        }
        long amount = 500 + random.nextInt(3_000_000);
        long fee = Math.max(30, amount * (250 + random.nextInt(80)) / 10_000);
        long platformFee = fee * (15 + random.nextInt(10)) / 100;
        long channelCost = fee - platformFee;
        int roll = random.nextInt(100);
        String status = roll < 88 ? "CAPTURED" : roll < 94 ? "FAILED" : roll < 97 ? "AUTHORIZED"
                : roll < 99 ? "PARTIALLY_REFUNDED" : "REFUNDED";
        long refunded = "REFUNDED".equals(status) ? amount
                : "PARTIALLY_REFUNDED".equals(status) ? Math.max(100, amount / 3) : 0;
        return new Object[]{no("CHP"), str(m, "merchant_no"),
                str(m, "name") == null ? str(m, "merchant_no") : str(m, "name"),
                no("ORD"), amount, currency, currency, fee, platformFee, channelCost,
                "CAPTURED".equals(status) || "PARTIALLY_REFUNDED".equals(status) || "REFUNDED".equals(status)
                        ? amount - fee : 0, refunded, "AUTO", status,
                channels[random.nextInt(channels.length)],
                Timestamp.valueOf(at), Timestamp.valueOf(at)};
    }

    private void flushPayments(List<Object[]> rows) {
        if (rows.isEmpty()) {
            return;
        }
        jdbc.batchUpdate("INSERT INTO payment_intent(intent_no, merchant_no, merchant_name, order_no, amount_minor, "
                + "currency, settle_currency, fee_minor, platform_fee_minor, channel_cost_minor, settle_amount_minor, "
                + "refunded_amount_minor, capture_mode, status, channel_code, created_at, updated_at) "
                + "VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)", rows);
        rows.clear();
    }

    /* ------------------------------------------------------------ 交易：超时关单 */

    /**
     * 收单超时自动关单：真实网关等 30 分钟收不到支付结果就会关单。
     * 仿真流量留下的 AUTHORIZING 单也按同一规则处理，异常池只保留真正需要人看的单。
     */
    private void closeStaleAuthorizing() {
        int closed = jdbc.update("UPDATE payment_intent SET status = 'FAILED', "
                + "fail_reason = '收单超时未支付，系统自动关单', updated_at = NOW() "
                + "WHERE status = 'AUTHORIZING' AND created_at < NOW() - INTERVAL 30 MINUTE LIMIT 1500");
        if (closed > 0) {
            log.info("仿真节拍：自动关单 {} 笔超时授权", closed);
        }
    }

    /* ------------------------------------------------------------ 退款 */

    private void backfillRefunds(int target) {
        List<Map<String, Object>> candidates = jdbc.queryForList(
                "SELECT intent_no, merchant_no, currency, amount_minor, fee_minor, settle_amount_minor "
                        + "FROM payment_intent WHERE status = 'CAPTURED' AND refunded_amount_minor = 0 "
                        + "ORDER BY RAND() LIMIT ?", target + 500);
        if (candidates.isEmpty()) {
            return;
        }
        List<Object[]> rows = new ArrayList<>();
        List<Object[]> updates = new ArrayList<>();
        Set<String> used = new HashSet<>();
        for (Map<String, Object> c : candidates) {
            if (rows.size() >= target) {
                break;
            }
            String intentNo = str(c, "intent_no");
            if (intentNo == null || !used.add(intentNo)) {
                continue;
            }
            long amount = num(c, "amount_minor");
            if (amount < 200) {
                continue;
            }
            long refundAmount = random.nextInt(80) == 0 ? amount
                    : Math.max(100, (long) (amount * (0.15 + random.nextDouble() * 0.7)));
            refundAmount = Math.min(refundAmount, amount);
            double ratio = (double) refundAmount / amount;
            long settle = Math.round(num(c, "settle_amount_minor") * ratio);
            long fee = Math.round(num(c, "fee_minor") * ratio);
            int roll = random.nextInt(100);
            String status = roll < 86 ? "SUCCEEDED" : roll < 97 ? "FAILED" : "CREATED";
            LocalDateTime at = randomMoment(20);
            rows.add(new Object[]{no("RFN"), intentNo, str(c, "merchant_no"), refundAmount,
                    str(c, "currency"), settle, fee, status, refundReason(), Timestamp.valueOf(at)});
            if ("SUCCEEDED".equals(status)) {
                updates.add(new Object[]{refundAmount, refundAmount >= amount ? "REFUNDED" : "PARTIALLY_REFUNDED",
                        intentNo});
            }
        }
        if (!rows.isEmpty()) {
            jdbc.batchUpdate("INSERT INTO refund(refund_no, intent_no, merchant_no, amount_minor, currency, "
                    + "settle_amount_minor, fee_minor, status, reason, created_at) "
                    + "VALUES(?,?,?,?,?,?,?,?,?,?)", rows);
            jdbc.batchUpdate("UPDATE payment_intent SET refunded_amount_minor = refunded_amount_minor + ?, "
                    + "status = ?, updated_at = NOW() WHERE intent_no = ?", updates);
        }
    }

    private void tickRefunds(int n) {
        for (int i = 0; i < n; i++) {
            List<Map<String, Object>> list = jdbc.queryForList(
                    "SELECT intent_no, merchant_no, currency, amount_minor, fee_minor, settle_amount_minor "
                            + "FROM payment_intent WHERE status = 'CAPTURED' AND refunded_amount_minor = 0 "
                            + "ORDER BY id DESC LIMIT 200");
            if (list.isEmpty()) {
                return;
            }
            Map<String, Object> c = list.get(random.nextInt(list.size()));
            long amount = num(c, "amount_minor");
            if (amount < 200) {
                continue;
            }
            long refundAmount = Math.min(amount, Math.max(100, (long) (amount * (0.2 + random.nextDouble() * 0.6))));
            double ratio = (double) refundAmount / amount;
            long settle = Math.round(num(c, "settle_amount_minor") * ratio);
            long fee = Math.round(num(c, "fee_minor") * ratio);
            boolean ok = random.nextInt(100) < 90;
            jdbc.update("INSERT INTO refund(refund_no, intent_no, merchant_no, amount_minor, currency, "
                            + "settle_amount_minor, fee_minor, status, reason, created_at) VALUES(?,?,?,?,?,?,?,?,?,NOW())",
                    no("RFN"), str(c, "intent_no"), str(c, "merchant_no"), refundAmount, str(c, "currency"),
                    settle, fee, ok ? "SUCCEEDED" : "FAILED", refundReason());
            if (ok) {
                jdbc.update("UPDATE payment_intent SET refunded_amount_minor = refunded_amount_minor + ?, "
                                + "status = ?, updated_at = NOW() WHERE intent_no = ?",
                        refundAmount, refundAmount >= amount ? "REFUNDED" : "PARTIALLY_REFUNDED",
                        str(c, "intent_no"));
            }
        }
    }

    private String refundReason() {
        String[] reasons = {"客户取消订单", "商品未发货", "重复支付", "商户主动退款", "服务质量问题", "风控要求退款"};
        return reasons[random.nextInt(reasons.length)];
    }

    /* ------------------------------------------------------------ 拒付 */

    private void backfillDisputes(int target) {
        List<Map<String, Object>> candidates = jdbc.queryForList(
                "SELECT p.intent_no, p.merchant_no, p.currency, p.amount_minor FROM payment_intent p "
                        + "LEFT JOIN dispute d ON d.intent_no = p.intent_no "
                        + "WHERE p.status IN ('CAPTURED','PARTIALLY_REFUNDED') AND d.id IS NULL "
                        + "ORDER BY RAND() LIMIT ?", target);
        List<Object[]> rows = new ArrayList<>();
        for (Map<String, Object> c : candidates) {
            rows.add(disputeRow(c, randomMoment(25)));
        }
        if (!rows.isEmpty()) {
            jdbc.batchUpdate("INSERT INTO dispute(dispute_no, intent_no, merchant_no, amount_minor, currency, "
                    + "reason_code, status, note, opened_at, evidence_deadline, resolved_at) "
                    + "VALUES(?,?,?,?,?,?,?,?,?,?,?)", rows);
        }
    }

    private void tickDisputes() {
        if (random.nextInt(100) >= 18) {
            return;
        }
        List<Map<String, Object>> list = jdbc.queryForList(
                "SELECT p.intent_no, p.merchant_no, p.currency, p.amount_minor FROM payment_intent p "
                        + "LEFT JOIN dispute d ON d.intent_no = p.intent_no "
                        + "WHERE p.status IN ('CAPTURED','PARTIALLY_REFUNDED') AND d.id IS NULL "
                        + "AND p.created_at >= NOW() - INTERVAL 30 DAY ORDER BY p.id DESC LIMIT 300");
        if (list.isEmpty()) {
            return;
        }
        Map<String, Object> c = list.get(random.nextInt(list.size()));
        Object[] row = disputeRow(c, LocalDateTime.now());
        jdbc.update("INSERT INTO dispute(dispute_no, intent_no, merchant_no, amount_minor, currency, "
                        + "reason_code, status, note, opened_at, evidence_deadline, resolved_at) "
                        + "VALUES(?,?,?,?,?,?,?,?,?,?,?)", row);
    }

    private Object[] disputeRow(Map<String, Object> c, LocalDateTime openedAt) {
        int roll = random.nextInt(100);
        String status = roll < 45 ? "CHARGEBACK_OPENED" : roll < 70 ? "EVIDENCE_SUBMITTED"
                : roll < 82 ? "WARNING" : roll < 92 ? "WON" : roll < 97 ? "LOST" : "ACCEPTED";
        String note = "EVIDENCE_SUBMITTED".equals(status) ? "已提交物流签收与订单凭证" : null;
        LocalDateTime resolved = switch (status) {
            case "WON", "LOST", "ACCEPTED" -> openedAt.plusDays(3 + random.nextInt(8));
            default -> null;
        };
        return new Object[]{no("DSP"), str(c, "intent_no"), str(c, "merchant_no"), num(c, "amount_minor"),
                str(c, "currency"), DISPUTE_CODES[random.nextInt(DISPUTE_CODES.length)], status, note,
                Timestamp.valueOf(openedAt), Timestamp.valueOf(openedAt.plusDays(7)),
                resolved == null ? null : Timestamp.valueOf(resolved)};
    }

    /* ------------------------------------------------------------ 进件 */

    private void backfillApplies(int target) {
        List<Object[]> rows = new ArrayList<>();
        List<Object[]> audits = new ArrayList<>();
        for (int i = 0; i < target; i++) {
            applyRow(randomMoment(30), rows, audits);
        }
        jdbc.batchUpdate("INSERT INTO merchant_apply(id, apply_no, apply_type, subject_type, company_name, license_no, "
                + "legal_name, legal_id_no, business_scope, contact_name, contact_mobile, contact_email, "
                + "country_code, mcc, channel_code, status, reject_reason, reviewer, submitted_at, approved_at, "
                + "created_at, updated_at) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)", rows);
        if (!audits.isEmpty()) {
            jdbc.batchUpdate("INSERT INTO merchant_apply_audit(id, apply_no, auditor, audit_level, result, remark, "
                    + "audited_at, created_at) VALUES(?,?,?,?,?,?,?,?)", audits);
        }
    }

    private void tickApplies() {
        if (random.nextInt(100) >= 12) {
            return;
        }
        List<Object[]> rows = new ArrayList<>();
        List<Object[]> audits = new ArrayList<>();
        applyRow(LocalDateTime.now(), rows, audits);
        jdbc.update("INSERT INTO merchant_apply(id, apply_no, apply_type, subject_type, company_name, license_no, "
                        + "legal_name, legal_id_no, business_scope, contact_name, contact_mobile, contact_email, "
                        + "country_code, mcc, channel_code, status, reject_reason, reviewer, submitted_at, approved_at, "
                        + "created_at, updated_at) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)", rows.get(0));
        for (Object[] a : audits) {
            jdbc.update("INSERT INTO merchant_apply_audit(id, apply_no, auditor, audit_level, result, remark, "
                    + "audited_at, created_at) VALUES(?,?,?,?,?,?,?,?)", a);
        }
    }

    private void applyRow(LocalDateTime at, List<Object[]> rows, List<Object[]> audits) {
        String country = pick("CN", "CN", "CN", "US", "SG", "GB", "HK");
        int roll = random.nextInt(100);
        String status = roll < 55 ? "SUBMITTED" : roll < 68 ? "REVIEWING" : roll < 78 ? "SUPPLEMENT"
                : roll < 86 ? "CHANNEL_PENDING" : roll < 94 ? "APPROVED" : "REJECTED";
        String company = CITIES[random.nextInt(CITIES.length)] + BRANDS[random.nextInt(BRANDS.length)]
                + SUFFIXES[random.nextInt(SUFFIXES.length)];
        String contact = CONTACTS[random.nextInt(CONTACTS.length)];
        String applyNo = no("MKA");
        String reject = "REJECTED".equals(status) ? "执照经营范围与申请类目不符" : null;
        String reviewer = "REVIEWED".equals(status) ? null : ("SUBMITTED".equals(status) ? null : "魏敏");
        LocalDateTime approvedAt = switch (status) {
            case "APPROVED", "REJECTED" -> at.plusHours(2 + random.nextInt(60));
            default -> null;
        };
        rows.add(new Object[]{id(), applyNo, pick("NEW", "NEW", "NEW", "CHANGE", "UPGRADE", "RE_KYC"),
                pick("ENTERPRISE", "ENTERPRISE", "ENTERPRISE", "INDIVIDUAL"), company,
                "91" + (400000 + random.nextInt(500000)) + "MA" + (1000 + random.nextInt(8999)) + "X",
                contact, "43" + (100000 + random.nextInt(899999)) + "19" + (70 + random.nextInt(29))
                        + (1000 + random.nextInt(8999)),
                "跨境货物贸易、技术进出口、供应链管理", contact,
                "1" + (30 + random.nextInt(9)) + (100000000 + random.nextInt(899999999)),
                "contact" + (1000 + random.nextInt(8999)) + "@example.com", country,
                pick("5411", "5812", "5732", "4111", "5999", "7011"), "CH_STRIPE",
                status, reject, reviewer, Timestamp.valueOf(at), approvedAt == null ? null : Timestamp.valueOf(approvedAt),
                Timestamp.valueOf(at), Timestamp.valueOf(at)});
        if (!"SUBMITTED".equals(status)) {
            audits.add(new Object[]{id(), applyNo, reviewer == null ? "魏敏" : reviewer,
                    random.nextBoolean() ? "FIRST" : "SECOND",
                    "APPROVED".equals(status) ? "PASS" : "REJECTED".equals(status) ? "REJECT" : "RETURN",
                    "APPROVED".equals(status) ? "资料齐全，准入" : "REJECTED".equals(status) ? reject : "补充近三个月流水",
                    Timestamp.valueOf(at.plusHours(1 + random.nextInt(30))),
                    Timestamp.valueOf(at.plusHours(1 + random.nextInt(30)))});
        }
    }

    /* ------------------------------------------------------------ 费率变更 */

    private void backfillRateChanges(int target) {
        List<Map<String, Object>> merchants = sampleMerchants(target);
        List<Object[]> rows = new ArrayList<>();
        for (Map<String, Object> m : merchants) {
            rows.add(rateChangeRow(m, randomMoment(30)));
        }
        if (!rows.isEmpty()) {
            jdbc.batchUpdate("INSERT INTO merchant_rate_change(id, change_no, merchant_no, before_rate_bps, "
                    + "after_rate_bps, before_fixed_fee_minor, after_fixed_fee_minor, reason, status, "
                    + "requested_by, requested_at, reviewed_by, reviewed_at, review_remark, effective_at) "
                    + "VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)", rows);
        }
    }

    private void tickRateChanges() {
        if (random.nextInt(100) >= 10) {
            return;
        }
        List<Map<String, Object>> merchants = sampleMerchants(1);
        if (merchants.isEmpty()) {
            return;
        }
        jdbc.update("INSERT INTO merchant_rate_change(id, change_no, merchant_no, before_rate_bps, after_rate_bps, "
                        + "before_fixed_fee_minor, after_fixed_fee_minor, reason, status, requested_by, requested_at, "
                        + "reviewed_by, reviewed_at, review_remark, effective_at) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                rateChangeRow(merchants.get(0), LocalDateTime.now()));
    }

    private Object[] rateChangeRow(Map<String, Object> m, LocalDateTime at) {
        int before = 180 + random.nextInt(120);
        int after = Math.max(60, before - 20 - random.nextInt(40));
        long beforeFixed = num(m, "fixed_fee_minor");
        long afterFixed = Math.max(0, beforeFixed - (random.nextBoolean() ? 0 : 100));
        int roll = random.nextInt(100);
        String status = roll < 70 ? "PENDING" : roll < 90 ? "APPROVED" : "REJECTED";
        String reviewer = "PENDING".equals(status) ? null : "费率高";
        LocalDateTime reviewedAt = "PENDING".equals(status) ? null : at.plusHours(2 + random.nextInt(48));
        String remark = "PENDING".equals(status) ? null
                : "APPROVED".equals(status) ? "月交易量达标，同意下调" : "流水未达阶梯，暂不下调";
        return new Object[]{id(), no("FRC"), str(m, "merchant_no"), before, after, beforeFixed, afterFixed,
                "月交易量增长，申请阶梯费率", status, "南屿运营", Timestamp.valueOf(at),
                reviewer, reviewedAt == null ? null : Timestamp.valueOf(reviewedAt), remark,
                Timestamp.valueOf(reviewedAt == null ? at.plusDays(1) : reviewedAt)};
    }

    /* ------------------------------------------------------------ 保证金暂扣与释放审批 */

    private void backfillHolds(int target) {
        List<Map<String, Object>> merchants = sampleMerchants(target);
        List<Object[]> holds = new ArrayList<>();
        List<Object[]> tickets = new ArrayList<>();
        for (int i = 0; i < merchants.size(); i++) {
            Map<String, Object> m = merchants.get(i);
            LocalDateTime at = randomMoment(18);
            String holdNo = no("HLD");
            String currency = str(m, "settlement_currency");
            String type = pick("RISK", "DISPUTE", "MANUAL", "RESERVE");
            long amount = 12_000 + random.nextInt(2_000_000);
            String reason = switch (type) {
                case "RISK" -> "风控冻结：商户短期内退款率异常";
                case "DISPUTE" -> "拒付冻结：案件举证期内留存";
                case "RESERVE" -> "结算留存：按合同比例计提";
                default -> "人工留存：通道调单待回复";
            };
            holds.add(new Object[]{id(), holdNo, str(m, "merchant_no"), type, amount, currency, reason,
                    "HOLDING", Timestamp.valueOf(at)});
            if (i % 2 == 0) {
                String merchantName = str(m, "name");
                tickets.add(new Object[]{id(), no("APV"), "RESERVE_RELEASE", holdNo,
                        "保证金释放 · " + (merchantName == null ? str(m, "merchant_no") : merchantName),
                        amount, currency, "留存期满，申请释放", "WAIT_APPROVAL", "risk:approve",
                        "风控机器人", null, null, null, Timestamp.valueOf(at.plusDays(1))});
            }
        }
        if (!holds.isEmpty()) {
            jdbc.batchUpdate("INSERT INTO settlement_hold(id, hold_no, merchant_no, hold_type, amount_minor, currency, "
                    + "reason, status, created_at) VALUES(?,?,?,?,?,?,?,?,?)", holds);
        }
        if (!tickets.isEmpty()) {
            jdbc.batchUpdate("INSERT INTO approval_ticket(id, ticket_no, biz_type, biz_no, title, amount_minor, "
                    + "currency, reason, status, approve_perm, applicant, approver, approve_remark, approved_at, "
                    + "created_at) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)", tickets);
        }
    }

    /**
     * 审批待办里的商户冻结/解冻、保证金释放工单。
     * 保证金释放已经跟着暂扣单一起造，这里补齐冻结与解冻两类，
     * 否则审批台只剩一种业务，审批人看不出双人复核的分支。
     */
    private void backfillApprovalTickets(int target) {
        List<Map<String, Object>> merchants = sampleMerchants(target);
        if (merchants.isEmpty()) {
            return;
        }
        List<Object[]> rows = new ArrayList<>();
        for (int i = 0; i < target; i++) {
            Map<String, Object> m = merchants.get(i % merchants.size());
            String bizType = pick("MERCHANT_FREEZE", "MERCHANT_FREEZE", "MERCHANT_UNFREEZE");
            String merchantName = str(m, "name") == null ? str(m, "merchant_no") : str(m, "name");
            int roll = random.nextInt(100);
            String status = roll < 62 ? "WAIT_APPROVAL" : roll < 86 ? "APPROVED" : "REJECTED";
            boolean done = !"WAIT_APPROVAL".equals(status);
            LocalDateTime at = randomMoment(96);
            String title = ("MERCHANT_FREEZE".equals(bizType) ? "商户冻结 · " : "商户解冻 · ") + merchantName;
            String reason = "MERCHANT_FREEZE".equals(bizType)
                    ? "风控命中：近 7 日拒付率 1.8%，先冻结算再核商户资质"
                    : "商户已提交整改材料与保证金补充凭证，申请恢复结算";
            rows.add(new Object[]{id(), no("APV"), bizType, str(m, "merchant_no"), title,
                    120_000 + random.nextInt(3_000_000), str(m, "settlement_currency"), reason, status,
                    "risk:approve", pick("风控机器人", "南屿运营", "客诉组-周航"), done ? "风控主管-沈黎" : null,
                    done ? ("APPROVED".equals(status) ? "凭证齐全，同意" : "证据不足，驳回补充") : null,
                    done ? Timestamp.valueOf(at.plusHours(3 + random.nextInt(30))) : null,
                    Timestamp.valueOf(at)});
        }
        jdbc.batchUpdate("INSERT INTO approval_ticket(id, ticket_no, biz_type, biz_no, title, amount_minor, "
                + "currency, reason, status, approve_perm, applicant, approver, approve_remark, approved_at, "
                + "created_at) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)", rows);
    }

    private void tickHolds() {
        if (random.nextInt(100) >= 8) {
            return;
        }
        List<Map<String, Object>> merchants = sampleMerchants(1);
        if (merchants.isEmpty()) {
            return;
        }
        Map<String, Object> m = merchants.get(0);
        String holdNo = no("HLD");
        String currency = str(m, "settlement_currency");
        long amount = 12_000 + random.nextInt(2_000_000);
        String type = pick("RISK", "DISPUTE", "MANUAL");
        jdbc.update("INSERT INTO settlement_hold(id, hold_no, merchant_no, hold_type, amount_minor, currency, reason, "
                        + "status, created_at) VALUES(?,?,?,?,?,?,?,?,NOW())",
                id(), holdNo, str(m, "merchant_no"), type, amount, currency,
                "DISPUTE".equals(type) ? "拒付冻结：新开案件举证期内留存" : "风控冻结：触发夜间大额规则", "HOLDING");
        if (random.nextBoolean()) {
            jdbc.update("INSERT INTO approval_ticket(id, ticket_no, biz_type, biz_no, title, amount_minor, currency, "
                            + "reason, status, approve_perm, applicant, approver, approve_remark, approved_at, created_at) "
                            + "VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,NOW())",
                    id(), no("APV"), "RESERVE_RELEASE", holdNo,
                    "保证金释放 · " + (str(m, "name") == null ? str(m, "merchant_no") : str(m, "name")),
                    amount, currency, "商户申请提前释放", "WAIT_APPROVAL", "risk:approve", "风控机器人",
                    null, null, null);
        }
    }

    /* ------------------------------------------------------------ 客服工单 */

    private void backfillTickets(int target) {
        List<Map<String, Object>> merchants = sampleMerchants(target);
        List<Object[]> tickets = new ArrayList<>();
        List<Object[]> messages = new ArrayList<>();
        for (Map<String, Object> m : merchants) {
            LocalDateTime at = randomMoment(20);
            Object[] ticket = ticketRow(m, at);
            tickets.add(ticket);
            messages.add(new Object[]{id(), no("MSG"), ticket[1], "MERCHANT", "商户反馈：" + ticket[4], Timestamp.valueOf(at),
                    Timestamp.valueOf(at)});
            if (!"OPEN".equals(ticket[6])) {
                messages.add(new Object[]{id(), no("MSG"), ticket[1], "AGENT", "已收到，正在与通道核对，预计 1 个工作日回复",
                        Timestamp.valueOf(at.plusHours(2)), Timestamp.valueOf(at.plusHours(2))});
            }
        }
        if (!tickets.isEmpty()) {
            jdbc.batchUpdate("INSERT INTO support_ticket(id, ticket_no, merchant_no, category, title, priority, status, "
                    + "assignee, summary, resolved_at, closed_at, created_at, updated_at) "
                    + "VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?)", tickets);
            jdbc.batchUpdate("INSERT INTO ticket_message(id, message_no, ticket_no, sender, content, sent_at, created_at) "
                    + "VALUES(?,?,?,?,?,?,?)", messages);
        }
    }

    private void tickTickets() {
        if (random.nextInt(100) >= 15) {
            return;
        }
        List<Map<String, Object>> merchants = sampleMerchants(1);
        if (merchants.isEmpty()) {
            return;
        }
        LocalDateTime at = LocalDateTime.now();
        Object[] ticket = ticketRow(merchants.get(0), at);
        jdbc.update("INSERT INTO support_ticket(id, ticket_no, merchant_no, category, title, priority, status, "
                        + "assignee, summary, resolved_at, closed_at, created_at, updated_at) "
                        + "VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?)", ticket);
        jdbc.update("INSERT INTO ticket_message(id, message_no, ticket_no, sender, content, sent_at, created_at) "
                        + "VALUES(?,?,?,?,?,?,?)", id(), no("MSG"), ticket[1], "MERCHANT", "商户反馈：" + ticket[4],
                Timestamp.valueOf(at), Timestamp.valueOf(at));
    }

    private Object[] ticketRow(Map<String, Object> m, LocalDateTime at) {
        int roll = random.nextInt(100);
        String status = roll < 40 ? "OPEN" : roll < 70 ? "PROCESSING" : roll < 90 ? "RESOLVED" : "CLOSED";
        String title = TICKET_TITLES[random.nextInt(TICKET_TITLES.length)];
        String priority = pick("HIGH", "NORMAL", "NORMAL", "LOW");
        String assignee = "OPEN".equals(status) ? null : "客服-林悦";
        LocalDateTime resolved = ("RESOLVED".equals(status) || "CLOSED".equals(status))
                ? at.plusHours(3 + random.nextInt(40)) : null;
        LocalDateTime closed = "CLOSED".equals(status) ? at.plusHours(6 + random.nextInt(60)) : null;
        return new Object[]{id(), no("TKT"), str(m, "merchant_no"), pick("SETTLE", "REFUND", "FEE", "KYC", "RISK"),
                title, priority, status, assignee, "商户 " + str(m, "merchant_no") + " 反馈：" + title,
                resolved == null ? null : Timestamp.valueOf(resolved),
                closed == null ? null : Timestamp.valueOf(closed), Timestamp.valueOf(at), Timestamp.valueOf(at)};
    }

    /* ------------------------------------------------------------ 风控事件 */

    private void backfillRiskEvents(int target) {
        List<Map<String, Object>> merchants = sampleMerchants(target);
        List<Object[]> rows = new ArrayList<>();
        for (Map<String, Object> m : merchants) {
            rows.add(riskRow(m, randomMoment(20)));
        }
        if (!rows.isEmpty()) {
            jdbc.batchUpdate("INSERT INTO risk_event(merchant_no, intent_no, decision, score, reason, created_at) "
                    + "VALUES(?,?,?,?,?,?)", rows);
        }
    }

    private void tickRiskEvents(int n) {
        List<Map<String, Object>> merchants = sampleMerchants(n);
        for (Map<String, Object> m : merchants) {
            jdbc.update("INSERT INTO risk_event(merchant_no, intent_no, decision, score, reason, created_at) "
                            + "VALUES(?,?,?,?,?,?)", riskRow(m, LocalDateTime.now()));
        }
    }

    private Object[] riskRow(Map<String, Object> m, LocalDateTime at) {
        int roll = random.nextInt(100);
        String decision = roll < 72 ? "PASS" : roll < 92 ? "STEP_UP" : "REJECT";
        int score = "PASS".equals(decision) ? 10 + random.nextInt(30)
                : "STEP_UP".equals(decision) ? 50 + random.nextInt(30) : 82 + random.nextInt(18);
        return new Object[]{str(m, "merchant_no"), null, decision, score,
                RISK_REASONS[random.nextInt(RISK_REASONS.length)], Timestamp.valueOf(at)};
    }

    /* ------------------------------------------------------------ 代理 */

    private void backfillAgentRels(int target) {
        List<Map<String, Object>> merchants = jdbc.queryForList(
                "SELECT merchant_no FROM merchant WHERE status = 'ACTIVE' ORDER BY RAND() LIMIT ?", target);
        List<String> agents = agentNos();
        if (agents.isEmpty() || merchants.isEmpty()) {
            return;
        }
        List<Object[]> rows = new ArrayList<>();
        Set<String> used = new HashSet<>();
        for (Map<String, Object> m : merchants) {
            String merchantNo = str(m, "merchant_no");
            if (!used.add(merchantNo)) {
                continue;
            }
            LocalDateTime at = randomMoment(150);
            rows.add(new Object[]{id(), agents.get(random.nextInt(agents.size())), merchantNo,
                    Timestamp.valueOf(at), "ACTIVE", Timestamp.valueOf(at)});
        }
        if (!rows.isEmpty()) {
            jdbc.batchUpdate("INSERT IGNORE INTO agent_merchant_rel(id, agent_no, merchant_no, bind_at, status, created_at) "
                    + "VALUES(?,?,?,?,?,?)", rows);
        }
    }

    private void backfillCommissions(int target) {
        List<Map<String, Object>> rels = jdbc.queryForList(
                "SELECT r.agent_no, r.merchant_no, m.settlement_currency FROM agent_merchant_rel r "
                        + "LEFT JOIN merchant m ON m.merchant_no = r.merchant_no "
                        + "WHERE r.status = 'ACTIVE' ORDER BY RAND() LIMIT 400");
        if (rels.isEmpty()) {
            return;
        }
        List<Object[]> rows = new ArrayList<>();
        for (int i = 0; i < target; i++) {
            Map<String, Object> rel = rels.get(random.nextInt(rels.size()));
            rows.add(commissionRow(rel, LocalDate.now().minusDays(random.nextInt(20))));
        }
        jdbc.batchUpdate("INSERT INTO agent_commission(id, commission_no, agent_no, merchant_no, biz_date, base_minor, "
                + "commission_minor, currency, status, created_at) VALUES(?,?,?,?,?,?,?,?,?,?)", rows);
        refreshWallets();
    }

    private void tickCommissions(int n) {
        List<Map<String, Object>> rels = jdbc.queryForList(
                "SELECT r.agent_no, r.merchant_no, m.settlement_currency FROM agent_merchant_rel r "
                        + "LEFT JOIN merchant m ON m.merchant_no = r.merchant_no "
                        + "WHERE r.status = 'ACTIVE' ORDER BY RAND() LIMIT 1");
        if (rels.isEmpty()) {
            return;
        }
        List<Object[]> rows = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            rows.add(commissionRow(rels.get(0), LocalDate.now()));
        }
        jdbc.batchUpdate("INSERT INTO agent_commission(id, commission_no, agent_no, merchant_no, biz_date, base_minor, "
                + "commission_minor, currency, status, created_at) VALUES(?,?,?,?,?,?,?,?,?,?)", rows);
        refreshWallets();
    }

    private Object[] commissionRow(Map<String, Object> rel, LocalDate bizDate) {
        long base = 50_000 + random.nextInt(5_000_000);
        long commission = Math.max(100, base * (20 + random.nextInt(30)) / 10_000);
        String status = bizDate.isBefore(LocalDate.now().minusDays(3)) ? "SETTLED"
                : pick("PENDING", "PENDING", "SETTLED");
        String currency = str(rel, "settlement_currency");
        if (currency == null) {
            currency = "USD";
        }
        return new Object[]{id(), no("COM"), str(rel, "agent_no"), str(rel, "merchant_no"),
                java.sql.Date.valueOf(bizDate), base, commission, currency, status, Timestamp.valueOf(LocalDateTime.now())};
    }

    private void refreshWallets() {
        List<String> agents = agentNos();
        for (String agentNo : agents) {
            Long balance = jdbc.query("SELECT COALESCE(SUM(commission_minor), 0) FROM agent_commission "
                            + "WHERE agent_no = ? AND status = 'SETTLED'", rs -> rs.next() ? rs.getLong(1) : 0L,
                    agentNo);
            long settled = balance == null ? 0 : balance;
            Long pending = jdbc.query("SELECT COALESCE(SUM(commission_minor), 0) FROM agent_commission "
                            + "WHERE agent_no = ? AND status = 'PENDING'", rs -> rs.next() ? rs.getLong(1) : 0L,
                    agentNo);
            long frozen = pending == null ? 0 : pending;
            Integer exists = jdbc.queryForObject("SELECT COUNT(*) FROM agent_wallet WHERE agent_no = ?",
                    Integer.class, agentNo);
            if (exists != null && exists > 0) {
                jdbc.update("UPDATE agent_wallet SET balance_minor = ?, frozen_minor = ?, available_minor = ?, "
                        + "updated_at = NOW() WHERE agent_no = ?", settled, frozen, settled, agentNo);
            } else {
                jdbc.update("INSERT INTO agent_wallet(id, agent_no, balance_minor, frozen_minor, available_minor, "
                        + "updated_at, created_at) VALUES(?,?,?,?,?,NOW(),NOW())", id(), agentNo, settled, frozen, settled);
            }
        }
    }

    private void backfillSettles(int target) {
        List<String> agents = agentNos();
        if (agents.isEmpty()) {
            return;
        }
        List<Object[]> rows = new ArrayList<>();
        for (int i = 0; i < target; i++) {
            String agentNo = agents.get(i % agents.size());
            LocalDate end = LocalDate.now().minusWeeks(1 + i / agents.size());
            LocalDate start = end.minusDays(6);
            long amount = 300_000 + random.nextInt(8_000_000);
            boolean paid = end.isBefore(LocalDate.now().minusWeeks(2));
            rows.add(new Object[]{id(), no("AST"), agentNo, java.sql.Date.valueOf(start), java.sql.Date.valueOf(end),
                    amount, paid ? "PAID" : "CALCULATED",
                    paid ? Timestamp.valueOf(end.plusDays(3).atTime(10, 0)) : null,
                    Timestamp.valueOf(end.plusDays(1).atTime(9, 0))});
        }
        jdbc.batchUpdate("INSERT INTO agent_settle(id, settle_no, agent_no, period_start, period_end, amount_minor, "
                + "status, paid_at, created_at) VALUES(?,?,?,?,?,?,?,?,?)", rows);
    }

    private void tickSettles() {
        // 每周一给上一周补一张结算单，同一代理同一周期只出一张
        if (LocalDate.now().getDayOfWeek().getValue() != 1 || random.nextInt(100) >= 30) {
            return;
        }
        List<String> agents = agentNos();
        for (String agentNo : agents) {
            LocalDate end = LocalDate.now().minusDays(1);
            LocalDate start = end.minusDays(6);
            Integer exists = jdbc.queryForObject("SELECT COUNT(*) FROM agent_settle WHERE agent_no = ? AND "
                    + "period_start = ? AND period_end = ?", Integer.class, agentNo,
                    java.sql.Date.valueOf(start), java.sql.Date.valueOf(end));
            if (exists != null && exists > 0) {
                continue;
            }
            jdbc.update("INSERT INTO agent_settle(id, settle_no, agent_no, period_start, period_end, amount_minor, "
                            + "status, paid_at, created_at) VALUES(?,?,?,?,?,?,?,?,NOW())",
                    id(), no("AST"), agentNo, java.sql.Date.valueOf(start), java.sql.Date.valueOf(end),
                    300_000 + random.nextInt(8_000_000), "CALCULATED", null);
        }
    }

    private List<String> agentNos() {
        return jdbc.queryForList("SELECT agent_no FROM agent ORDER BY agent_no", String.class);
    }

    /* ------------------------------------------------------------ 公共 */

    private List<Map<String, Object>> sampleMerchants(int limit) {
        return jdbc.queryForList("SELECT merchant_no, name, settlement_currency, fixed_fee_minor FROM merchant "
                + "WHERE status = 'ACTIVE' ORDER BY RAND() LIMIT ?", Math.max(1, limit));
    }

    private int count(String table) {
        Integer c = jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
        return c == null ? 0 : c;
    }

    private synchronized String no(String prefix) {
        seq = (seq + 1) % 100000;
        return prefix + LocalDateTime.now().format(NO_TS) + String.format("%05d", seq);
    }

    /**
     * 主键。除退款/拒付/风控事件外，其余表的 id 都不是自增，裸 SQL 插入必须自己带主键。
     * 用毫秒时间戳左移 10 位再拼序号，单机仿真足够唯一。
     */
    private synchronized long id() {
        seq = (seq + 1) % 100000;
        return (System.currentTimeMillis() << 10) | (seq & 0x3FF);
    }

    private LocalDateTime randomMoment(int daysBack) {
        int days = random.nextInt(Math.max(1, daysBack));
        int hour = 8 + random.nextInt(14);
        int minute = random.nextInt(60);
        int second = random.nextInt(60);
        return LocalDate.now().minusDays(days).atTime(hour, minute, second);
    }

    private String pick(String... values) {
        return values[random.nextInt(values.length)];
    }

    private String str(Map<String, Object> row, String key) {
        Object v = row.get(key);
        return v == null ? null : String.valueOf(v);
    }

    private long num(Map<String, Object> row, String key) {
        Object v = row.get(key);
        return v instanceof Number n ? n.longValue() : 0L;
    }
}
