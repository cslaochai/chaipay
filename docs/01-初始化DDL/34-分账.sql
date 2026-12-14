-- 分账：一条支付成功后按比例/固定额拆给平台、供应商、代理等多个收款方
-- 规则挂在商户上，一个商户一套在用的规则；执行分账按规则摊到各接收方，余额留给商户自己

CREATE TABLE IF NOT EXISTS split_rule (
    id          BIGINT       NOT NULL COMMENT '主键',
    rule_no     VARCHAR(32)  NOT NULL COMMENT '规则号',
    merchant_no VARCHAR(32)  NOT NULL COMMENT '商户号',
    rule_name   VARCHAR(64)  NOT NULL COMMENT '规则名称',
    basis       VARCHAR(16)  NOT NULL DEFAULT 'GROSS' COMMENT '分账基数：GROSS=订单金额 / NET=扣费后金额',
    status      VARCHAR(16)  NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE / CLOSED',
    created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_split_rule_no (rule_no),
    KEY idx_split_rule_mch (merchant_no, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='分账规则';

CREATE TABLE IF NOT EXISTS split_receiver (
    id                BIGINT      NOT NULL COMMENT '主键',
    rule_no           VARCHAR(32) NOT NULL COMMENT '规则号',
    receiver_no       VARCHAR(32) NOT NULL COMMENT '接收方编号',
    receiver_name     VARCHAR(64) NOT NULL COMMENT '接收方名称',
    receiver_type     VARCHAR(16) NOT NULL DEFAULT 'SUPPLIER' COMMENT 'PLATFORM / SUPPLIER / AGENT',
    settle_account_no VARCHAR(32)          DEFAULT NULL COMMENT '结算账户号',
    ratio_bp          INT         NOT NULL DEFAULT 0 COMMENT '比例，万分比：1500=15%',
    fixed_minor       BIGINT      NOT NULL DEFAULT 0 COMMENT '固定金额（分）',
    sort_no           INT         NOT NULL DEFAULT 1 COMMENT '摊分顺序',
    PRIMARY KEY (id),
    UNIQUE KEY uk_split_receiver (rule_no, receiver_no),
    KEY idx_split_receiver_rule (rule_no)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='分账接收方';

CREATE TABLE IF NOT EXISTS split_record (
    id            BIGINT       NOT NULL COMMENT '主键',
    split_no      VARCHAR(32)  NOT NULL COMMENT '分账单号',
    intent_no     VARCHAR(40)  NOT NULL COMMENT '支付单号',
    merchant_no   VARCHAR(32)  NOT NULL COMMENT '商户号',
    rule_no       VARCHAR(32)  NOT NULL COMMENT '规则号',
    receiver_no   VARCHAR(32)  NOT NULL COMMENT '接收方编号',
    receiver_name VARCHAR(64)  NOT NULL COMMENT '接收方名称',
    receiver_type VARCHAR(16)  NOT NULL COMMENT '接收方类型',
    amount_minor  BIGINT       NOT NULL COMMENT '分账金额（分）',
    currency      VARCHAR(8)   NOT NULL COMMENT '币种',
    status        VARCHAR(16)  NOT NULL DEFAULT 'CREATED' COMMENT 'CREATED / SETTLED',
    created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_split_record_no (split_no),
    KEY idx_split_record_intent (intent_no),
    KEY idx_split_record_mch (merchant_no, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='分账明细';