package com.chaipay.ledger.entity;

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
 * 会计科目：账本的「行」定义，编码本身带类型前缀（A- 资产 / L- 负债 / R- 收入），
 * 余额不落库，一律由分录汇总得出。
 */
@TableName("ledger_account")
@Getter
@Setter
@NoArgsConstructor
public class LedgerAccount {

    /** 主键，雪花号，由 MyBatis-Plus 的 ASSIGN_ID 生成。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 科目编码，如 A-RECV:CARD_A:USD、L-PAYABLE:MER001:USD。 */
    private String accountNo;

    /** 科目名称，给人看的，如「商户待结算」。 */
    private String name;

    /** 科目类型，决定余额方向的解读方式。 */
    private Enums.AccountType type;

    /** 科目币种。 */
    private String currency;

    /** 账户归属：渠道编码 / 商户号 / PLATFORM */
    private String ownerRef;

    /** 首次建科目时间。 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}