package com.chaipay.spi.counterparty;

/**
 * 跨境税务代扣：欧盟 IOSS、英国 VAT、澳新 GST 等按目的地规则算税，在结算前扣缴。
 */
public interface TaxWithholdingPort {

    /** 按目的地与商品类型算税。 */
    TaxAmount calculate(TaxRequest request);

    /** 代缴并取回执。 */
    String remit(TaxRemittance remittance);

    record TaxRequest(String country, String productType, long amountMinor, String currency,
                      String taxId) {
    }

    record TaxAmount(long taxMinor, String currency, String ruleRef) {
    }

    record TaxRemittance(String period, String country, long taxMinor, String currency) {
    }
}
