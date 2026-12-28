package com.chaipay.settlement;

import com.chaipay.common.enums.Enums;
import com.chaipay.settlement.entity.ClearingFile;
import com.chaipay.settlement.entity.SettlementBatch;
import com.chaipay.settlement.repository.ClearingFileRepository;
import com.chaipay.settlement.service.ClearingFileService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** F-008：清算文件三段 SENT → DELIVERED → ACKED，文件号与批次号同名且幂等。 */
class ClearingFileLifecycleTest {

    private ClearingFileRepository files;
    private ClearingFileService service;
    private SettlementBatch batch;

    @BeforeEach
    void setUp() {
        files = mock(ClearingFileRepository.class);
        service = new ClearingFileService(files);
        batch = new SettlementBatch();
        batch.setBatchNo("STL20261225-VISA-CNY");
        batch.setChannelCode("VISA");
        batch.setSettleDate(LocalDate.of(2026, 12, 25));
        batch.setCurrency("CNY");
        batch.setNetMinor(98000L);
        batch.setItemCount(12);
        batch.setStatus(Enums.SettlementStatus.CONFIRMED);
    }

    @Test
    void 下发后文件号与批次同名且进入SENT() {
        when(files.findByFileNo(batch.getBatchNo())).thenReturn(Optional.empty());

        ClearingFile file = service.dispatch(batch);

        assertEquals(batch.getBatchNo(), file.getFileNo(), "文件号与批次号同名，银行侧可追溯");
        assertEquals("SETTLE", file.getFileType());
        assertEquals("SENT", file.deliveryStage());
        assertEquals(ClearingFile.PENDING, file.getParseStatus());
        assertEquals(12, file.getRecordCount());
        assertEquals(98000L, file.getTotalAmountMinor());
        verify(files).insert(any(ClearingFile.class));
    }

    @Test
    void 重复下发幂等不新增文件() {
        ClearingFile existing = new ClearingFile();
        existing.setFileNo(batch.getBatchNo());
        when(files.findByFileNo(batch.getBatchNo())).thenReturn(Optional.of(existing));

        assertEquals(existing, service.dispatch(batch));
        verify(files, never()).insert(any(ClearingFile.class));
    }

    @Test
    void 银行入账成功一次补齐三段并回填回执() {
        when(files.findByFileNo(batch.getBatchNo())).thenReturn(Optional.empty());
        // dispatch 插入后再查返回同一对象，模拟库内可读
        org.mockito.Mockito.when(files.findByFileNo(batch.getBatchNo())).thenAnswer(inv -> Optional.empty());

        ClearingFile created = service.dispatch(batch);
        when(files.findByFileNo(batch.getBatchNo())).thenReturn(Optional.of(created));

        service.deliver(batch.getBatchNo());
        assertEquals("DELIVERED", created.deliveryStage());

        ClearingFile acked = service.acknowledge(batch.getBatchNo(), "BANK-RECEIPT-1");
        assertEquals("ACKED", acked.deliveryStage());
        assertEquals("BANK-RECEIPT-1", acked.getFileMd5());
        assertNotNull(acked.getParsedAt());
    }

    @Test
    void 重复回执不覆盖首次凭证() {
        ClearingFile file = new ClearingFile();
        file.setFileNo(batch.getBatchNo());
        file.setParseStatus(ClearingFile.PARSED);
        file.setFileMd5("FIRST");
        when(files.findByFileNo(batch.getBatchNo())).thenReturn(Optional.of(file));

        ClearingFile again = service.acknowledge(batch.getBatchNo(), "SECOND");

        assertEquals("FIRST", again.getFileMd5(), "首次回执凭证不能被覆盖");
        verify(files, never()).updateById(any(ClearingFile.class));
    }

    @Test
    void 已失败文件不能确认回执() {
        ClearingFile file = new ClearingFile();
        file.setFileNo(batch.getBatchNo());
        file.setParseStatus(ClearingFile.FAILED);
        when(files.findByFileNo(batch.getBatchNo())).thenReturn(Optional.of(file));

        assertThrows(com.chaipay.common.exception.BizException.class,
                () -> service.acknowledge(batch.getBatchNo(), "X"));
    }

    @Test
    void onBankCredited一次成链() {
        when(files.findByFileNo(batch.getBatchNo())).thenReturn(Optional.empty());
        ClearingFile created = service.dispatch(batch);
        when(files.findByFileNo(batch.getBatchNo())).thenReturn(Optional.of(created));

        ClearingFile result = service.onBankCredited(batch, "ACK-MD5");

        assertEquals("ACKED", result.deliveryStage());
        verify(files, times(1)).insert(any(ClearingFile.class));
    }
}
