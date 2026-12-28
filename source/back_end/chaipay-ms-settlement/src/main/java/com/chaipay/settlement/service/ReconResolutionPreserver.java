package com.chaipay.settlement.service;

import com.chaipay.settlement.entity.BankReconDiff;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 对账重跑保护：重拉同一份银行文件时，运营已人工核销的结论不能被「先删后重建」冲掉。
 *
 * <p>做法不是简单跳过删除——文件内容可能变了，差异必须按最新文件重新算；而是把旧文件里
 * 已 RESOLVED 的差异按业务键留一份快照，新差异算完后按同键恢复状态与核实结论。
 * 键取 (差异类型, 业务单号, 文件内序号)：金额变化会重新暴露为差异，但人工对「哪一笔」的结论不丢。
 *
 * <p>纯静态逻辑、不碰数据库，便于用行为测试锁住「重跑不丢结论」这条口径。
 */
public final class ReconResolutionPreserver {

    private ReconResolutionPreserver() {
    }

    /** 已核销差异的业务键。 */
    public static String key(BankReconDiff diff) {
        String diffType = diff.getDiffType() == null ? "" : diff.getDiffType();
        String refNo = diff.getRefNo() == null ? "" : diff.getRefNo();
        Integer seq = diff.getSeq();
        return diffType + "|" + refNo + "|" + (seq == null ? "" : seq);
    }

    /** 把已人工核销的差异按业务键建索引；未核销的不进索引，重跑后重新暴露。 */
    public static Map<String, BankReconDiff> indexResolved(List<BankReconDiff> previous) {
        Map<String, BankReconDiff> resolved = new HashMap<>();
        if (previous == null) {
            return resolved;
        }
        for (BankReconDiff diff : previous) {
            if (diff != null && "RESOLVED".equalsIgnoreCase(diff.getStatus())) {
                resolved.putIfAbsent(key(diff), diff);
            }
        }
        return resolved;
    }

    /**
     * 对本次重算出的差异应用历史核销结论，返回同一列表便于链式处理。
     *
     * <p>命中已核销键时：状态恢复 RESOLVED，核实结论保留（新备注附在旧结论之后，避免覆盖人工说明），
     * 并记录一条「重跑沿用」标记，让运营能看出这条不是本轮新核销的。
     *
     * @param resolvedSnapshot 旧文件已核销差异索引，可空
     * @param fresh            本次重算出的差异
     * @return 应用保护后的差异列表
     */
    public static List<BankReconDiff> apply(Map<String, BankReconDiff> resolvedSnapshot,
                                            List<BankReconDiff> fresh) {
        if (resolvedSnapshot == null || resolvedSnapshot.isEmpty() || fresh == null) {
            return fresh;
        }
        for (BankReconDiff diff : fresh) {
            BankReconDiff old = resolvedSnapshot.get(key(diff));
            if (old == null) {
                continue;
            }
            diff.setStatus("RESOLVED");
            String oldRemark = old.getRemark();
            String newRemark = diff.getRemark();
            if (oldRemark != null && !oldRemark.isBlank()) {
                diff.setRemark(newRemark == null || newRemark.isBlank()
                        ? oldRemark + "（重跑沿用）"
                        : oldRemark + "（重跑沿用）；本轮：" + newRemark);
            } else if (newRemark != null) {
                diff.setRemark(newRemark + "（重跑沿用）");
            }
        }
        return fresh;
    }
}
