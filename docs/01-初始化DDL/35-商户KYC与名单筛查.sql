-- 商户 KYC 与名单筛查：进件后先过审核台，再做制裁/PEP 名单筛查
-- 真实系统接第三方名单库（Dow Jones/Refinitiv），这里用确定性规则模拟命中，便于回归

CREATE TABLE IF NOT EXISTS merchant_kyc (
    id            BIGINT       NOT NULL COMMENT '主键',
    kyc_no        VARCHAR(32)  NOT NULL COMMENT '审核单号',
    merchant_no   VARCHAR(32)  NOT NULL COMMENT '商户号',
    merchant_name VARCHAR(128) NOT NULL COMMENT '商户名称',
    biz_type      VARCHAR(32)  NOT NULL DEFAULT 'ECOMMERCE' COMMENT '业务类型',
    country       VARCHAR(8)   NOT NULL DEFAULT 'CN' COMMENT '注册地',
    status        VARCHAR(16)  NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING / APPROVED / REJECTED',
    risk_level    VARCHAR(16)           DEFAULT NULL COMMENT 'LOW / MEDIUM / HIGH',
    docs_ok       TINYINT      NOT NULL DEFAULT 0 COMMENT '材料是否齐全',
    ubo_count     INT          NOT NULL DEFAULT 0 COMMENT '受益所有人数量',
    reviewer      VARCHAR(32)           DEFAULT NULL COMMENT '审核人',
    review_remark VARCHAR(255)          DEFAULT NULL COMMENT '审核意见',
    submitted_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '提交时间',
    reviewed_at   DATETIME              DEFAULT NULL COMMENT '审核时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_kyc_no (kyc_no),
    KEY idx_kyc_mch (merchant_no),
    KEY idx_kyc_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='商户KYC审核单';

CREATE TABLE IF NOT EXISTS aml_screening (
    id           BIGINT       NOT NULL COMMENT '主键',
    screen_no    VARCHAR(32)  NOT NULL COMMENT '筛查单号',
    subject_type VARCHAR(16)  NOT NULL COMMENT 'MERCHANT / CUSTOMER',
    subject_ref  VARCHAR(32)  NOT NULL COMMENT '主体编号',
    subject_name VARCHAR(128) NOT NULL COMMENT '主体名称',
    list_type    VARCHAR(16)  NOT NULL COMMENT 'SANCTION / PEP / ADVERSE',
    matched      TINYINT      NOT NULL DEFAULT 0 COMMENT '是否命中',
    match_score  INT          NOT NULL DEFAULT 0 COMMENT '相似度 0-100',
    list_name    VARCHAR(64)           DEFAULT NULL COMMENT '命中名单名称',
    status       VARCHAR(16)  NOT NULL DEFAULT 'CLEAR' COMMENT 'CLEAR / HIT',
    created_at   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_screen_no (screen_no),
    KEY idx_screen_subject (subject_type, subject_ref)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='名单筛查记录';