package com.chaipay.audit.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 操作审计：所有写接口落一行，记清谁、在什么时候、动了哪个对象、结果如何。
 * 与登录日志分开：登录日志只记「进门」，审计记「进门之后干了什么」，是合规取证的主要凭据。
 */
@TableName("audit_log")
@Getter
@Setter
@NoArgsConstructor
public class AuditLog {

    /** 主键，雪花号，由 MyBatis-Plus 的 ASSIGN_ID 生成。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 日志号。 */
    private String logNo;

    /** 操作人账号。 */
    private String operator;

    /** 操作人主角色码，多角色时取第一个。 */
    private String operatorRole;

    /** 模块：MERCHANT / SETTLEMENT / RISK / REPORT / SYSTEM 等。 */
    private String module;

    /** 动作：CREATE / UPDATE / DELETE / RUN / RELEASE / APPROVE 等。 */
    private String action;

    /** 对象类型，与模块一致，便于按对象维度检索。 */
    private String targetType;

    /** 对象编号：商户号、批次号、规则号等；识别不到时记请求路径。 */
    private String targetNo;

    /** 变更前摘要，本期不做快照对比，留空。 */
    private String beforeDigest;

    /** 变更后摘要：请求参数与请求体的脱敏摘要。 */
    private String afterDigest;

    /** 操作 IP。 */
    private String clientIp;

    /** 结果：SUCCESS / FAILED。 */
    private String result;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}
