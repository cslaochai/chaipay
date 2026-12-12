package com.chaipay.platform.service;

import com.chaipay.common.enums.Enums;
import com.chaipay.open.wallet.trade.entity.ChaipayTrade;
import com.chaipay.open.wallet.trade.repository.ChaipayTradeRepository;
import com.chaipay.payment.entity.PaymentIntent;
import com.chaipay.payment.repository.PaymentIntentRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 资金流向地图聚合：只把当日已清算的真实收单流水按「跨境结算」与「国内本币流转」两条口径
 * 汇总成链路，供控制台两张流向地图打点、画飞线。
 *
 * <p>口径说明：
 * <ul>
 *   <li>全球跨境图：境外买家国家 → 上海（CIPS 跨境清算），非 CN、非 CNY 本币单。</li>
 *   <li>国内流转图：国内本币收单 + HIS 收费台扫码付款 → 北京（央行清算总中心），CN 或 CNY 单。</li>
 *   <li>HIS 门诊缴费是终端收款，只进国内图、不进跨境图。</li>
 * </ul>
 *
 * <p>两张图的终点不是一个地方：人民币跨境清算走 CIPS，运营机构在上海；境内本币的大额、小额、
 * 网上支付跨行清算都由央行清算总中心在北京运营。图上如果都标上海，是拿跨境机构顶了境内系统。
 *
 * <p>查数方式：高频造数后当天流水可能上万笔，而地图一秒轮询两次，所以 KPI 用 SQL 聚合、
 * 逐笔飞线只取最近一页，绝不再 findAll 全表。国内图的出发城市按单号散列，SQL 侧分不了组，
 * 城市分布因此按最近一段流水采样，逐笔飞线本身仍是一笔一条，不影响观感。
 */
@Service
public class MapFlowService {

    /**
     * 国内收单的出发城市池：省会、直辖市与主要收单城市。
     *
     * <p>池里不含北京：北京是清算终点，本地单画出来是零长度飞线，等于丢数据。
     */
    private static final String[] DOMESTIC_CITIES = {
            "乌鲁木齐", "呼和浩特", "哈尔滨", "石家庄", "长沙", "郑州", "太原", "沈阳",
            "大连", "长春", "南京", "苏州", "杭州", "宁波", "合肥", "福州", "厦门",
            "南昌", "济南", "青岛", "武汉", "广州", "深圳", "南宁", "海口", "成都",
            "贵阳", "昆明", "拉萨", "西安", "兰州", "西宁", "银川", "天津", "重庆",
            "上海", "义乌", "温州"
    };

    /** 跨境落地节点：CIPS 跨境清算，运营机构在上海 */
    private static final String CROSS_NODE = "CN-SH";

    /** 境内本币落地节点：央行清算总中心在北京 */
    private static final String DOMESTIC_NODE = "CN-BJ";

    /** HIS 收费台在医院内，扫码的患者出发地口径固定长沙 */
    private static final String HOSPITAL_CITY = "长沙";

    /** 逐笔流水上限：同时几百根线只会糊成一片，按最新 N 笔画 */
    private static final int MAX_FLOWS = 120;

    /** 国内图城市分布与逐笔的采样窗口：城市靠单号散列，只能取最近一段在内存里算 */
    private static final int SAMPLE_ROWS = 400;

    /** 已清算口径：请款成功（含退过款）才算钱真的动了 */
    private static final List<Enums.PaymentStatus> SETTLED = List.of(
            Enums.PaymentStatus.CAPTURED,
            Enums.PaymentStatus.PARTIALLY_REFUNDED,
            Enums.PaymentStatus.REFUNDED);

    private final PaymentIntentRepository intents;
    private final ChaipayTradeRepository chaipayTrades;

    public MapFlowService(PaymentIntentRepository intents, ChaipayTradeRepository chaipayTrades) {
        this.intents = intents;
        this.chaipayTrades = chaipayTrades;
    }

    /** 全球跨境结算流向：境外买家国家 → 上海 CIPS */
    public GlobalFlow global() {
        LocalDateTime dayStart = LocalDate.now().atStartOfDay();
        List<String> currencies = intents.crossCurrenciesSince(dayStart, SETTLED).stream()
                .filter(c -> c != null && !c.isBlank())
                .distinct()
                .sorted()
                .toList();

        List<GlobalLink> links = new ArrayList<>();
        long totalCount = 0;
        long totalAmount = 0;
        for (Map<String, Object> row : intents.aggregateCrossByCountry(dayStart, SETTLED)) {
            String country = (String) row.get("country");
            long count = num(row, "txCount");
            long amount = num(row, "amountMinor");
            LocalDateTime latestAt = time(row.get("latestAt"));
            links.add(new GlobalLink(country == null ? "XX" : country, CROSS_NODE, count, amount,
                    String.join(",", currencies), latestAt));
            totalCount += count;
            totalAmount += amount;
        }

        List<FlowPoint> flows = new ArrayList<>();
        for (PaymentIntent intent : intents.recentCross(dayStart, SETTLED, MAX_FLOWS)) {
            flows.add(new FlowPoint(intent.getIntentNo(), intent.getCountry() == null ? "XX" : intent.getCountry(),
                    intent.getCurrency(), intent.getAmountMinor(), intent.getCapturedAt()));
        }
        flows.sort(Comparator.comparing(FlowPoint::at, Comparator.nullsLast(Comparator.reverseOrder())));
        return new GlobalFlow(totalCount, totalAmount, currencies, links, flows);
    }

    /** 国内本币流转：商户收单（含 HIS 收费台院内扫码）→ 北京央行清算总中心 */
    public DomesticFlow domestic() {
        LocalDateTime dayStart = LocalDate.now().atStartOfDay();
        LocalDateTime dayEnd = dayStart.plusDays(1);

        Map<String, Object> agg = intents.domesticSummary(dayStart, SETTLED);
        long totalCount = num(agg, "txCount");
        long totalAmount = num(agg, "amountMinor");

        Map<String, long[]> byCity = new LinkedHashMap<>();
        Map<String, LocalDateTime> latestByCity = new LinkedHashMap<>();
        List<FlowPoint> flows = new ArrayList<>();

        // 收单逐笔：付款事实统一取 payment_intent，钱包通道 CH_CHAIPAY 也算在内。
        // 支付报文里没有买家城市，按单号散列落到全国城市池，同一笔单归属稳定。
        for (PaymentIntent intent : intents.recentDomestic(dayStart, SETTLED, SAMPLE_ROWS)) {
            String city = pickCity(intent.getIntentNo());
            bucket(byCity, city, intent.getAmountMinor());
            latestByCity.merge(city, intent.getCapturedAt(), (a, b) -> a.isAfter(b) ? a : b);
            flows.add(new FlowPoint(intent.getIntentNo(), city, intent.getCurrency(),
                    intent.getAmountMinor(), intent.getCapturedAt()));
        }

        // HIS 收费台直连网关下单，没有对应的支付单，是 payment_intent 之外唯一还要补的一路。
        // 它只走本币，本地医院也不支持跨境，所以只进国内图。院内扫码同样属于商户收单，
        // 不再单列「HIS」来源；出发地就是医院所在的长沙。
        Map<String, Object> his = chaipayTrades.gatewayOnlySummaryBetween(dayStart, dayEnd, "CNY");
        totalCount += num(his, "txCount");
        totalAmount += num(his, "amountMinor");
        for (ChaipayTrade trade : chaipayTrades.recentGatewayOnlyBetween(dayStart, dayEnd, "CNY", SAMPLE_ROWS)) {
            bucket(byCity, HOSPITAL_CITY, trade.getAmountMinor());
            latestByCity.merge(HOSPITAL_CITY, trade.getPaidAt(), (a, b) -> a.isAfter(b) ? a : b);
            flows.add(new FlowPoint(trade.getOutTradeNo(), HOSPITAL_CITY, "CNY",
                    trade.getAmountMinor(), trade.getPaidAt()));
        }

        List<DomesticLink> links = new ArrayList<>();
        for (Map.Entry<String, long[]> e : byCity.entrySet()) {
            links.add(new DomesticLink(e.getKey(), DOMESTIC_NODE, e.getValue()[0], e.getValue()[1],
                    latestByCity.get(e.getKey())));
        }
        return new DomesticFlow(totalCount, totalAmount, "CNY", links, recent(flows));
    }

    private void bucket(Map<String, long[]> byCity, String city, long amountMinor) {
        long[] b = byCity.computeIfAbsent(city, k -> new long[2]);
        b[0]++;
        b[1] += amountMinor;
    }

    /** 聚合查询按别名回的是 Map，count/sum 的具体类型由数据库驱动决定，统一按 Number 取 */
    private static long num(Object value) {
        return value instanceof Number n ? n.longValue() : 0L;
    }

    private static long num(Map<String, Object> row, String column) {
        return row == null ? 0L : num(row.get(column));
    }

    /** 聚合里的 MAX(时间列)：驱动可能回 LocalDateTime 也可能回 Timestamp，统一收口 */
    private static LocalDateTime time(Object value) {
        if (value instanceof LocalDateTime t) {
            return t;
        }
        if (value instanceof java.sql.Timestamp ts) {
            return ts.toLocalDateTime();
        }
        return null;
    }

    /**
     * 出发城市：收单报文里没有买家城市字段（持卡人所在地在真实收单里靠 IP 或开卡行识别），
     * 这里按单号散列到全国城市池，同一笔单归属稳定，量起来后各城市自然铺开。
     *
     * <p>不用商户注册地：境内商户台账只有东部十来个城市，按商户画全国图永远缺半边。
     */
    private String pickCity(String seed) {
        int h = Math.abs(seed == null ? 0 : seed.hashCode());
        return DOMESTIC_CITIES[h % DOMESTIC_CITIES.length];
    }

    /**
     * 最新 N 笔：先按时间倒序再截断。
     *
     * <p>顺序反过来会出大问题——两路流水是先后拼起来的，收单那一段（旧单）永远排在前面，
     * 截断后最新的一批全被切掉，图上「最新一笔」就停在旧时刻不动了。
     */
    private List<FlowPoint> recent(List<FlowPoint> flows) {
        flows.sort(Comparator.comparing(FlowPoint::at, Comparator.nullsLast(Comparator.reverseOrder())));
        if (flows.size() > MAX_FLOWS) {
            return new ArrayList<>(flows.subList(0, MAX_FLOWS));
        }
        return flows;
    }

    // ----------------------------------------------------------------- DTO

    public record GlobalFlow(long totalCount, long totalAmountMinor, List<String> currencies,
                             List<GlobalLink> links, List<FlowPoint> flows) {
    }

    public record GlobalLink(String fromCountry, String toNode, long count, long amountMinor,
                             String currencies, LocalDateTime latestAt) {
    }

    public record DomesticFlow(long totalCount, long totalAmountMinor, String currency,
                               List<DomesticLink> links, List<FlowPoint> flows) {
    }

    public record DomesticLink(String fromCity, String toNode, long count, long amountMinor,
                               LocalDateTime latestAt) {
    }

    /** 逐笔资金流：from 是全球图的国家码、国内图的出发城市 */
    public record FlowPoint(String no, String from, String currency, long amountMinor,
                            LocalDateTime at) {
    }
}