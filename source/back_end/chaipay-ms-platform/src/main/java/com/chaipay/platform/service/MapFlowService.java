package com.chaipay.platform.service;

import com.chaipay.common.enums.Enums;
import com.chaipay.open.entity.ChaipayTrade;
import com.chaipay.open.repository.ChaipayTradeRepository;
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
import java.util.Set;
import java.util.TreeSet;

/**
 * 资金流向地图聚合：只把当日已清算的真实收单流水按「跨境结算」与「国内本币流转」两条口径
 * 汇总成链路，供控制台两张流向地图打点、画飞线。
 *
 * <p>口径说明：
 * <ul>
 *   <li>全球跨境图：境外买家国家 → 境内清算中心（非 CN、非 CNY 本币单）。</li>
 *   <li>国内流转图：国内本币收单 + HIS 收费台扫码付款 → 境内清算中心（CN 或 CNY 单）。</li>
 *   <li>HIS 门诊缴费是终端收款，只进国内图、不进跨境图。</li>
 * </ul>
 * 除了按国家/城市聚合的流量，还回最近 N 笔逐笔流水：地图按笔画线才会一直有飞线在动，
 * 只按国家聚合成一条线的话，同一条线画一天也看不出资金在流。
 * 表内未落城市字段，国内商户单的买家城市按单号散列到城市池，同一笔单归属稳定，属演示口径，不影响账务。
 * 链路只覆盖当日真实落库且已请款的交易；没有交易就没有方向、没有连线。
 */
@Service
public class MapFlowService {

    /** 国内买家侧可归属的城市池，覆盖本省与主要省会/直辖市 */
    private static final String[] DOMESTIC_CITIES = {
            "长沙", "北京", "上海", "广州", "深圳", "杭州", "成都", "武汉", "南京", "重庆",
            "西安", "郑州", "福州", "济南", "合肥", "南昌", "昆明", "贵阳", "沈阳", "哈尔滨",
            "南宁", "兰州"
    };

    /** 境内清算中心（上海），两张图的汇聚终点 */
    private static final String SETTLE_NODE = "CN-SH";

    /** HIS 收费台在医院内，扫码的患者出发地口径固定长沙 */
    private static final String HOSPITAL_CITY = "长沙";

    /** 逐笔流水上限：同时几百根线只会糊成一片，按最新 N 笔画 */
    private static final int MAX_FLOWS = 120;

    private final PaymentIntentRepository intents;
    private final ChaipayTradeRepository chaipayTrades;

    public MapFlowService(PaymentIntentRepository intents, ChaipayTradeRepository chaipayTrades) {
        this.intents = intents;
        this.chaipayTrades = chaipayTrades;
    }

    /** 全球跨境结算流向：境外买家国家 → 境内清算中心 */
    public GlobalFlow global() {
        LocalDate today = LocalDate.now();
        Map<String, long[]> agg = new LinkedHashMap<>();
        Map<String, LocalDateTime> latestByFrom = new LinkedHashMap<>();
        Set<String> currencies = new TreeSet<>();
        List<FlowPoint> flows = new ArrayList<>();
        long totalAmount = 0;

        for (PaymentIntent intent : intents.findAllByOrderByIdDesc()) {
            if (!settled(intent.getStatus())) continue;
            LocalDateTime at = intent.getCapturedAt();
            if (at == null || !at.toLocalDate().equals(today)) continue;
            // 国内本币单走国内图，不进全球跨境图
            if ("CN".equals(intent.getCountry()) || "CNY".equals(intent.getCurrency())) continue;

            String from = intent.getCountry() == null ? "XX" : intent.getCountry();
            long[] bucket = agg.computeIfAbsent(from, k -> new long[2]);
            bucket[0]++;
            bucket[1] += intent.getSettleAmountMinor();
            totalAmount += intent.getSettleAmountMinor();
            if (intent.getCurrency() != null) currencies.add(intent.getCurrency());
            latestByFrom.merge(from, at, (a, b) -> a.isAfter(b) ? a : b);
            flows.add(new FlowPoint(intent.getIntentNo(), from, intent.getCurrency(),
                    intent.getAmountMinor(), "MERCHANT", at));
        }

        List<GlobalLink> links = new ArrayList<>();
        for (Map.Entry<String, long[]> e : agg.entrySet()) {
            links.add(new GlobalLink(e.getKey(), SETTLE_NODE, e.getValue()[0], e.getValue()[1],
                    String.join(",", currencies), latestByFrom.get(e.getKey())));
        }
        long totalCount = links.stream().mapToLong(GlobalLink::count).sum();
        return new GlobalFlow(totalCount, totalAmount, new ArrayList<>(currencies), links, recent(flows));
    }

    /** 国内本币流转：商户国内收单 + HIS 收费台扫码付款 → 境内清算中心 */
    public DomesticFlow domestic() {
        LocalDate today = LocalDate.now();
        Map<String, long[]> byCity = new LinkedHashMap<>();
        Map<String, LocalDateTime> latestByCity = new LinkedHashMap<>();
        List<FlowPoint> flows = new ArrayList<>();
        long totalAmount = 0;
        int totalCount = 0;

        for (PaymentIntent intent : intents.findAllByOrderByIdDesc()) {
            if (!settled(intent.getStatus())) continue;
            LocalDateTime at = intent.getCapturedAt();
            if (at == null || !at.toLocalDate().equals(today)) continue;
            // 只取国内本币单；跨境单走全球图
            if (!"CN".equals(intent.getCountry()) && !"CNY".equals(intent.getCurrency())) continue;
            // 走 chaipay 产品通道的是 HIS 扫码单，付款事实在 chaipay_trade 里，
            // 这里跳过，否则同一笔钱会被算两次
            if ("CH_CHAIPAY".equals(intent.getChannelCode())) continue;

            String city = pickCity(intent.getIntentNo());
            long[] bucket = byCity.computeIfAbsent(city, k -> new long[2]);
            bucket[0]++;
            bucket[1] += intent.getAmountMinor();
            totalCount++;
            totalAmount += intent.getAmountMinor();
            latestByCity.merge(city, at, (a, b) -> a.isAfter(b) ? a : b);
            flows.add(new FlowPoint(intent.getIntentNo(), city, intent.getCurrency(),
                    intent.getAmountMinor(), "MERCHANT", at));
        }

        // HIS 收费台的扫码付款走开放网关，落的是 chaipay_trade 而不是收单 intent：
        // 本地医院不支持跨境，它只会出现在国内图上
        for (ChaipayTrade trade : chaipayTrades.findByPaidAtBetween(
                today.atStartOfDay(), today.plusDays(1).atStartOfDay())) {
            if (!trade.paid() || !"CNY".equals(trade.getCurrency())) continue;
            long[] bucket = byCity.computeIfAbsent(HOSPITAL_CITY, k -> new long[2]);
            bucket[0]++;
            bucket[1] += trade.getAmountMinor();
            totalCount++;
            totalAmount += trade.getAmountMinor();
            latestByCity.merge(HOSPITAL_CITY, trade.getPaidAt(), (a, b) -> a.isAfter(b) ? a : b);
            flows.add(new FlowPoint(trade.getOutTradeNo(), HOSPITAL_CITY, "CNY",
                    trade.getAmountMinor(), "HIS", trade.getPaidAt()));
        }

        List<DomesticLink> links = new ArrayList<>();
        for (Map.Entry<String, long[]> e : byCity.entrySet()) {
            links.add(new DomesticLink(e.getKey(), SETTLE_NODE, e.getValue()[0], e.getValue()[1],
                    latestByCity.get(e.getKey())));
        }
        return new DomesticFlow(totalCount, totalAmount, "CNY", links, recent(flows));
    }

    private boolean settled(Enums.PaymentStatus status) {
        return status == Enums.PaymentStatus.CAPTURED
                || status == Enums.PaymentStatus.PARTIALLY_REFUNDED
                || status == Enums.PaymentStatus.REFUNDED;
    }

    /** 按单号散列到国内城市池，同一笔单归属稳定 */
    private String pickCity(String seed) {
        int h = Math.abs(seed == null ? 0 : seed.hashCode());
        return DOMESTIC_CITIES[h % DOMESTIC_CITIES.length];
    }

    /** 最新 N 笔：地图按时间倒序取，画出来的是最近这一刻真实发生的资金流 */
    private List<FlowPoint> recent(List<FlowPoint> flows) {
        if (flows.size() > MAX_FLOWS) {
            flows = new ArrayList<>(flows.subList(0, MAX_FLOWS));
        }
        flows.sort(Comparator.comparing(FlowPoint::at).reversed());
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

    /** 逐笔资金流：from 是全球图的国家码、国内图的出发城市；source 区分商户收单与 HIS 收费 */
    public record FlowPoint(String no, String from, String currency, long amountMinor,
                            String source, LocalDateTime at) {
    }
}
