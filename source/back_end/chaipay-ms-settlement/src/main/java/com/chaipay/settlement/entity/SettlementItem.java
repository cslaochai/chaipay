package com.chaipay.settlement.entity;

import com.chaipay.common.util.id.SnowflakeId;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
/**
 * 结算明细：一笔交易在某个批次里应结给商户的金额与手续费。
 *
 * <p>金额都是最小货币单位的 long，手续费按费率万分比算出后落库，避免结算口径反复计算不一致。
 */

@Entity
@Table(name = "settlement_item", indexes = @Index(name = "idx_item_batch", columnList = "batch_no"))
@Getter
@Setter
@NoArgsConstructor
public class SettlementItem {

    /** 主键。 */
    @Id
    @SnowflakeId
    private Long id;

    /** 所属批次号。 */
    @Column(nullable = false, length = 50)
    private String batchNo;

    /** 支付单号。 */
    @Column(nullable = false, length = 40)
    private String intentNo;

    /** 渠道尝试号，用来定位具体走的是哪一次通道请求。 */
    @Column(nullable = false, length = 40)
    private String attemptNo;

    /** 交易总额，最小货币单位。 */
    @Column(nullable = false)
    private long grossMinor;

    /** 渠道成本。 */
    @Column(nullable = false)
    private long channelCostMinor;

    /** 应结净额 = 总额 - 渠道成本 - 手续费。 */
    @Column(nullable = false)
    private long netMinor;
}
