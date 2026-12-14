-- 分账结算：把分账明细按「接收方 + 结算日 + 币种」汇总成结算单，再逐笔打款
-- 一笔分账明细只能被结算一次，靠 split_record.status 从 CREATED 翻到 SETTLED 保证

CREATE TABLE IF NOT EXISTS split_settlement (
    id            BIGINT       NOT NULL COMMENT '主键',
    settle_no     VARCHAR(32)  NOT NULL COMMENT '结算单号',
    receiver_no   VARCHAR(32)  NOT NULL COMMENT '接收方编号',
    receiver_name VARCHAR(64)  NOT NULL COMMENT '接收方名称',
    receiver_type VARCHAR(16)  NOT NULL COMMENT 'PLATFORM / SUPPLIER / AGENT',
    settle_date   DATE         NOT NULL COMMENT '结算日',
    amount_minor  BIGINT       NOT NULL COMMENT '结算金额（分）',
    currency      VARCHAR(8)   NOT NULL COMMENT '币种',
    record_count  INT          NOT NULL DEFAULT 0 COMMENT '汇总的分账明细笔数',
    status        VARCHAR(16)  NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING / PAID',
    paid_at       DATETIME              DEFAULT NULL COMMENT '打款时间',
    created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_split_settle_no (settle_no),
    UNIQUE KEY uk_split_settle_key (receiver_no, settle_date, currency),
    KEY idx_split_settle_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='分账结算单';