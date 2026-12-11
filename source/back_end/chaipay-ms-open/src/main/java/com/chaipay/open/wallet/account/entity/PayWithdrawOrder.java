package com.chaipay.open.wallet.account.entity;

import com.chaipay.common.enums.Enums;
import com.chaipay.common.util.id.SnowflakeId;
import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 提现单：钱从余额回到银行卡，天然是跨日动作，所以状态里必须有「在途」。
 *
 * <p>申请时就把钱从可用挪到冻结（不是扣掉），出款成功才真正销账；
 * 出款失败必须原路退回可用，包括手续费——手续费先收后退，账上才平。
 */
@Entity
@Table(name = "pay_withdraw_order",
        uniqueConstraints = @UniqueConstraint(name = "uk_withdraw_no", columnNames = {"withdraw_no"}),
        indexes = @Index(name = "idx_withdraw_account", columnList = "account_no,id"))
@Getter
@Setter
@NoArgsConstructor
public class PayWithdrawOrder {

    /** 主键。 */
    @Id
    @SnowflakeId
    private Long id;

    /** 出款单号。 */
    @Column(name = "withdraw_no", nullable = false, length = 40)
    private String withdrawNo;

    /** 出款账户号。 */
    @Column(name = "account_no", nullable = false, length = 40)
    private String accountNo;

    /** 出款本金（分） */
    @Column(name = "amount_minor", nullable = false)
    private long amountMinor;

    /** 手续费（分），单独记一笔收入，不从本金里暗扣 */
    @Column(name = "fee_minor", nullable = false)
    private long feeMinor;

    /** 币种。 */
    @Column(nullable = false, length = 3)
    private String currency;

    /** APPLIED 已受理 / PROCESSING 银行处理中 / SUCCESS 已到账 / FAILED 出款失败 */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private Enums.WithdrawStatus status = Enums.WithdrawStatus.APPLIED;

    /** 预计到账日：T+1 */
    @Column(name = "arrive_date", nullable = false)
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate arriveDate;

    /** 银行流水号，出款成功后回填。 */
    @Column(name = "channel_txn_no", length = 64)
    private String channelTxnNo;

    /** 失败或退票原因。 */
    @Column(name = "fail_reason", length = 120)
    private String failReason;

    @Column(name = "created_at", nullable = false)
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();

    /** 完成时间。 */
    @Column(name = "finished_at")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime finishedAt;
}
