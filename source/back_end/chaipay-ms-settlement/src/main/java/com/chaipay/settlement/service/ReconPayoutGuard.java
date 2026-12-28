package com.chaipay.settlement.service;

import com.chaipay.common.exception.BizException;
import com.chaipay.settlement.entity.BankReconDiff;
import com.chaipay.settlement.repository.BankReconDiffRepository;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.StringJoiner;

/**
 * 出款对账门禁：银行对账还有未决差异时，不允许把钱打出去。
 *
 * <p>口径来自「清算不看对账结果」这条断链：真实机构是「先对平账、再出款」，
 * 顺序不能颠倒。守卫放在出款单复核通过（真正记账并提交银行）之前，
 * 而不是只挂在某个页面按钮上，保证任何入口都无法绕过。
 *
 * <p>演示库没有拉取过对账文件时 {@code listOpen()} 为空，门禁放行，不破坏本地演示。
 */
@Component
public class ReconPayoutGuard {

    /** 错误里最多列出几条差异单号，避免把整张差异表拼进异常消息。 */
    private static final int MAX_HINT = 5;

    private final BankReconDiffRepository diffs;

    public ReconPayoutGuard(BankReconDiffRepository diffs) {
        this.diffs = diffs;
    }

    /**
     * 断言当前允许出款，存在未决对账差异时抛业务异常并给出差异单号。
     *
     * @param merchantNo 商户号，仅用于错误信息
     * @param currency   币种，仅用于错误信息
     */
    public void assertPayoutAllowed(String merchantNo, String currency) {
        List<BankReconDiff> open = diffs.listOpen();
        if (open == null || open.isEmpty()) {
            return;
        }
        StringJoiner hint = new StringJoiner("、");
        for (int i = 0; i < Math.min(MAX_HINT, open.size()); i++) {
            BankReconDiff diff = open.get(i);
            String ref = diff.getRefNo() == null || diff.getRefNo().isBlank()
                    ? diff.getFileNo() + "#" + diff.getSeq() : diff.getRefNo();
            hint.add(diff.getDiffType() + ":" + ref);
        }
        if (open.size() > MAX_HINT) {
            hint.add("等共 " + open.size() + " 条");
        }
        throw new BizException("对账未通过，存在 " + open.size() + " 条未决差异，禁止出款（商户 "
                + merchantNo + " " + currency + "）：" + hint);
    }
}
