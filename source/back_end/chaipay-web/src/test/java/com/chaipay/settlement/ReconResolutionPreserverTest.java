package com.chaipay.settlement;

import com.chaipay.settlement.entity.BankReconDiff;
import com.chaipay.settlement.service.ReconResolutionPreserver;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** F-010：重跑银行对账文件，运营已人工核销的结论不能被冲掉。 */
class ReconResolutionPreserverTest {

    private BankReconDiff diff(String type, String ref, Integer seq, String status, String remark) {
        BankReconDiff d = new BankReconDiff();
        d.setFileNo("BF1");
        d.setDiffType(type);
        d.setRefNo(ref);
        d.setSeq(seq);
        d.setStatus(status);
        d.setRemark(remark);
        d.setBankAmountMinor(1000L);
        d.setInternalAmountMinor(900L);
        d.setDiffMinor(100L);
        return d;
    }

    @Test
    void 已核销差异按业务键建索引且未核销不进索引() {
        List<BankReconDiff> old = List.of(
                diff("AMOUNT_DIFF", "STL1", 3, "RESOLVED", "手续费差异，已确认"),
                diff("BANK_ONLY", "PYO9", 7, "OPEN", ""),
                diff("PLATFORM_ONLY", "STL2", null, "RESOLVED", "在途，次日到账"));

        Map<String, BankReconDiff> index = ReconResolutionPreserver.indexResolved(old);

        assertEquals(2, index.size());
        assertTrue(index.containsKey("AMOUNT_DIFF|STL1|3"));
        assertTrue(index.containsKey("PLATFORM_ONLY|STL2|"));
        assertFalse(index.containsKey("BANK_ONLY|PYO9|7"));
    }

    @Test
    void 重跑后同键差异恢复为已核销且保留人工结论() {
        Map<String, BankReconDiff> snapshot = ReconResolutionPreserver.indexResolved(List.of(
                diff("AMOUNT_DIFF", "STL1", 3, "RESOLVED", "手续费差异，已确认")));
        BankReconDiff fresh = diff("AMOUNT_DIFF", "STL1", 3, "OPEN", "金额不符（平台单状态 PAID）");

        ReconResolutionPreserver.apply(snapshot, List.of(fresh));

        assertEquals("RESOLVED", fresh.getStatus());
        assertTrue(fresh.getRemark().contains("手续费差异，已确认"));
        assertTrue(fresh.getRemark().contains("重跑沿用"));
        assertEquals(100L, fresh.getDiffMinor(), "金额按最新文件重算，不沿用旧金额");
    }

    @Test
    void 新出现的差异保持OPEN不被误核销() {
        Map<String, BankReconDiff> snapshot = ReconResolutionPreserver.indexResolved(List.of(
                diff("AMOUNT_DIFF", "STL1", 3, "RESOLVED", "已确认")));
        BankReconDiff newLine = diff("BANK_ONLY", "PYO77", 9, "OPEN", "银行有、平台无该业务单号");
        BankReconDiff changedSeq = diff("AMOUNT_DIFF", "STL1", 4, "OPEN", "另一笔差异");

        ReconResolutionPreserver.apply(snapshot, List.of(newLine, changedSeq));

        assertEquals("OPEN", newLine.getStatus());
        assertEquals("OPEN", changedSeq.getStatus(), "同单号不同序号是另一笔，不能套用旧结论");
    }

    @Test
    void 无历史核销时全部差异保持OPEN() {
        BankReconDiff fresh = diff("BANK_ONLY", "PYO1", 1, "OPEN", "无单号");
        ReconResolutionPreserver.apply(Map.of(), List.of(fresh));
        assertEquals("OPEN", fresh.getStatus());
    }

    @Test
    void 空快照或空列表不抛异常() {
        ReconResolutionPreserver.apply(null, null);
        ReconResolutionPreserver.apply(Map.of(), null);
        ReconResolutionPreserver.apply(null, List.of(diff("BANK_ONLY", "X", 1, "OPEN", "")));
    }
}
