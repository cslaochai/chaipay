-- 订阅代扣：套餐 / 授权（mandate）/ 扣款单
CREATE TABLE IF NOT EXISTS sub_plan (
    id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '主键',
    plan_no VARCHAR(32) NOT NULL COMMENT '套餐号',
    merchant_no VARCHAR(32) NOT NULL COMMENT '商户号',
    plan_name VARCHAR(60) NOT NULL COMMENT '套餐名称',
    amount_minor BIGINT NOT NULL COMMENT '每期金额（分）',
    currency VARCHAR(8) NOT NULL DEFAULT 'CNY' COMMENT '币种',
    period_unit VARCHAR(10) NOT NULL DEFAULT 'MONTH' COMMENT '周期单位 DAY/MONTH',
    period_count INT NOT NULL DEFAULT 1 COMMENT '周期数，如 1 个月',
    trial_days INT NOT NULL DEFAULT 0 COMMENT '试用天数',
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE/CLOSED',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    UNIQUE KEY uk_plan_no (plan_no),
    KEY idx_plan_merchant (merchant_no)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '订阅套餐';

CREATE TABLE IF NOT EXISTS sub_mandate (
    id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '主键',
    mandate_no VARCHAR(32) NOT NULL COMMENT '代扣授权号',
    plan_no VARCHAR(32) NOT NULL COMMENT '套餐号',
    merchant_no VARCHAR(32) NOT NULL COMMENT '商户号',
    customer_ref VARCHAR(64) NOT NULL COMMENT '客户标识（脱敏后的卡/账户引用）',
    pay_method VARCHAR(20) NOT NULL DEFAULT 'CARD' COMMENT '扣款方式 CARD/ACCOUNT',
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE/PAUSED/CANCELLED',
    next_charge_at DATETIME DEFAULT NULL COMMENT '下次扣款时间',
    retry_count INT NOT NULL DEFAULT 0 COMMENT '连续失败次数',
    last_charge_at DATETIME DEFAULT NULL COMMENT '上次扣款时间',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '签约时间',
    UNIQUE KEY uk_mandate_no (mandate_no),
    KEY idx_mandate_due (status, next_charge_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '订阅代扣授权';

CREATE TABLE IF NOT EXISTS sub_charge (
    id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '主键',
    charge_no VARCHAR(32) NOT NULL COMMENT '扣款单号',
    mandate_no VARCHAR(32) NOT NULL COMMENT '授权号',
    plan_no VARCHAR(32) NOT NULL COMMENT '套餐号',
    merchant_no VARCHAR(32) NOT NULL COMMENT '商户号',
    amount_minor BIGINT NOT NULL COMMENT '扣款金额（分）',
    currency VARCHAR(8) NOT NULL COMMENT '币种',
    attempt_no INT NOT NULL DEFAULT 1 COMMENT '本期第几次尝试',
    status VARCHAR(20) NOT NULL DEFAULT 'SUCCESS' COMMENT 'SUCCESS/FAILED',
    payment_ref VARCHAR(64) DEFAULT NULL COMMENT '支付流水号',
    fail_reason VARCHAR(200) DEFAULT NULL COMMENT '失败原因',
    billed_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '扣款时间',
    UNIQUE KEY uk_charge_no (charge_no),
    KEY idx_charge_mandate (mandate_no, billed_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '订阅扣款单';