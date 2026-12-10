package com.chaipay.spi.counterparty;

/**
 * 身份与工商核验：证件 OCR、活体、护照核验、企业工商与股权穿透，产出 KYC/KYB 结论供人工复核。
 */
public interface KycProviderPort {

    /** 自然人核验。 */
    IndividualResult verifyIndividual(IndividualCheck check);

    /** 企业核验与 UBO 穿透。 */
    CompanyResult verifyCompany(CompanyCheck check);

    record IndividualCheck(String name, String documentType, String documentNo, String country,
                           String faceImageRef) {
    }

    record IndividualResult(String result, double score, String documentNo) {
    }

    record CompanyCheck(String companyName, String registrationNo, String country) {
    }

    record CompanyResult(String result, String registrationNo, java.util.List<String> uboNames) {
    }
}
