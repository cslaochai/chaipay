package com.chaipay.settlement.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.chaipay.common.enums.Enums;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 结算暂扣：把商户待结算里的一部分先按住，等风险观察期过了再放。
 * 滚动保证金按笔留存，拒付/风控冻结走同一张表，只是 hold_type 不同。
 */
@TableName("settlement_hold")
@Getter
@Setter
@NoArgsConstructor
public class SettlementHold {

    /** 主键，雪花号，由 MyBatis-Plus 的 ASSIGN_ID 生成。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 暂扣号。 */
    private String holdNo;

    /** 商户号。 */
    private String merchantNo;

    /** 类型：RISK 风控 / DISPUTE 拒付 / RESERVE 保证金 / MANUAL 人工。 */
    private Enums.HoldType holdType = Enums.HoldType.RESERVE;

    /** 金额（分）。 */
    private Long amountMinor;

    /** 币种。 */
    private String currency;

    /** 原因，跑批计提时带上批次号，便于幂等判断与对账追溯。 */
    private String reason;

    /** 状态：HOLDING 在扣 / RELEASED 已释放。 */
    private Enums.HoldStatus status = Enums.HoldStatus.HOLDING;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}
