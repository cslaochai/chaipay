package com.chaipay.settlement.entity;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
/**
 * 结算明细：一笔交易在某个批次里应结给商户的金额与手续费。
 *
 * <p>金额都是最小货币单位的 long，手续费按费率万分比算出后落库，避免结算口径反复计算不一致。
 */

@TableName("settlement_item")
@Getter
@Setter
@NoArgsConstructor
public class SettlementItem {

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 所属批次号。 */
    private String batchNo;

    /** 支付单号。 */
    private String intentNo;

    /** 渠道尝试号，用来定位具体走的是哪一次通道请求。 */
    private String attemptNo;

    /** 交易总额，最小货币单位。 */
    private long grossMinor;

    /** 渠道成本。 */
    private long channelCostMinor;

    /** 应结净额 = 总额 - 渠道成本 - 手续费。 */
    private long netMinor;
}
