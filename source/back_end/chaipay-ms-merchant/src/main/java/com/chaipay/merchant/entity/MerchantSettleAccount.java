package com.chaipay.merchant.entity;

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
@Entity
@Table(name = "merchant_settle_account",
        indexes = @Index(name = "idx_settle_account_merchant", columnList = "merchant_no,currency"))
@Getter
@Setter
@NoArgsConstructor
public class MerchantSettleAccount {

    /** 主键。 */
    @Id
    @SnowflakeId
    private Long id;

    /** 商户号。 */
    @Column(name = "merchant_no", nullable = false, length = 40)
    private String merchantNo;

    /** 收付币种。 */
    @Column(nullable = false, length = 3)
    private String currency;

    /** 开户银行名称。 */
    @Column(name = "bank_name", nullable = false, length = 80)
    private String bankName;

    /** 收款户名，必须与商户主体一致。 */
    @Column(name = "account_name", nullable = false, length = 80)
    private String accountName;

    /** 银行账号，明文存放仅用于演示，真实系统需加密并只回显后四位。 */
    @Column(name = "account_no", nullable = false, length = 64)
    private String accountNo;

    /** 开户国家/地区，ISO 两位码。 */
    @Column(name = "bank_country", length = 2)
    private String bankCountry;

    /** 状态：待审核、已生效、已驳回、已停用。 */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private Enums.SettleAccountStatus status = Enums.SettleAccountStatus.PENDING;

    /** 提交人账号，商户自助提交时记录。 */
    @Column(name = "submitted_by", length = 40)
    private String submittedBy;

    /** 审核备注或驳回原因。 */
    @Column(name = "review_note", length = 200)
    private String reviewNote;

    /** 审核人账号。 */
    @Column(name = "reviewed_by", length = 40)
    private String reviewedBy;

    @Column(name = "reviewed_at")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime reviewedAt;

    @Column(name = "created_at", nullable = false)
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(name = "updated_at", nullable = false)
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