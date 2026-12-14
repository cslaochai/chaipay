package com.chaipay.settlement.split.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** 分账接收方：按万分比或固定额拿钱，顺序由 sort_no 决定。 */
@TableName("split_receiver")
@Getter
@Setter
@NoArgsConstructor
public class SplitReceiver {

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 规则号。 */
    private String ruleNo;

    /** 接收方编号。 */
    private String receiverNo;

    /** 接收方名称。 */
    private String receiverName;

    /** PLATFORM / SUPPLIER / AGENT。 */
    private String receiverType = "SUPPLIER";

    /** 结算账户号。 */
    private String settleAccountNo;

    /** 比例，万分比：1500 = 15%。 */
    private Integer ratioBp = 0;

    /** 固定金额（分）。 */
    private Long fixedMinor = 0L;

    /** 摊分顺序。 */
    private Integer sortNo = 1;
}