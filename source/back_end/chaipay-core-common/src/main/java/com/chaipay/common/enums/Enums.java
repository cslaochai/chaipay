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
        /** 批次已生成，明细齐，尚未与渠道确认净额。 */
        CREATED,
        /** 已确认净额，等银行把净额打进备付金户。 */
        CONFIRMED,
        /** 银行已入账，平台尚未记账（记账失败可重试，不会重复进钱）。 */
        BANK_CREDITED,
        /** 平台记账完成，商户待结算可结。 */
        PAID,
        /** 银行入账或记账失败，等重试或人工处理。 */
        FAILED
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
        ACCOUNT_WITHDRAW,
        /** 保证金留存：商户待结算转入保证金，可打款减少但债务仍在 */
        RESERVE_HOLD,
        /** 保证金释放：留存到期或人工解冻，转回商户待结算 */
        RESERVE_RELEASE
    }

    /** 账户主体：买家钱包、商户结算、平台待清算 */
    public enum AccountOwnerType {
        BUYER, MERCHANT, PLATFORM
    }

    public enum PayAccountStatus {
        ACTIVE, FROZEN, CLOSED
    }

    /** 通道运行状态：ACTIVE 正常、SUSPENDED 人工暂停、DOWN 通联故障。 */
    public enum ChannelStatus {
        ACTIVE, SUSPENDED, DOWN
    }

    /** 商户状态：ACTIVE 可收款、SUSPENDED 暂停收款、CLOSED 注销。 */
    public enum MerchantStatus {
        ACTIVE, SUSPENDED, CLOSED
    }

    /** 商户风险等级，影响路由与人工审核。 */
    public enum RiskLevel {
        LOW, NORMAL, HIGH
    }

    /** 费率变更申请状态：待审核 / 已通过 / 已驳回。 */
    public enum RateChangeStatus {
        PENDING, APPROVED, REJECTED
    }

    /** 商户结算卡状态：待审核、已生效、已驳回、已停用。 */
    public enum SettleAccountStatus {
        PENDING, ACTIVE, REJECTED, DISABLED
    }

    /** 锁汇报价单状态：ACTIVE 可成交、USED 已成交、EXPIRED 已过期。 */
    public enum FxQuoteStatus {
        ACTIVE, USED, EXPIRED
    }

    /**
     * 换汇成交类型：客户视角。
     * SETTLE 结汇（客户卖外币换本币）、SALE 售汇（客户买外币）、BUY 平台买入、SELL 平台卖出。
     */
    public enum FxDealType {
        SETTLE, SALE, BUY, SELL
    }

    /** 换汇成交状态：PENDING 已成交未交割、SUCCESS 已交割、FAILED 交割失败、REVERSED 已冲正。 */
    public enum FxDealStatus {
        PENDING, SUCCESS, FAILED, REVERSED
    }

    /** 申报类型：涉外收款 / 涉外付款。 */
    public enum DeclarationBizType {
        COLLECTION, PAYMENT
    }

    /** 申报关联单据类型。 */
    public enum DeclarationRefType {
        TRADE, PAYOUT, REFUND
    }

    /** 申报状态：与 digital 外管回执口径一致，PENDING 待报送 → SUBMITTED 已报送 → ACCEPTED 已受理。 */
    public enum DeclarationStatus {
        PENDING, SUBMITTED, ACCEPTED, REJECTED, CORRECTED
    }

    /** 结算政策作用范围。 */
    public enum ScheduleScope {
        GLOBAL, MERCHANT, CHANNEL, CURRENCY
    }

    /** 结算周期：T+N 或周结、月结。 */
    public enum SettleCycle {
        T0, T1, T3, WEEKLY, MONTHLY
    }

    /** 节假日处理规则。 */
    public enum HolidayRule {
        NEXT, WORKDAY, NONE
    }

    public enum ScheduleStatus {
        ENABLED, DISABLED
    }

    /** 出款单状态机：CALCULATED → SUBMITTED → SUCCESS / FAILED / RETURNED。 */
    public enum PayoutStatus {
        CALCULATED, PENDING_APPROVAL, SUBMITTED, SUCCESS, FAILED, RETURNED, REJECTED
    }

    /** 充值单：PENDING 待支付、SUCCESS 已入账、FAILED 失败、CLOSED 已关闭。 */
    public enum RechargeStatus {
        PENDING, SUCCESS, FAILED, CLOSED
    }

    /** 提现单：APPLIED 已受理、PROCESSING 银行处理中、SUCCESS 已到账、FAILED 失败。 */
    public enum WithdrawStatus {
        APPLIED, PROCESSING, SUCCESS, FAILED
    }

    /**
     * 财付宝网关交易状态。这些是支付宝协议里的原词，对外报文必须原样输出，
     * 不允许为了本地命名习惯改写，所以枚举常量名与协议完全一致。
     */
    public enum ChaipayTradeStatus {
        WAIT_BUYER_PAY, TRADE_SUCCESS, TRADE_CLOSED, TRADE_FINISHED
    }

    /** 财付宝退款状态，同样是协议原词。 */
    public enum ChaipayRefundStatus {
        REFUND_SUCCESS, REFUND_FAILED
    }

    /** 异步通知任务状态。 */
    public enum ChaipayNotifyStatus {
        PENDING, SUCCESS, FAILED
    }

    /** 系统用户状态：ACTIVE 正常、LOCKED 锁定、DISABLED 停用。 */
    public enum UserStatus {
        ACTIVE, LOCKED, DISABLED
    }

    /** 账号归属主体：平台 / 商户 / 代理服务商。 */
    public enum SubjectType {
        PLATFORM, MERCHANT, AGENT
    }

    /** 代理主体类型：自然人代理 / 公司代理，决定进件材料的种类。 */
    public enum AgentType {
        INDIVIDUAL, COMPANY
    }

    /** 代理状态：ACTIVE 正常发展商户，FROZEN 暂停分佣，CLOSED 解约。 */
    public enum AgentStatus {
        ACTIVE, FROZEN, CLOSED
    }

    /** 代理与商户的绑定状态：ACTIVE 在合作，RELEASED 已解除。 */
    public enum AgentMerchantRelStatus {
        ACTIVE, RELEASED
    }

    /** 分佣流水状态：PENDING 待结算、SETTLED 已结算、CANCELLED 已冲销。 */
    public enum AgentCommissionStatus {
        PENDING, SETTLED, CANCELLED
    }

    /** 代理钱包动账类型：分佣入账、提现出账、人工调账。 */
    public enum AgentWalletBizType {
        COMMISSION, WITHDRAW, ADJUST
    }

    /** 代理结算单状态：CALCULATED 已算出、PAID 已打款、FAILED 打款失败。 */
    public enum AgentSettleStatus {
        CALCULATED, PAID, FAILED
    }

    public enum RoleStatus {
        ENABLED, DISABLED
    }

    /** outbox 事件投递状态。 */
    public enum OutboxStatus {
        PENDING, SENT, FAILED
    }

    /** 幂等记录状态。 */
    public enum IdempotencyStatus {
        IN_PROGRESS, COMPLETED, FAILED
    }

    /** 结算暂扣类型：风险冻结、拒付冻结、滚动保证金、人工冻结。 */
    public enum HoldType {
        RISK, DISPUTE, RESERVE, MANUAL
    }

    /** 暂扣状态：在扣 / 已释放。 */
    public enum HoldStatus {
        HOLDING, RELEASED
    }

    /** 审批工单状态机：WAIT_APPROVAL → APPROVED / REJECTED，发起人可撤回。 */
    public enum ApprovalStatus {
        WAIT_APPROVAL, APPROVED, REJECTED, CANCELED
    }

    /** 需要双人复核的业务类型，一种类型对应一个执行器。 */
    public enum ApprovalBizType {
        /** 代客退款超过资金复核阈值：客服/运营发起，资金复核岗批，批了才真正出账。 */
        REFUND,
        RESERVE_RELEASE, MERCHANT_FREEZE, MERCHANT_UNFREEZE
    }

    /** 报表分类：交易、结算、手续费、风控、合规。 */
    public enum ReportCategory {
        TRADE, SETTLE, FEE, RISK, COMPLIANCE
    }

    /** 报表模板状态。 */
    public enum TemplateStatus {
        ENABLED, DISABLED
    }

    /** 报表实例状态：生成中、可下载、失败。 */
    public enum ReportInstanceStatus {
        GENERATING, READY, FAILED
    }

    /** 风控规则分组：欺诈、反洗钱、信用、限额、名单。 */
    public enum RiskRuleGroup {
        FRAUD, AML, CREDIT, LIMIT, LIST
    }

    /** 规则命中动作：放行、人工复核、拒绝、强制 3DS。 */
    public enum RiskAction {
        PASS, REVIEW, REJECT, CHALLENGE_3DS
    }

    /** 进件申请类型：新进件、升级、变更、复审。 */
    public enum ApplyType {
        NEW, UPGRADE, CHANGE, RE_KYC
    }

    /** 进件主体类型：企业、个体工商户、个人。 */
    public enum ApplySubjectType {
        ENTERPRISE, INDIVIDUAL, PERSON
    }

    /** 进件状态：草稿、已提交、审核中、待补件、通道审核中、通过、驳回。 */
    public enum ApplyStatus {
        DRAFT, SUBMITTED, REVIEWING, SUPPLEMENT, CHANNEL_PENDING, APPROVED, REJECTED
    }

    /** 审核层级：初审、复核、风控。 */
    public enum AuditLevel {
        FIRST, SECOND, RISK
    }

    /** 审核结论：通过、驳回、退回补件。 */
    public enum AuditResult {
        PASS, REJECT, RETURN
    }

    /** 工单分类：结算、交易、技术、合规。 */
    public enum TicketCategory {
        SETTLE, TRADE, TECH, COMPLIANCE, REFUND, FEE, RISK, KYC
    }

    /** 工单优先级：P1 紧急、P2 正常、P3 一般。 */
    public enum TicketPriority {
        P1, P2, P3
    }

    /** 工单状态：待受理、处理中、已解决、已归档。 */
    public enum TicketStatus {
        OPEN, PROCESSING, RESOLVED, CLOSED
    }
}
