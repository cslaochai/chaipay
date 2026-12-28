package com.chaipay.settlement;

import com.chaipay.common.exception.BizException;
import com.chaipay.settlement.entity.BankReconDiff;
import com.chaipay.settlement.repository.BankReconDiffRepository;
import com.chaipay.settlement.service.ReconPayoutGuard;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** F-010：银行对账还有未决差异时，禁止出款；无差异放行。 */
class ReconPayoutGuardTest {

    private BankReconDiffRepository diffs;
    private ReconPayoutGuard guard;

    @BeforeEach
    void setUp() {
        diffs = mock(BankReconDiffRepository.class);
        guard = new ReconPayoutGuard(diffs);
    }

    private BankReconDiff open(String type, String ref, Integer seq) {
        BankReconDiff d = new BankReconDiff();
        d.setFileNo("BF1");
        d.setDiffType(type);
        d.setRefNo(ref);
        d.setSeq(seq);
        d.setStatus("OPEN");
        return d;
    }

    @Test
    void 无对账文件与无未决差异时放行() {
        when(diffs.listOpen()).thenReturn(List.of());
        assertDoesNotThrow(() -> guard.assertPayoutAllowed("M1", "CNY"));
    }

    @Test
    void 仓储返回null也按放行处理() {
        when(diffs.listOpen()).thenReturn(null);
        assertDoesNotThrow(() -> guard.assertPayoutAllowed("M1", "CNY"));
    }

    @Test
    void 存在未决差异时拒绝并列出差异单号() {
        when(diffs.listOpen()).thenReturn(List.of(open("AMOUNT_DIFF", "STL1", 3)));

        BizException ex = assertThrows(BizException.class,
                () -> guard.assertPayoutAllowed("M1", "CNY"));

        assertTrue(ex.getMessage().contains("对账未通过"));
        assertTrue(ex.getMessage().contains("STL1"));
        assertTrue(ex.getMessage().contains("AMOUNT_DIFF"));
    }

    @Test
    void 差异较多时截断提示但仍给出总数() {
        when(diffs.listOpen()).thenReturn(List.of(
                open("BANK_ONLY", "A", 1), open("BANK_ONLY", "B", 2),
                open("BANK_ONLY", "C", 3), open("BANK_ONLY", "D", 4),
                open("BANK_ONLY", "E", 5), open("BANK_ONLY", "F", 6),
                open("BANK_ONLY", "G", 7)));

        BizException ex = assertThrows(BizException.class,
                () -> guard.assertPayoutAllowed("M1", "USD"));

        assertTrue(ex.getMessage().contains("共 7 条"));
        assertTrue(ex.getMessage().contains("M1 USD"));
    }

    @Test
    void 无单号差异用文件号与序号兜底提示() {
        when(diffs.listOpen()).thenReturn(List.of(open("BANK_ONLY", null, 9)));

        BizException ex = assertThrows(BizException.class,
                () -> guard.assertPayoutAllowed("M2", "CNY"));

        assertTrue(ex.getMessage().contains("BF1#9"));
    }
}
