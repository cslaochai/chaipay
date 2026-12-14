package com.chaipay.settlement.service;

import com.chaipay.common.enums.Enums;
import com.chaipay.common.exception.BizException;
import com.chaipay.common.security.CurrentOperator;
import com.chaipay.common.util.IdGen;
import com.chaipay.settlement.entity.FileTemplate;
import com.chaipay.settlement.entity.ReconCaseReply;
import com.chaipay.settlement.entity.ReconRule;
import com.chaipay.settlement.entity.ReconTask;
import com.chaipay.settlement.repository.FileTemplateRepository;
import com.chaipay.settlement.repository.ReconCaseReplyRepository;
import com.chaipay.settlement.repository.ReconRecordRepository;
import com.chaipay.settlement.repository.ReconRuleRepository;
import com.chaipay.settlement.repository.ReconTaskRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 对账运营：规则配置、任务编排、差错工单对话。
 *
 * <p>和 {@link ReconService} 的分工：ReconService 负责「怎么比对」，这里负责「什么时候跑、按什么规则跑、
 * 差错了谁在处理」。任务先落 RUNNING 再执行，异常也要把状态改成 FAILED——
 * 否则一条卡在 RUNNING 的任务会让运营以为对账还在跑，实际早就挂了。
 */
@Service
public class ReconOpsService {

    private static final Logger log = LoggerFactory.getLogger(ReconOpsService.class);

    /** 容差上限：1 元，超过就不是取整误差而是真差错了。 */
    private static final long MAX_TOLERANCE_MINOR = 100;

    private final ReconRuleRepository rules;
    private final ReconTaskRepository tasks;
    private final ReconCaseReplyRepository replies;
    private final FileTemplateRepository templates;
    private final ReconRecordRepository records;
    private final ReconService reconService;

    public ReconOpsService(ReconRuleRepository rules, ReconTaskRepository tasks,
                           ReconCaseReplyRepository replies, FileTemplateRepository templates,
                           ReconRecordRepository records, ReconService reconService) {
        this.rules = rules;
        this.tasks = tasks;
        this.replies = replies;
        this.templates = templates;
        this.records = records;
        this.reconService = reconService;
    }

    // ------------------------------------------------------------ 规则

    /** 规则列表。 */
    public List<ReconRule> listRules() {
        return rules.findAllByPriorityAsc();
    }

    /**
     * 新建或更新对账规则。
     *
     * @param rule 规则，ruleNo 为空表示新建
     * @return 落库后的规则
     */
    @Transactional
    public ReconRule saveRule(ReconRule rule) {
        if (rule.getMatchField() == null || rule.getMatchField().isBlank()) {
            throw new BizException("匹配字段不能为空，例如 channelRef 或 channelRef+amount");
        }
        if (rule.getToleranceMinor() < 0 || rule.getToleranceMinor() > MAX_TOLERANCE_MINOR) {
            throw new BizException("金额容差需在 0~" + MAX_TOLERANCE_MINOR + " 分之间");
        }
        if (rule.getRuleNo() == null || rule.getRuleNo().isBlank()) {
            rule.setRuleNo(IdGen.next("RRL"));
        } else {
            rules.findByRuleNo(rule.getRuleNo()).ifPresent(old -> rule.setId(old.getId()));
        }
        if (rule.getScope() == null || rule.getScope().isBlank()) {
            rule.setScope("CHANNEL");
        }
        if (rule.getStatus() == null || rule.getStatus().isBlank()) {
            rule.setStatus("ENABLED");
        }
        return rules.save(rule);
    }

    /** 启用/停用规则。 */
    public ReconRule toggleRule(String ruleNo) {
        ReconRule rule = rules.findByRuleNo(ruleNo)
                .orElseThrow(() -> new BizException("对账规则不存在：" + ruleNo));
        rule.setStatus("ENABLED".equals(rule.getStatus()) ? "DISABLED" : "ENABLED");
        return rules.save(rule);
    }

    // ------------------------------------------------------------ 任务

    /**
     * 跑一次对账任务：先落任务再执行，执行结果决定任务终态。
     *
     * @param date     对账日期，空取当天
     * @param scope    范围，空取 ALL
     * @param scopeRef 范围取值，空取 *
     * @return 任务（含终态）
     */
    public ReconTask runTask(LocalDate date, String scope, String scopeRef) {
        LocalDate bizDate = date == null ? LocalDate.now() : date;
        ReconTask task = new ReconTask();
        task.setTaskNo(IdGen.next("RTK"));
        task.setBizDate(bizDate);
        task.setScope(scope == null || scope.isBlank() ? "ALL" : scope);
        task.setScopeRef(scopeRef == null || scopeRef.isBlank() ? "*" : scopeRef);
        task.setStatus("RUNNING");
        task.setStartedAt(LocalDateTime.now());
        tasks.save(task);

        try {
            ReconService.Summary summary = reconService.run(bizDate);
            task.setStatus("SUCCESS");
            log.info("对账任务 {} 完成：内部 {} 笔，匹配 {}，差错 {}", task.getTaskNo(),
                    summary.internalCount(), summary.matched(),
                    summary.amountMismatch() + summary.missingInChannel() + summary.missingInternal());
        } catch (Exception e) {
            // 任务失败不能把异常吞掉，但也不能让任务永远停在 RUNNING
            task.setStatus("FAILED");
            log.warn("对账任务 {} 失败：{}", task.getTaskNo(), e.getMessage());
        } finally {
            task.setFinishedAt(LocalDateTime.now());
            tasks.save(task);
        }
        return task;
    }

    /** 任务列表：给定日期按当天，否则最近 50 条。 */
    public List<ReconTask> listTasks(LocalDate date) {
        return date == null ? tasks.findRecent(50) : tasks.findByBizDate(date);
    }

    // ------------------------------------------------------------ 差错工单

    /** 工单回复列表。 */
    public List<ReconCaseReply> listReplies(String caseNo) {
        return replies.findByCaseNo(caseNo);
    }

    /**
     * 追加一条工单回复。工单号必须能对上一条对账记录，避免挂在空号上。
     *
     * @param caseNo  工单号（对账记录号）
     * @param content 回复内容
     * @return 回复
     */
    @Transactional
    public ReconCaseReply addReply(String caseNo, String content) {
        if (content == null || content.isBlank()) {
            throw new BizException("回复内容不能为空");
        }
        records.findByReconId(caseNo)
                .orElseThrow(() -> new BizException("对账记录不存在：" + caseNo));
        ReconCaseReply reply = new ReconCaseReply();
        reply.setReplyNo(IdGen.next("RPL"));
        reply.setCaseNo(caseNo);
        reply.setContent(content.trim());
        reply.setOperator(CurrentOperator.username());
        reply.setRepliedAt(LocalDateTime.now());
        return replies.save(reply);
    }

    /**
     * 按规则判定差错是否在容差内：在容差内可直接置为已解决，不用人工查。
     *
     * @param caseNo 工单号
     * @return 是否自动关闭
     */
    @Transactional
    public boolean autoCloseIfWithinTolerance(String caseNo) {
        var record = records.findByReconId(caseNo)
                .orElseThrow(() -> new BizException("对账记录不存在：" + caseNo));
        List<ReconRule> candidates = rules.findActiveByScope("CHANNEL", record.getChannelCode());
        if (candidates.isEmpty()) {
            return false;
        }
        long tolerance = candidates.getFirst().getToleranceMinor();
        if (Math.abs(record.getDiffMinor()) > tolerance) {
            return false;
        }
        record.setStatus(Enums.ReconStatus.RESOLVED);
        record.setRemark("差额在容差 " + tolerance + " 分内，系统自动核销");
        record.setResolvedAt(LocalDateTime.now());
        records.save(record);
        return true;
    }

    // ------------------------------------------------------------ 文件模板

    /** 模板列表。 */
    public List<FileTemplate> listTemplates() {
        return templates.findAllByOrderByIdDesc();
    }

    /**
     * 新建或更新模板。
     *
     * @param template 模板，templateNo 为空表示新建
     * @return 落库后的模板
     */
    @Transactional
    public FileTemplate saveTemplate(FileTemplate template) {
        if (template.getTemplateName() == null || template.getTemplateName().isBlank()) {
            throw new BizException("模板名称不能为空");
        }
        if (template.getTemplateNo() == null || template.getTemplateNo().isBlank()) {
            template.setTemplateNo(IdGen.next("TPL"));
        } else {
            templates.findByTemplateNo(template.getTemplateNo()).ifPresent(old -> template.setId(old.getId()));
        }
        if (template.getFileType() == null) {
            template.setFileType("CSV");
        }
        if (template.getDelimiter() == null || template.getDelimiter().isEmpty()) {
            template.setDelimiter(",");
        }
        if (template.getEncoding() == null) {
            template.setEncoding("UTF-8");
        }
        return templates.save(template);
    }
}