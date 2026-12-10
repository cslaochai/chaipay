package com.chaipay.spi.counterparty;

import java.time.LocalDate;
import java.util.List;

/**
 * 银行流水与对账文件：走 SFTP 或银行 API 取余额、明细、回单，喂给对账批。
 */
public interface BankStatementPort {

    /** 取某日流水明细。 */
    List<StatementLine> fetchStatement(String bankAccountNo, LocalDate businessDate);

    /** 取原始对账文件，落 recon_file 留档。 */
    byte[] fetchFile(String bankAccountNo, String fileName);

    record StatementLine(String bankRefNo, long amountMinor, String currency, String direction,
                         String counterparty, String memo) {
    }
}
