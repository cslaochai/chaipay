package com.chaipay.channel.adapter;

/**
 * 渠道请求：适配层的最小入参集合，只放渠道真正需要的字段，不带任何本系统实体，
 * 这样换渠道时不需要跟着改实体。
 *
 * <p>卡号与有效期只在本次调用内使用，不落库；库里只留 BIN 与掩码，
 * 与真实收单「卡号不进商户库」的口径一致。
 *
 * @param attemptNo     单次尝试号，透传为上游幂等键
 * @param intentNo      支付意图号
 * @param merchantNo    商户号
 * @param amountMinor   金额，最小货币单位
 * @param currency      交易币种，ISO 4217
 * @param country       交易发生国家，ISO 3166
 * @param paymentMethod 支付方式，如 CARD / WALLET
 * @param cardBin       卡 BIN，仅卡交易有值
 * @param merchantName  商户名称，部分渠道用于风控校验
 * @param cardNo        卡号明文，仅卡交易且走真实发卡行时有值
 * @param expiry        有效期 MMYY，仅卡交易有值
 * @param ecom          是否电商（无卡）交易，决定发卡行是否强制 3DS
 */
public record ChannelRequest(String attemptNo, String intentNo, String merchantNo,
                             long amountMinor, String currency, String country,
                             String paymentMethod, String cardBin, String merchantName,
                             String cardNo, String expiry, boolean ecom) {

    /** 不带卡要素的请求：钱包、银行代扣等。 */
    public ChannelRequest(String attemptNo, String intentNo, String merchantNo,
                          long amountMinor, String currency, String country,
                          String paymentMethod, String cardBin, String merchantName) {
        this(attemptNo, intentNo, merchantNo, amountMinor, currency, country,
                paymentMethod, cardBin, merchantName, null, null, false);
    }
}