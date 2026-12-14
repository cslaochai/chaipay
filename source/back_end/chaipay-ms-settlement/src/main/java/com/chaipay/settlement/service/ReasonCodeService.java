package com.chaipay.settlement.service;

import com.chaipay.settlement.entity.ReasonCode;
import com.chaipay.settlement.repository.ReasonCodeRepository;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 差错码翻译：渠道码 / 卡组织码 → 平台统一码。
 *
 * <p>翻不出来不报错，返回「未知码」描述，让调用方仍然能把原始码落库，
 * 事后补字典再回溯，不至于因为缺一条码把业务卡死。
 */
@Service
public class ReasonCodeService {

    private final ReasonCodeRepository codes;

    public ReasonCodeService(ReasonCodeRepository codes) {
        this.codes = codes;
    }

    /** 码字典列表。 */
    public List<ReasonCode> list(String scope) {
        return codes.listByScope(scope);
    }

    /**
     * 翻译一条来源码。
     *
     * @param source     来源系统，如 CHAIBANK
     * @param sourceCode 原始码，如 R01
     * @return 平台码与说明
     */
    public Translation translate(String source, String sourceCode) {
        if (source == null || sourceCode == null || sourceCode.isBlank()) {
            return new Translation(null, "UNKNOWN", "未知差错", "未提供差错码，按未知处理", "核对渠道报文");
        }
        return codes.findBySourceAndSourceCode(source, sourceCode.trim())
                .map(c -> new Translation(c.getCode(), c.getSource(), c.getTitle(),
                        c.getDescription(), c.getAdvice()))
                .orElseGet(() -> new Translation(null, source, "未登记差错码 " + sourceCode,
                        "平台字典里还没有 " + source + " 的 " + sourceCode + "，建议补录",
                        "先按原始码人工核查，再补字典"));
    }

    /**
     * 一句话描述：出款退票、拒付原因直接落这一句。
     *
     * @param source     来源系统
     * @param sourceCode 原始码
     * @return 形如「R01 账户名与账号不符」
     */
    public String describe(String source, String sourceCode) {
        if (sourceCode == null || sourceCode.isBlank()) {
            return "未提供差错码";
        }
        return codes.findBySourceAndSourceCode(source, sourceCode.trim())
                .map(c -> c.getSourceCode() + " " + c.getTitle())
                .orElse(sourceCode + " 未登记差错码");
    }

    /**
     * 翻译结果。
     *
     * @param platformCode 平台码，翻不出来为 null
     * @param source       来源系统
     * @param title        中文标题
     * @param description  说明
     * @param advice       处置建议
     */
    public record Translation(String platformCode, String source, String title,
                              String description, String advice) {
    }
}