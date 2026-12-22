package com.chaipay.report.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.common.enums.Enums;
import com.chaipay.common.exception.BizException;
import com.chaipay.common.util.IdGen;
import com.chaipay.payment.entity.PaymentIntent;
import com.chaipay.payment.repository.PaymentIntentRepository;
import com.chaipay.report.entity.ReportInstance;
import com.chaipay.report.entity.ReportTemplate;
import com.chaipay.report.mapper.ReportInstanceMapper;
import com.chaipay.report.mapper.ReportTemplateMapper;
import com.chaipay.settlement.entity.SettlementBatch;
import com.chaipay.settlement.repository.SettlementBatchRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 报表中心：按模板生成 CSV，落盘后在下载中心取。
 * 交易、结算、手续费三类口径固定，量上来后把生成换成异步任务即可，实例表与接口不变。
 */
@Service
public class ReportService implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(ReportService.class);

    /** 单次导出上限，防止把演示库拉爆 */
    private static final int MAX_ROWS = 5000;

    private static final Path REPORT_DIR = Paths.get("data", "reports");

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final ReportTemplateMapper templates;
    private final ReportInstanceMapper instances;
    private final PaymentIntentRepository intents;
    private final SettlementBatchRepository batches;

    public ReportService(ReportTemplateMapper templates, ReportInstanceMapper instances,
                         PaymentIntentRepository intents, SettlementBatchRepository batches) {
        this.templates = templates;
        this.instances = instances;
        this.intents = intents;
        this.batches = batches;
    }

    /**
     * 启动后铺三个标准模板，已有记录时跳过，重启不会重复插。
     */
    @Override
    public void run(ApplicationArguments args) {
        seedTemplates();
    }

    private void seedTemplates() {
        if (templates.selectCount(null) > 0) {
            return;
        }
        templates.insert(template("RPT_TRADE", "交易明细报表", Enums.ReportCategory.TRADE, "payment_intent 按创建时间"));
        templates.insert(template("RPT_SETTLE", "结算批次报表", Enums.ReportCategory.SETTLE, "settlement_batch 按结算日"));
        templates.insert(template("RPT_FEE", "手续费汇总报表", Enums.ReportCategory.FEE, "payment_intent 按日聚合"));
        log.info("report seed: 3 templates created");
    }

    /**
     * 可用模板列表。
     */
    public List<ReportTemplate> templates() {
        return templates.selectList(Wrappers.<ReportTemplate>lambdaQuery()
                .orderByAsc(ReportTemplate::getId));
    }

    /**
     * 下载中心：按生成时间倒序。
     */
    public List<ReportInstance> instances() {
        return instances.selectList(Wrappers.<ReportInstance>lambdaQuery()
                .orderByDesc(ReportInstance::getId));
    }

    /**
     * 下载中心分页：报表实例会随每次生成增长，按页取。
     *
     * @param pageNum  页码
     * @param pageSize 每页条数
     * @return 分页结果
     */
    public com.chaipay.common.base.PageResult<ReportInstance> instancesPage(int pageNum, int pageSize) {
        int size = Math.max(1, Math.min(200, pageSize));
        int no = Math.max(1, pageNum);
        com.baomidou.mybatisplus.extension.plugins.pagination.Page<ReportInstance> page =
                new com.baomidou.mybatisplus.extension.plugins.pagination.Page<>(no, size);
        return com.chaipay.common.base.PageResult.of(instances.selectPage(page,
                Wrappers.<ReportInstance>lambdaQuery().orderByDesc(ReportInstance::getId)));
    }

    /**
     * 生成报表：先建实例再落盘，失败会留一条 FAILED 记录，方便排查。
     *
     * @param templateNo 模板号
     * @param from       起始日期，可空
     * @param to         截止日期，可空
     * @return 报表实例
     */
    public ReportInstance generate(String templateNo, LocalDate from, LocalDate to) {
        ReportTemplate template = templates.selectOne(Wrappers.<ReportTemplate>lambdaQuery()
                .eq(ReportTemplate::getTemplateNo, templateNo));
        if (template == null) {
            throw new BizException(HttpStatus.NOT_FOUND, "报表模板不存在：" + templateNo);
        }
        if (template.getStatus() != Enums.TemplateStatus.ENABLED) {
            throw new BizException(HttpStatus.BAD_REQUEST, "模板已停用：" + template.getTemplateName());
        }

        ReportInstance instance = new ReportInstance();
        instance.setInstanceNo(IdGen.next("RPT"));
        instance.setTemplateNo(templateNo);
        instance.setParams(params(from, to));
        instance.setStatus(Enums.ReportInstanceStatus.GENERATING);
        instances.insert(instance);

        try {
            String csv = buildCsv(template.getCategory(), from, to);
            Files.createDirectories(REPORT_DIR);
            String fileName = instance.getInstanceNo() + ".csv";
            Files.writeString(REPORT_DIR.resolve(fileName), "\uFEFF" + csv, StandardCharsets.UTF_8);
            instance.setFileUrl(fileName);
            instance.setStatus(Enums.ReportInstanceStatus.READY);
            instance.setGeneratedAt(LocalDateTime.now());
            log.info("report generated no={} template={} bytes={}",
                    instance.getInstanceNo(), templateNo, csv.length());
        } catch (IOException | RuntimeException e) {
            instance.setStatus(Enums.ReportInstanceStatus.FAILED);
            log.warn("report generate failed no={} template={} cause={}",
                    instance.getInstanceNo(), templateNo, e.toString());
        }
        instances.updateById(instance);
        return instance;
    }

    /**
     * 下载：文件不存在说明被清理过，提示重新生成。
     *
     * @param instanceNo 实例号
     * @return 文件字节
     */
    public byte[] download(String instanceNo) {
        ReportInstance instance = instances.selectOne(Wrappers.<ReportInstance>lambdaQuery()
                .eq(ReportInstance::getInstanceNo, instanceNo));
        if (instance == null) {
            throw new BizException(HttpStatus.NOT_FOUND, "报表实例不存在：" + instanceNo);
        }
        if (instance.getStatus() != Enums.ReportInstanceStatus.READY || instance.getFileUrl() == null) {
            throw new BizException(HttpStatus.BAD_REQUEST, "报表尚未生成完成：" + instanceNo);
        }
        Path file = REPORT_DIR.resolve(instance.getFileUrl());
        if (!Files.exists(file)) {
            throw new BizException(HttpStatus.NOT_FOUND, "报表文件已清理，请重新生成：" + instanceNo);
        }
        try {
            return Files.readAllBytes(file);
        } catch (IOException e) {
            throw new BizException(HttpStatus.INTERNAL_SERVER_ERROR, "读取报表文件失败：" + e.getMessage());
        }
    }

    /**
     * 下载文件名，供 Content-Disposition 使用。
     *
     * @param instanceNo 实例号
     * @return 文件名
     */
    public String fileName(String instanceNo) {
        return instanceNo + ".csv";
    }

    /* ---------------- 取数 ---------------- */

    private ReportTemplate template(String no, String name, Enums.ReportCategory category, String source) {
        ReportTemplate template = new ReportTemplate();
        template.setTemplateNo(no);
        template.setTemplateName(name);
        template.setCategory(category);
        template.setDataSource(source);
        template.setStatus(Enums.TemplateStatus.ENABLED);
        return template;
    }

    private String buildCsv(Enums.ReportCategory category, LocalDate from, LocalDate to) {
        return switch (category) {
            case TRADE -> tradeCsv(from, to);
            case SETTLE -> settleCsv(from, to);
            case FEE -> feeCsv(from, to);
            default -> throw new BizException(HttpStatus.BAD_REQUEST, "该分类暂未开放在线生成：" + category);
        };
    }

    private String tradeCsv(LocalDate from, LocalDate to) {
        StringBuilder sb = new StringBuilder(
                "交易号,商户号,商户名,订单号,交易金额,币种,结算金额,结算币种,平台手续费,渠道成本,状态,通道,创建时间\n");
        int count = 0;
        for (PaymentIntent p : intents.findByCreatedAtBetween(from.atStartOfDay(), to.plusDays(1).atStartOfDay(), MAX_ROWS)) {
            sb.append(row(p.getIntentNo(), p.getMerchantNo(), p.getMerchantName(), p.getOrderNo(),
                    money(p.getAmountMinor()), p.getCurrency(), money(p.getSettleAmountMinor()), p.getSettleCurrency(),
                    money(p.getPlatformFeeMinor()), money(p.getChannelCostMinor()),
                    p.getStatus().name(), p.getChannelCode(), time(p.getCreatedAt()))).append('\n');
            if (++count >= MAX_ROWS) {
                break;
            }
        }
        return sb.toString();
    }

    private String settleCsv(LocalDate from, LocalDate to) {
        StringBuilder sb = new StringBuilder(
                "批次号,结算日,通道,通道名称,币种,交易总额,渠道费,净额,笔数,状态\n");
        int count = 0;
        for (SettlementBatch b : batches.findBySettleDateBetween(from, to, MAX_ROWS)) {
            sb.append(row(b.getBatchNo(), b.getSettleDate(), b.getChannelCode(), b.getChannelName(),
                    b.getCurrency(), money(b.getGrossMinor()), money(b.getChannelCostMinor()),
                    money(b.getNetMinor()), b.getItemCount(), b.getStatus().name())).append('\n');
            if (++count >= MAX_ROWS) {
                break;
            }
        }
        return sb.toString();
    }

    private String feeCsv(LocalDate from, LocalDate to) {
        Map<String, long[]> agg = new LinkedHashMap<>();
        Map<String, String> names = new LinkedHashMap<>();
        for (PaymentIntent p : intents.findByCreatedAtBetween(from.atStartOfDay(), to.plusDays(1).atStartOfDay(), MAX_ROWS)) {
            String day = p.getCreatedAt().toLocalDate().toString();
            String key = day + "|" + p.getMerchantNo() + "|" + p.getSettleCurrency();
            long[] v = agg.computeIfAbsent(key, k -> new long[4]);
            v[0] += p.getSettleAmountMinor();
            v[1] += p.getPlatformFeeMinor();
            v[2] += p.getChannelCostMinor();
            v[3]++;
            names.putIfAbsent(p.getMerchantNo(), p.getMerchantName());
        }

        StringBuilder sb = new StringBuilder(
                "日期,商户号,商户名,币种,交易金额,平台手续费,渠道成本,净手续费,笔数\n");
        for (Map.Entry<String, long[]> entry : agg.entrySet()) {
            String[] parts = entry.getKey().split("\\|");
            long[] v = entry.getValue();
            sb.append(row(parts[0], parts[1], names.get(parts[1]), parts[2],
                    money(v[0]), money(v[1]), money(v[2]), money(v[1] - v[2]), v[3])).append('\n');
        }
        return sb.toString();
    }

    /* ---------------- 小工具 ---------------- */

    private boolean inRange(LocalDateTime time, LocalDate from, LocalDate to) {
        if (time == null) {
            return false;
        }
        LocalDate day = time.toLocalDate();
        return (from == null || !day.isBefore(from)) && (to == null || !day.isAfter(to));
    }

    private boolean inRange(LocalDate day, LocalDate from, LocalDate to) {
        if (day == null) {
            return false;
        }
        return (from == null || !day.isBefore(from)) && (to == null || !day.isAfter(to));
    }

    private String row(Object... cells) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < cells.length; i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(cell(cells[i] == null ? "" : String.valueOf(cells[i])));
        }
        return sb.toString();
    }

    /** 含逗号、引号或换行的值统一加引号，Excel 打开不会串列 */
    private String cell(String value) {
        if (value.indexOf(',') >= 0 || value.indexOf('"') >= 0 || value.indexOf('\n') >= 0) {
            return '"' + value.replace("\"", "\"\"") + '"';
        }
        return value;
    }

    private String money(long minor) {
        return String.format("%.2f", minor / 100.0);
    }

    private String time(LocalDateTime time) {
        return time == null ? "" : time.format(TIME);
    }

    private String params(LocalDate from, LocalDate to) {
        return (from == null ? "from=不限" : "from=" + from) + "," + (to == null ? "to=不限" : "to=" + to);
    }
}
