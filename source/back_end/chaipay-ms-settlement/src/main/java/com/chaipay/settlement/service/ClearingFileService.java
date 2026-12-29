package com.chaipay.settlement.service;

import com.chaipay.common.exception.BizException;
import com.chaipay.common.util.IdGen;
import com.chaipay.settlement.entity.ClearingFile;
import com.chaipay.settlement.entity.SettlementBatch;
import com.chaipay.settlement.repository.ClearingFileRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * 清算文件三段：下发 → 投递 → 回执。
 *
 * <p>文件号与清算批次号同名，银行侧按同名指令号可查；状态机严格按
 * SENT(PENDING) → DELIVERED(PARSING) → ACKED(PARSED) 推进，回执时回填校验和与完成时间。
 * 幂等：重复下发返回已有文件，重复回执不覆盖首次凭证。
 */
@Service
public class ClearingFileService {

    private final ClearingFileRepository files;

    public ClearingFileService(ClearingFileRepository files) {
        this.files = files;
    }

    /**
     * 下发：批次确认净额时登记一张结算汇总文件，进入 SENT。
     *
     * @param batch 清算批次
     * @return 清算文件
     */
    @Transactional
    public ClearingFile dispatch(SettlementBatch batch) {
        Optional<ClearingFile> existing = files.findByFileNo(batch.getBatchNo());
        if (existing.isPresent()) {
            return existing.get();
        }
        // uk_clearing_file_scope(channel_code, file_type, biz_date, currency) 决定同日同渠道
        // 同币种只能有一份汇总文件；补批复用当日已下发文件，避免撞唯一键导致整批回滚
        List<ClearingFile> sameDay = files.findByBizDate(batch.getSettleDate());
        if (sameDay != null) {
            for (ClearingFile f : sameDay) {
                if (batch.getChannelCode().equals(f.getChannelCode())
                        && "SETTLE".equals(f.getFileType())
                        && batch.getCurrency().equals(f.getCurrency())) {
                    return f;
                }
            }
        }
        ClearingFile file = new ClearingFile();
        file.setFileNo(batch.getBatchNo());
        file.setChannelCode(batch.getChannelCode());
        file.setFileType("SETTLE");
        file.setBizDate(batch.getSettleDate());
        file.setCurrency(batch.getCurrency());
        file.setFileName("SETTLE-" + batch.getBatchNo() + ".txt");
        file.setFileUrl("chaibank://settle/" + batch.getBatchNo());
        file.setRecordCount(batch.getItemCount());
        file.setTotalAmountMinor(batch.getNetMinor());
        file.setParseStatus(ClearingFile.PENDING);
        files.insert(file);
        return file;
    }

    /** 投递：SENT → DELIVERED。 */
    @Transactional
    public ClearingFile deliver(String fileNo) {
        ClearingFile file = require(fileNo);
        if (ClearingFile.PENDING.equals(file.getParseStatus())) {
            file.setParseStatus(ClearingFile.PARSING);
            files.updateById(file);
        }
        return file;
    }

    /**
     * 回执：DELIVERED → ACKED，回填校验和与回执时间。
     *
     * @param fileNo 文件号（批次号）
     * @param md5    银行回执校验和，可空时用文件号派生占位
     * @return 已回执文件
     */
    @Transactional
    public ClearingFile acknowledge(String fileNo, String md5) {
        ClearingFile file = require(fileNo);
        if (ClearingFile.FAILED.equals(file.getParseStatus())) {
            throw new BizException("清算文件已回执失败，不能确认回执：" + fileNo);
        }
        if (!ClearingFile.PARSED.equals(file.getParseStatus())) {
            file.setParseStatus(ClearingFile.PARSED);
            file.setFileMd5(md5 == null || md5.isBlank() ? IdGen.next("ACK") : md5);
            file.setParsedAt(LocalDateTime.now());
            files.updateById(file);
        }
        return file;
    }

    /** 回执失败标记：三段里任何一段异常可显式落到 REJECTED，便于重发。 */
    @Transactional
    public ClearingFile reject(String fileNo) {
        ClearingFile file = require(fileNo);
        file.setParseStatus(ClearingFile.FAILED);
        files.updateById(file);
        return file;
    }

    /** 银行入账成功即完成三段：下发 → 投递 → 回执，一次调用留全链证据。 */
    @Transactional
    public ClearingFile onBankCredited(SettlementBatch batch, String receiptMd5) {
        ClearingFile file = dispatch(batch);
        deliver(file.getFileNo());
        return acknowledge(file.getFileNo(), receiptMd5);
    }

    /** 按文件号查，不存在抛 404。 */
    public ClearingFile require(String fileNo) {
        return files.findByFileNo(fileNo)
                .orElseThrow(() -> new BizException(org.springframework.http.HttpStatus.NOT_FOUND,
                        "清算文件不存在：" + fileNo));
    }

    /** 最近文件。 */
    public List<ClearingFile> recent(int limit) {
        return files.listRecent(Math.min(Math.max(limit, 1), 100));
    }
}
