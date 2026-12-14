package com.chaipay.channel.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 本地支付方式提供方：某个国家里承接 PIX、SEPA、UPI 这类本地清算的机构。
 *
 * <p>和「通道」不是一个层次：通道是资金进出的一根管，提供方是本地清算网络里的接入点。
 * 一个通道可以挂多个本地提供方，路由时按国家 + 币种 + 方式选。
 */
@TableName("apm_provider")
@Getter
@Setter
@NoArgsConstructor
public class ApmProvider {

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 提供方编码。 */
    private String providerCode;

    /** 名称。 */
    private String providerName;

    /** 国家二字码。 */
    private String countryCode;

    /** 类型：BANK / WALLET / PSP / SCHEME。 */
    private String providerType;

    /** 状态：ACTIVE / DISABLED。 */
    private String status = "ACTIVE";

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}