package com.chaipay.settlement;

import com.chaipay.settlement.entity.SettlementStatement;
import com.chaipay.settlement.repository.SettlementStatementRepository;
import com.chaipay.settlement.service.SettlementStatementService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** F-011：结算单口径冻结且幂等，复核确认幂等。 */
class SettlementStatementFreezeTest {

    private SettlementStatementRepository repo;
    private SettlementStatementService service;
    private static final String KEY = "STL1:M1:CNY";

    @BeforeEach
    void setUp() {
        repo = mock(SettlementStatementRepository.class);
        service = new SettlementStatementService(repo);
        when(repo.listRecent(1000)).thenReturn(List.of());
    }

    @Test
    void 生成结算单冻结周期与净额() {
        SettlementStatement s = service.freeze(KEY, "M1", LocalDate.of(2026, 12, 1),
                LocalDate.of(2026, 12, 7), "CNY", 50000L);

        assertEquals("M1", s.getMerchantNo());
        assertEquals(50000L, s.getNetMinor());
        assertEquals(SettlementStatement.GENERATED, s.getStatus());
        assertEquals(LocalDate.of(2026, 12, 1), s.getPeriodStart());
        assertEquals("CNY", s.getCurrency());
        verify(repo).insert(any(SettlementStatement.class));
    }

    @Test
    void 同键重复生成返回原单不改口径() {
        SettlementStatement old = new SettlementStatement();
        old.setStatementNo("ST-" + KEY + "-ABC");
        old.setNetMinor(50000L);
        old.setStatus(SettlementStatement.GENERATED);
        when(repo.listRecent(1000)).thenReturn(List.of(old));

        // 用不同净额再次冻结，应返回历史原单
        SettlementStatement again = service.freeze(KEY, "M1", LocalDate.of(2026, 12, 1),
                LocalDate.of(2026, 12, 7), "CNY", 99999L);

        assertEquals(old, again);
        assertEquals(50000L, again.getNetMinor(), "历史口径冻结，不随新净额变动");
        verify(repo, never()).insert(any(SettlementStatement.class));
    }

    @Test
    void 复核确认幂等() {
        SettlementStatement s = new SettlementStatement();
        s.setStatementNo("ST-" + KEY + "-ABC");
        s.setStatus(SettlementStatement.GENERATED);
        when(repo.findByStatementNo("ST-" + KEY + "-ABC")).thenReturn(Optional.of(s));

        service.confirm("ST-" + KEY + "-ABC");
        assertEquals(SettlementStatement.CONFIRMED, s.getStatus());
        service.confirm("ST-" + KEY + "-ABC");
        verify(repo, org.mockito.Mockito.times(1)).updateById(any(SettlementStatement.class));
    }

    @Test
    void 确认不存在的结算单报错() {
        when(repo.findByStatementNo("ST-X")).thenReturn(Optional.empty());
        assertThrows(com.chaipay.common.exception.BizException.class, () -> service.confirm("ST-X"));
    }
}
