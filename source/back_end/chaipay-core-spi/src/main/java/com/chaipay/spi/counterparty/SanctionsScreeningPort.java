package com.chaipay.spi.counterparty;

import java.util.List;

/**
 * 制裁与 PEP 筛查：新主体与每笔跨境收付款都过一遍名单，命中即挂起等人工复核。
 */
public interface SanctionsScreeningPort {

    /** 筛查一个主体或一笔交易。 */
    ScreeningResult screen(ScreeningRequest request);

    record ScreeningRequest(String subjectType, String name, String country, String documentNo,
                            String amountMinor, String currency) {
    }

    record ScreeningResult(String result, List<String> listNames, double score) {
    }
}
