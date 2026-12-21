package com.chaipay.agent.service;

import com.chaipay.agent.mapper.AgentAdminMapper;
import com.chaipay.common.base.PageParam;
import com.chaipay.common.base.PageResult;
import org.springframework.stereotype.Service;

import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 代理服务的运营视角。
 *
 * <p>与 {@link AgentPortalService} 的分工：那边是代理看自己（代理号来自登录态），
 * 这边是平台运营看全部代理——名下商户、分佣明细、结算单都可以按代理号筛。
 * 两边都只读，不在这里做任何绑定或结算动作。
 */
@Service
public class AgentAdminService {

    private final AgentAdminMapper mapper;

    public AgentAdminService(AgentAdminMapper mapper) {
        this.mapper = mapper;
    }

    /**
     * 代理列表：公司/自然人、上级、层级、名下商户数与分佣概况。
     *
     * @return 代理行
     */
    public List<AgentRow> agents() {
        return mapper.listAgents().stream()
                .map(row -> new AgentRow(text(row, "agentNo"), text(row, "agentName"), text(row, "agentType"),
                        text(row, "parentNo"), (int) number(row, "levelNo"), text(row, "status"),
                        time(row, "createdAt"), number(row, "merchantCount"), number(row, "commissionMinor"),
                        number(row, "pendingMinor"), number(row, "balanceMinor")))
                .toList();
    }

    /**
     * 名下商户分页。
     *
     * @param agentNo 代理号，可空表示全部代理
     * @param keyword 商户号或名称关键字，可空
     * @param param   分页
     * @return 分页结果
     */
    public PageResult<MerchantRow> merchants(String agentNo, String keyword, PageParam param) {
        String kw = like(keyword);
        int offset = (param.getPageNum() - 1) * param.getPageSize();
        List<MerchantRow> rows = mapper.pageMerchants(blank(agentNo), kw, offset, param.getPageSize()).stream()
                .map(row -> new MerchantRow(text(row, "agentNo"), text(row, "agentName"),
                        text(row, "merchantNo"), text(row, "merchantName"), text(row, "country"),
                        text(row, "merchantStatus"), time(row, "bindAt")))
                .toList();
        long total = mapper.countMerchants(blank(agentNo), kw);
        return page(rows, total, param);
    }

    /**
     * 分佣明细分页。
     *
     * @param agentNo    代理号，可空
     * @param status     PENDING / SETTLED，可空
     * @param merchantNo 商户号，可空
     * @param param      分页
     * @return 分页结果
     */
    public PageResult<CommissionRow> commissions(String agentNo, String status, String merchantNo,
                                                 PageParam param) {
        int offset = (param.getPageNum() - 1) * param.getPageSize();
        List<CommissionRow> rows = mapper.pageCommissions(blank(agentNo), blank(status), blank(merchantNo),
                        offset, param.getPageSize()).stream()
                .map(row -> new CommissionRow(text(row, "commissionNo"), text(row, "agentNo"),
                        text(row, "agentName"), text(row, "merchantNo"), text(row, "merchantName"),
                        date(row, "bizDate"), number(row, "baseMinor"), number(row, "commissionMinor"),
                        text(row, "currency"), text(row, "status"), time(row, "createdAt")))
                .toList();
        long total = mapper.countCommissions(blank(agentNo), blank(status), blank(merchantNo));
        return page(rows, total, param);
    }

    /**
     * 代理结算单分页。
     *
     * @param agentNo 代理号，可空
     * @param status  CALCULATED / PAID，可空
     * @param param   分页
     * @return 分页结果
     */
    public PageResult<SettleRow> settles(String agentNo, String status, PageParam param) {
        int offset = (param.getPageNum() - 1) * param.getPageSize();
        List<SettleRow> rows = mapper.pageSettles(blank(agentNo), blank(status), offset, param.getPageSize())
                .stream()
                .map(row -> new SettleRow(text(row, "settleNo"), text(row, "agentNo"), text(row, "agentName"),
                        date(row, "periodStart"), date(row, "periodEnd"), number(row, "amountMinor"),
                        text(row, "status"), time(row, "paidAt")))
                .toList();
        long total = mapper.countSettles(blank(agentNo), blank(status));
        return page(rows, total, param);
    }

    private <T> PageResult<T> page(List<T> rows, long total, PageParam param) {
        int pages = (int) ((total + param.getPageSize() - 1) / param.getPageSize());
        return new PageResult<>(rows, total, param.getPageNum(), param.getPageSize(), pages);
    }

    private String blank(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private String like(String keyword) {
        return keyword == null || keyword.isBlank() ? null : "%" + keyword.trim() + "%";
    }

    /** 取列：先按别名精确取，取不到再忽略大小写扫一遍，避免不同驱动对别名大小写处理不一致。 */
    private Object value(Map<String, Object> row, String key) {
        Object v = row.get(key);
        if (v != null) {
            return v;
        }
        for (Map.Entry<String, Object> e : row.entrySet()) {
            if (e.getKey().equalsIgnoreCase(key)) {
                return e.getValue();
            }
        }
        return null;
    }

    private String text(Map<String, Object> row, String key) {
        Object v = value(row, key);
        return v == null ? null : String.valueOf(v);
    }

    private long number(Map<String, Object> row, String key) {
        Object v = value(row, key);
        return v instanceof Number n ? n.longValue() : 0L;
    }

    private LocalDateTime time(Map<String, Object> row, String key) {
        Object v = value(row, key);
        if (v instanceof Timestamp ts) {
            return ts.toLocalDateTime();
        }
        return v instanceof LocalDateTime ldt ? ldt : null;
    }

    private LocalDate date(Map<String, Object> row, String key) {
        Object v = value(row, key);
        if (v instanceof java.sql.Date d) {
            return d.toLocalDate();
        }
        return v instanceof LocalDate ld ? ld : null;
    }

    /** 代理概况行。 */
    public record AgentRow(String agentNo, String agentName, String agentType, String parentNo, int levelNo,
                           String status, LocalDateTime createdAt, long merchantCount, long commissionMinor,
                           long pendingMinor, long balanceMinor) {
    }

    /** 名下商户行。 */
    public record MerchantRow(String agentNo, String agentName, String merchantNo, String merchantName,
                              String country, String merchantStatus, LocalDateTime bindAt) {
    }

    /** 分佣明细行。 */
    public record CommissionRow(String commissionNo, String agentNo, String agentName, String merchantNo,
                                String merchantName, LocalDate bizDate, long baseMinor, long commissionMinor,
                                String currency, String status, LocalDateTime createdAt) {
    }

    /** 代理结算行。 */
    public record SettleRow(String settleNo, String agentNo, String agentName, LocalDate periodStart,
                            LocalDate periodEnd, long amountMinor, String status, LocalDateTime paidAt) {
    }
}
