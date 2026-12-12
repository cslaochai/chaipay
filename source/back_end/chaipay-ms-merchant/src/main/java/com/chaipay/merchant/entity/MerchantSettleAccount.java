package com.chaipay.merchant.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.chaipay.common.enums.Enums;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 商户结算卡（提现账户）。
 *
 * <p>按主流收单机构的规矩，结算卡变更不是商户自己改了立刻生效：商户提交后进「待审核」，
 * 平台运营核对户名与开户行才放行。生效后再提交新的，旧卡保留历史，方便对账追溯。
 */
@TableName("merchant_settle_account")
@Getter
@Setter
@NoArgsConstructor
public class MerchantSettleAccount {

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 商户号。 */
    @TableField("merchant_no")
    private String merchantNo;

    /** 收付币种。 */
    private String currency;

    /** 开户银行名称。 */
    @TableField("bank_name")
    private String bankName;

    /** 收款户名，必须与商户主体一致。 */
    @TableField("account_name")
    private String accountName;

    /** 银行账号，明文存放仅用于演示，真实系统需加密并只回显后四位。 */
    @TableField("account_no")
    private String accountNo;

    /** 开户国家/地区，ISO 两位码。 */
    @TableField("bank_country")
    private String bankCountry;

    /** 状态：待审核、已生效、已驳回、已停用。 */
    private Enums.SettleAccountStatus status = Enums.SettleAccountStatus.PENDING;

    /** 提交人账号，商户自助提交时记录。 */
    @TableField("submitted_by")
    private String submittedBy;

    /** 审核备注或驳回原因。 */
    @TableField("review_note")
    private String reviewNote;

    /** 审核人账号。 */
    @TableField("reviewed_by")
    private String reviewedBy;

    @TableField("reviewed_at")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime reviewedAt;

    @TableField("created_at")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();

    @TableField("updated_at")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime updatedAt = LocalDateTime.now();

    /** 脱敏账号：只保留后四位，列表与详情对外都走这个口径。 */
    public String maskedAccountNo() {
        if (accountNo == null || accountNo.length() <= 4) {
            return "****";
        }
        return "**** **** **** " + accountNo.substring(accountNo.length() - 4);
    }
}
