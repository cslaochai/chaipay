package com.chaipay.merchant.compliance.service;

import com.chaipay.common.exception.BizException;
import com.chaipay.merchant.compliance.entity.AmlScreening;
import com.chaipay.merchant.compliance.entity.MerchantKyc;
import com.chaipay.merchant.compliance.repository.AmlScreeningRepository;
import com.chaipay.merchant.compliance.repository.MerchantKycRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 合规审核台：KYC 审核 + 名单筛查。
 *
 * <p>名单筛查不连第三方库，按名称关键词确定性判定命中（SANCTION / PEP / ADVERSE），
 * 这样回归用例可复现；接入真实名单库时只替换命中判断这一段。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ComplianceService {

    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final MerchantKycRepository kycs;
    private final AmlScreeningRepository screenings;

    /** 提交 KYC 审核单，同商户已有待审单时直接返回原单。 */
    @Transactional
    public MerchantKyc submitKyc(String merchantNo, String merchantName, String bizType, String country,
                                 boolean docsOk, int uboCount) {
        if (merchantNo == null || merchantNo.isBlank()) {
            throw new BizException("商户号不能为空");
        }
        var pending = kycs.findPending(merchantNo);
        if (pending.isPresent()) {
            return pending.get();
        }
        MerchantKyc kyc = new MerchantKyc();
        kyc.setKycNo(no("KYC"));
        kyc.setMerchantNo(merchantNo);
        kyc.setMerchantName(merchantName == null || merchantName.isBlank() ? merchantNo : merchantName);
        kyc.setBizType(bizType == null || bizType.isBlank() ? "ECOMMERCE" : bizType);
        kyc.setCountry(country == null || country.isBlank() ? "CN" : country);
        kyc.setDocsOk(docsOk ? 1 : 0);
        kyc.setUboCount(Math.max(uboCount, 0));
        kyc.setStatus("PENDING");
        kyc.setSubmittedAt(LocalDateTime.now());
        kycs.insert(kyc);
        return kyc;
    }

    /** KYC 列表。 */
    public List<MerchantKyc> listKyc(String status, int limit) {
        return kycs.listRecent(status, Math.min(Math.max(limit, 1), 200));
    }

    /**
     * 审核：通过时定风险等级，驳回必须写原因。
     *
     * @param kycNo      审核单号
     * @param approve    是否通过
     * @param riskLevel  LOW / MEDIUM / HIGH，通过时必填
     * @param remark     审核意见
     * @param reviewer   审核人
     * @return 审核后的单据
     */
    @Transactional
    public MerchantKyc reviewKyc(String kycNo, boolean approve, String riskLevel, String remark, String reviewer) {
        MerchantKyc kyc = kycs.findByKycNo(kycNo)
                .orElseThrow(() -> new BizException("审核单不存在：" + kycNo));
        if (!"PENDING".equals(kyc.getStatus())) {
            throw new BizException("该单已审核完成：" + kyc.getStatus());
        }
        if (approve && (kyc.getDocsOk() == null || kyc.getDocsOk() != 1)) {
            throw new BizException("材料不齐全，不能通过");
        }
        if (!approve && (remark == null || remark.isBlank())) {
            throw new BizException("驳回必须填写原因");
        }
        kyc.setStatus(approve ? "APPROVED" : "REJECTED");
        kyc.setRiskLevel(approve ? (riskLevel == null || riskLevel.isBlank() ? "MEDIUM" : riskLevel) : null);
        kyc.setReviewRemark(remark);
        kyc.setReviewer(reviewer == null || reviewer.isBlank() ? "system" : reviewer);
        kyc.setReviewedAt(LocalDateTime.now());
        kycs.updateById(kyc);
        return kyc;
    }

    /**
     * 名单筛查：三类名单各出一条记录。
     *
     * @param subjectType MERCHANT / CUSTOMER
     * @param subjectRef  主体编号
     * @param subjectName 主体名称，含 SANCTION / PEP / ADVERSE 关键词会命中对应名单
     * @return 三条筛查记录
     */
    @Transactional
    public List<AmlScreening> screen(String subjectType, String subjectRef, String subjectName) {
        if (subjectRef == null || subjectRef.isBlank()) {
            throw new BizException("主体编号不能为空");
        }
        String type = subjectType == null || subjectType.isBlank() ? "MERCHANT" : subjectType.toUpperCase(Locale.ROOT);
        String name = subjectName == null ? "" : subjectName;
        String upper = name.toUpperCase(Locale.ROOT);
        List<AmlScreening> out = new java.util.ArrayList<>();
        out.add(build(type, subjectRef, name, "SANCTION", upper.contains("SANCTION"), "OFAC SDN List"));
        out.add(build(type, subjectRef, name, "PEP", upper.contains("PEP"), "World-Check PEP"));
        out.add(build(type, subjectRef, name, "ADVERSE", upper.contains("ADVERSE"), "Adverse Media"));
        out.forEach(screenings::insert);
        return out;
    }

    /** 筛查记录。 */
    public List<AmlScreening> listScreenings(String status, int limit) {
        return screenings.listRecent(status, Math.min(Math.max(limit, 1), 200));
    }

    private AmlScreening build(String subjectType, String ref, String name, String listType,
                               boolean hit, String listName) {
        AmlScreening s = new AmlScreening();
        s.setScreenNo(no("SCR"));
        s.setSubjectType(subjectType);
        s.setSubjectRef(ref);
        s.setSubjectName(name);
        s.setListType(listType);
        s.setMatched(hit ? 1 : 0);
        s.setMatchScore(hit ? 95 : ThreadLocalRandom.current().nextInt(20));
        s.setListName(hit ? listName : null);
        s.setStatus(hit ? "HIT" : "CLEAR");
        return s;
    }

    /**
     * 单号生成：前缀 + 秒级时间 + 三位随机，够演示又不至于撞号。
     *
     * @param prefix 前缀
     * @return 单号
     */
    private String no(String prefix) {
        return prefix + LocalDateTime.now().format(TS)
                + String.format("%03d", ThreadLocalRandom.current().nextInt(1000));
    }
}