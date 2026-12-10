package com.chaipay.spi.counterparty;

/**
 * 监管报送：反洗钱可疑交易报告与跨境收支申报，按监管口径生成报文并留存回执。
 */
public interface RegulatoryReportPort {

    /** 报送可疑交易，返回回执号。 */
    String submitAml(AmlReport report);

    /** 报送跨境收支申报批次。 */
    String submitDeclaration(DeclarationBatch batch);

    record AmlReport(String caseNo, String subjectName, String summary, long amountMinor, String currency) {
    }

    record DeclarationBatch(String batchNo, String period, String direction, int itemCount) {
    }
}
