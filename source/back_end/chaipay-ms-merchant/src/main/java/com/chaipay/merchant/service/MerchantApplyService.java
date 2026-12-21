package com.chaipay.merchant.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.common.base.PageParam;
import com.chaipay.common.base.PageResult;
import com.chaipay.common.enums.Enums;
import com.chaipay.common.exception.BizException;
import com.chaipay.common.util.IdGen;
import com.chaipay.merchant.dto.ApplyReviewDTO;
import com.chaipay.merchant.dto.MerchantApplyDTO;
import com.chaipay.merchant.entity.Merchant;
import com.chaipay.merchant.entity.MerchantApply;
import com.chaipay.merchant.entity.MerchantApplyAudit;
import com.chaipay.merchant.mapper.MerchantApplyAuditMapper;
import com.chaipay.merchant.mapper.MerchantApplyMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 商户进件：资料先落在申请单上，审核通过才生成正式商户。
 *
 * <p>这条链路是整张网的第一环——没有商户号，后面的交易、结算、对账都无从谈起。
 * 状态机：提交 → 审核中 / 待补件 → 通过（生成商户号）或驳回。
 */
@Service
public class MerchantApplyService {

    private static final Logger log = LoggerFactory.getLogger(MerchantApplyService.class);

    /** 允许审核的状态：待补件与通道审核中也能再审 */
    private static final Set<Enums.ApplyStatus> REVIEWABLE = EnumSet.of(
            Enums.ApplyStatus.SUBMITTED, Enums.ApplyStatus.REVIEWING,
            Enums.ApplyStatus.SUPPLEMENT, Enums.ApplyStatus.CHANNEL_PENDING);

    /** 允许补件的状态 */
    private static final Set<Enums.ApplyStatus> SUPPLEMENTABLE = EnumSet.of(
            Enums.ApplyStatus.SUPPLEMENT, Enums.ApplyStatus.REJECTED);

    private final MerchantApplyMapper applies;
    private final MerchantApplyAuditMapper audits;
    private final MerchantService merchantService;

    public MerchantApplyService(MerchantApplyMapper applies, MerchantApplyAuditMapper audits,
                                MerchantService merchantService) {
        this.applies = applies;
        this.audits = audits;
        this.merchantService = merchantService;
    }

    /**
     * 申请单列表：按状态过滤，关键字匹配企业名、执照号、申请号与联系人。
     *
     * @param status  状态，可空
     * @param keyword 关键字，可空
     * @return 申请单，按申请时间倒序
     */
    public List<MerchantApply> list(String status, String keyword) {
        var query = Wrappers.<MerchantApply>lambdaQuery();
        if (status != null && !status.isBlank()) {
            query.eq(MerchantApply::getStatus, parseStatus(status));
        }
        if (keyword != null && !keyword.isBlank()) {
            String key = keyword.trim();
            query.and(w -> w.like(MerchantApply::getCompanyName, key)
                    .or().like(MerchantApply::getLicenseNo, key)
                    .or().like(MerchantApply::getApplyNo, key)
                    .or().like(MerchantApply::getContactName, key));
        }
        query.orderByDesc(MerchantApply::getId);
        return applies.selectList(query);
    }

    /**
     * 申请单分页：运营台列表用，过滤条件与 {@link #list(String, String)} 一致。
     *
     * @param status  状态，可空
     * @param keyword 关键字，可空
     * @param param   页码与每页条数
     * @return 分页结果
     */
    public PageResult<MerchantApply> page(String status, String keyword, PageParam param) {
        var query = Wrappers.<MerchantApply>lambdaQuery();
        if (status != null && !status.isBlank()) {
            query.eq(MerchantApply::getStatus, parseStatus(status));
        }
        if (keyword != null && !keyword.isBlank()) {
            String key = keyword.trim();
            query.and(w -> w.like(MerchantApply::getCompanyName, key)
                    .or().like(MerchantApply::getLicenseNo, key)
                    .or().like(MerchantApply::getApplyNo, key)
                    .or().like(MerchantApply::getContactName, key));
        }
        query.orderByDesc(MerchantApply::getId);
        return PageResult.of(applies.selectPage(param.toPage(), query));
    }

    /**
     * 申请单详情：带完整审核轨迹。
     *
     * @param applyNo 申请号
     * @return 申请单与审核记录
     */
    public Detail detail(String applyNo) {
        MerchantApply apply = require(applyNo);
        List<MerchantApplyAudit> history = audits.selectList(Wrappers.<MerchantApplyAudit>lambdaQuery()
                .eq(MerchantApplyAudit::getApplyNo, applyNo)
                .orderByAsc(MerchantApplyAudit::getId));
        return new Detail(apply, history);
    }

    /**
     * 提交进件。
     *
     * @param form 资料
     * @return 新建的申请单
     */
    @Transactional
    public MerchantApply submit(MerchantApplyDTO form) {
        if (form == null || form.companyName() == null || form.companyName().isBlank()) {
            throw new BizException(HttpStatus.BAD_REQUEST, "企业名称不能为空");
        }
        if (form.contactName() == null || form.contactName().isBlank()) {
            throw new BizException(HttpStatus.BAD_REQUEST, "联系人不能为空");
        }
        if (form.contactMobile() == null || form.contactMobile().isBlank()) {
            throw new BizException(HttpStatus.BAD_REQUEST, "联系电话不能为空");
        }
        MerchantApply apply = new MerchantApply();
        apply.setApplyNo(IdGen.next("MAP"));
        fill(apply, form);
        apply.setStatus(Enums.ApplyStatus.SUBMITTED);
        apply.setSubmittedAt(LocalDateTime.now());
        apply.setCreatedAt(LocalDateTime.now());
        apply.setUpdatedAt(LocalDateTime.now());
        applies.insert(apply);
        log.info("merchant apply submitted no={} company={} country={}",
                apply.getApplyNo(), apply.getCompanyName(), apply.getCountryCode());
        return apply;
    }

    /**
     * 补件：待补件或已驳回的单子改完资料重新提交。
     *
     * @param applyNo 申请号
     * @param form    新资料
     * @return 更新后的申请单
     */
    @Transactional
    public MerchantApply supplement(String applyNo, MerchantApplyDTO form) {
        MerchantApply apply = require(applyNo);
        if (!SUPPLEMENTABLE.contains(apply.getStatus())) {
            throw new BizException(HttpStatus.CONFLICT,
                    "只有待补件或已驳回的申请单能补件，当前状态：" + apply.getStatus());
        }
        fill(apply, form);
        apply.setStatus(Enums.ApplyStatus.SUBMITTED);
        apply.setRejectReason(null);
        apply.setSubmittedAt(LocalDateTime.now());
        apply.setUpdatedAt(LocalDateTime.now());
        applies.updateById(apply);
        log.info("merchant apply supplemented no={}", applyNo);
        return apply;
    }

    /**
     * 审核：通过则生成正式商户并回填商户号，驳回与退回只改状态。
     *
     * @param applyNo 申请号
     * @param form    审核表单
     * @param operator 审核人
     * @return 审核后的申请单
     */
    @Transactional
    public MerchantApply review(String applyNo, ApplyReviewDTO form, String operator) {
        MerchantApply apply = require(applyNo);
        if (!REVIEWABLE.contains(apply.getStatus())) {
            throw new BizException(HttpStatus.CONFLICT,
                    "当前状态不能审核：" + apply.getStatus() + "（仅待审核、待补件、通道审核中可审）");
        }
        Enums.AuditResult result = parseResult(form == null ? null : form.result());
        String remark = form == null ? null : blankToNull(form.remark());
        if (result != Enums.AuditResult.PASS && remark == null) {
            throw new BizException(HttpStatus.BAD_REQUEST, "驳回或退回补件必须填写审核意见");
        }

        if (result == Enums.AuditResult.PASS) {
            String currency = blankToNull(form.settlementCurrency());
            if (currency == null) {
                throw new BizException(HttpStatus.BAD_REQUEST, "审核通过必须指定结算币种");
            }
            Merchant merchant = merchantService.onboard(new MerchantService.CreateMerchantCommand(
                    apply.getCompanyName(),
                    apply.getCountryCode(),
                    currency,
                    apply.getMcc(),
                    form.feeRateBps() == null ? 60 : form.feeRateBps(),
                    form.fixedFeeMinor() == null ? 0L : form.fixedFeeMinor(),
                    form.riskLevel()));
            apply.setMerchantNo(merchant.getMerchantNo());
            apply.setStatus(Enums.ApplyStatus.APPROVED);
            apply.setApprovedAt(LocalDateTime.now());
            apply.setRejectReason(null);
        } else if (result == Enums.AuditResult.REJECT) {
            apply.setStatus(Enums.ApplyStatus.REJECTED);
            apply.setRejectReason(remark);
        } else {
            apply.setStatus(Enums.ApplyStatus.SUPPLEMENT);
            apply.setRejectReason(remark);
        }
        apply.setReviewer(operator);
        apply.setUpdatedAt(LocalDateTime.now());
        applies.updateById(apply);

        MerchantApplyAudit audit = new MerchantApplyAudit();
        audit.setApplyNo(applyNo);
        audit.setAuditor(operator);
        audit.setAuditLevel(Enums.AuditLevel.FIRST);
        audit.setResult(result);
        audit.setRemark(remark);
        audits.insert(audit);

        log.info("merchant apply reviewed no={} result={} merchant={} by={}",
                applyNo, result, apply.getMerchantNo(), operator);
        return apply;
    }

    /* ---------------- 内部 ---------------- */

    private MerchantApply require(String applyNo) {
        MerchantApply apply = applies.selectOne(Wrappers.<MerchantApply>lambdaQuery()
                .eq(MerchantApply::getApplyNo, applyNo));
        if (apply == null) {
            throw new BizException(HttpStatus.NOT_FOUND, "进件申请不存在：" + applyNo);
        }
        return apply;
    }

    /** 表单字段落到实体：空值不覆盖，补件时可以只改几项 */
    private void fill(MerchantApply apply, MerchantApplyDTO form) {
        if (form.applyType() != null && !form.applyType().isBlank()) {
            apply.setApplyType(parseEnum(Enums.ApplyType.class, form.applyType(), "申请类型"));
        }
        if (form.subjectType() != null && !form.subjectType().isBlank()) {
            apply.setSubjectType(parseEnum(Enums.ApplySubjectType.class, form.subjectType(), "主体类型"));
        }
        apply.setCompanyName(blankToNull(form.companyName()));
        apply.setLicenseNo(blankToNull(form.licenseNo()));
        apply.setLegalName(blankToNull(form.legalName()));
        apply.setLegalIdNo(blankToNull(form.legalIdNo()));
        apply.setBusinessScope(blankToNull(form.businessScope()));
        apply.setContactName(blankToNull(form.contactName()));
        apply.setContactMobile(blankToNull(form.contactMobile()));
        apply.setContactEmail(blankToNull(form.contactEmail()));
        if (form.countryCode() != null && !form.countryCode().isBlank()) {
            apply.setCountryCode(form.countryCode().trim().toUpperCase(Locale.ROOT));
        }
        apply.setMcc(blankToNull(form.mcc()));
        apply.setChannelCode(blankToNull(form.channelCode()));
    }

    private Enums.ApplyStatus parseStatus(String status) {
        try {
            return Enums.ApplyStatus.valueOf(status.trim().toUpperCase(Locale.ROOT));
        } catch (RuntimeException e) {
            throw new BizException(HttpStatus.BAD_REQUEST, "非法进件状态：" + status);
        }
    }

    private Enums.AuditResult parseResult(String result) {
        if (result == null || result.isBlank()) {
            throw new BizException(HttpStatus.BAD_REQUEST, "审核结论不能为空（PASS / REJECT / RETURN）");
        }
        try {
            return Enums.AuditResult.valueOf(result.trim().toUpperCase(Locale.ROOT));
        } catch (RuntimeException e) {
            throw new BizException(HttpStatus.BAD_REQUEST, "非法审核结论：" + result);
        }
    }

    private <E extends Enum<E>> E parseEnum(Class<E> type, String value, String label) {
        try {
            return Enum.valueOf(type, value.trim().toUpperCase(Locale.ROOT));
        } catch (RuntimeException e) {
            throw new BizException(HttpStatus.BAD_REQUEST, "无效的" + label + "：" + value);
        }
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    /** 申请单详情：主体资料 + 审核轨迹 */
    public record Detail(MerchantApply apply, List<MerchantApplyAudit> audits) {
    }
}
