package com.chaipay.common.enums;

/**
 * 领域枚举集中定义。持久化统一使用 EnumType.STRING，避免序号漂移。
 */
public final class Enums {

    private Enums() {
    }

    /** 支付意图：商户视角的一笔收款，重试只新增 attempt，不改 intent。 */
    public enum PaymentStatus {
        CREATED, AUTHORIZING, AUTHORIZED, CAPTURED, PARTIALLY_REFUNDED, REFUNDED, CANCELED, FAILED
    }

    /** 单次渠道尝试：一次授权请求对应一条，失败可再发一条。 */
    public enum AttemptStatus {
        SUCCEEDED, DECLINED, TIMEOUT_UNKNOWN, PENDING_3DS, PENDING_PAY, ERROR
    }

    public enum ChannelType {
        CARD_ACQUIRER, LOCAL_WALLET, BANK_RAIL
    }

    public enum AccountType {
        ASSET, LIABILITY, REVENUE, EXPENSE
    }

    public enum Direction {
        DEBIT, CREDIT
    }

    public enum ReconStatus {
        MATCHED, MISSING_IN_CHANNEL, MISSING_INTERNAL, AMOUNT_MISMATCH, FEE_MISMATCH, RESOLVED
    }

    public enum DisputeStatus {
        WARNING, CHARGEBACK_OPENED, EVIDENCE_SUBMITTED, WON, LOST, ACCEPTED
    }

    public enum SettlementStatus {
        CREATED, PAID, FAILED
    }

    public enum RefundStatus {
        CREATED, SUCCEEDED, FAILED
    }

    public enum RiskDecision {
        PASS, STEP_UP, REJECT
    }

    public enum RouteStrategy {
        BALANCED, COST_FIRST, SUCCESS_RATE_FIRST, PRIORITY_FIRST
    }

    public enum LedgerBizType {
        CAPTURE, REFUND, CHANNEL_SETTLEMENT, MERCHANT_PAYOUT, DISPUTE, FX_CONVERSION,
        /** 余额充值入金：借备付金、贷用户负债 */
        ACCOUNT_RECHARGE,
        /** 余额支付：用户负债转商户待清算负债 */
        ACCOUNT_PAY,
        /** 提现出款：负债减少，手续费确认收入 */
        ACCOUNT_WITHDRAW
    }

    /** 账户主体：买家钱包、商户结算、平台待清算 */
    public enum AccountOwnerType {
        BUYER, MERCHANT, PLATFORM
    }

    public enum PayAccountStatus {
        ACTIVE, FROZEN, CLOSED
    }
}
