-- 清算中间态 + 差错码字典
-- 执行一次即可；ALTER 报列已存在可忽略

ALTER TABLE settlement_batch
  ADD COLUMN confirmed_at      DATETIME     DEFAULT NULL COMMENT '净额确认时间' AFTER status,
  ADD COLUMN bank_credited_at  DATETIME     DEFAULT NULL COMMENT '银行入账时间' AFTER confirmed_at,
  ADD COLUMN bank_account_no   VARCHAR(32)  DEFAULT NULL COMMENT '银行入账账户' AFTER bank_credited_at,
  ADD COLUMN paid_at           DATETIME     DEFAULT NULL COMMENT '平台记账完成时间' AFTER bank_account_no,
  ADD COLUMN fail_reason       VARCHAR(255) DEFAULT NULL COMMENT '卡在哪一步、为什么' AFTER paid_at;

CREATE TABLE IF NOT EXISTS reason_code (
  id          BIGINT       NOT NULL COMMENT '主键',
  code        VARCHAR(64)  NOT NULL COMMENT '平台统一码',
  scope       VARCHAR(16)  NOT NULL COMMENT 'AUTH / PAYOUT / CHARGEBACK / CHANNEL',
  source      VARCHAR(32)  NOT NULL COMMENT '来源系统 CHAIBANK / VISA / MASTERCARD / UPOP',
  source_code VARCHAR(32)  NOT NULL COMMENT '来源原始码',
  title       VARCHAR(64)  NOT NULL COMMENT '中文标题',
  description VARCHAR(255) DEFAULT NULL COMMENT '说明',
  advice      VARCHAR(255) DEFAULT NULL COMMENT '处置建议',
  active      TINYINT(1)   NOT NULL DEFAULT 1 COMMENT '是否启用',
  created_at  DATETIME     DEFAULT NULL,
  PRIMARY KEY (id),
  KEY idx_reason_source (source, source_code),
  KEY idx_reason_scope (scope)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='差错码字典：渠道码翻译为平台口径';