-- 银行对账文件（平台侧）：拉取银行日终文件、解析入库、自动勾对
CREATE TABLE IF NOT EXISTS bank_recon_file (
    id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '主键',
    file_no VARCHAR(40) NOT NULL COMMENT '银行文件号',
    org_no VARCHAR(20) NOT NULL COMMENT '银行法人号',
    biz_date DATE NOT NULL COMMENT '业务日期',
    file_name VARCHAR(80) DEFAULT NULL COMMENT '文件名',
    line_count INT NOT NULL DEFAULT 0 COMMENT '文件明细笔数',
    credit_minor BIGINT NOT NULL DEFAULT 0 COMMENT '贷记合计（分）',
    debit_minor BIGINT NOT NULL DEFAULT 0 COMMENT '借记合计（分）',
    checksum VARCHAR(20) DEFAULT NULL COMMENT '银行校验值',
    checksum_ok TINYINT NOT NULL DEFAULT 0 COMMENT '头尾校验是否通过',
    matched_count INT NOT NULL DEFAULT 0 COMMENT '已勾对手数',
    diff_count INT NOT NULL DEFAULT 0 COMMENT '差异笔数',
    status VARCHAR(20) NOT NULL DEFAULT 'PARSED' COMMENT 'PARSED 已解析 / REJECTED 校验失败',
    fetch_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '拉取时间',
    UNIQUE KEY uk_bank_recon_file_no (file_no),
    KEY idx_bank_recon_date (biz_date)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '银行对账文件';

CREATE TABLE IF NOT EXISTS bank_recon_line (
    id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '主键',
    file_no VARCHAR(40) NOT NULL COMMENT '银行文件号',
    seq INT NOT NULL COMMENT '文件内序号',
    txn_no VARCHAR(40) DEFAULT NULL COMMENT '银行流水号',
    occurred_at DATETIME DEFAULT NULL COMMENT '发生时间',
    account_no VARCHAR(32) DEFAULT NULL COMMENT '银行账号',
    direction VARCHAR(2) NOT NULL COMMENT 'C 收 / D 支',
    amount_minor BIGINT NOT NULL DEFAULT 0 COMMENT '金额（分）',
    currency VARCHAR(8) DEFAULT NULL COMMENT '币种',
    biz_type VARCHAR(32) DEFAULT NULL COMMENT '银行业务类型',
    ref_no VARCHAR(64) DEFAULT NULL COMMENT '银行回传的业务单号',
    counterparty_account VARCHAR(40) DEFAULT NULL COMMENT '对方账号',
    balance_after_minor BIGINT DEFAULT NULL COMMENT '记账后余额（分）',
    match_status VARCHAR(20) NOT NULL DEFAULT 'UNMATCHED' COMMENT 'MATCHED/AMOUNT_DIFF/BANK_ONLY/IGNORED',
    internal_ref VARCHAR(64) DEFAULT NULL COMMENT '匹配到的平台单号',
    KEY idx_bank_line_file (file_no, seq)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '银行对账文件明细';

CREATE TABLE IF NOT EXISTS bank_recon_diff (
    id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '主键',
    file_no VARCHAR(40) NOT NULL COMMENT '银行文件号',
    seq INT DEFAULT NULL COMMENT '文件内序号',
    ref_no VARCHAR(64) DEFAULT NULL COMMENT '业务单号',
    diff_type VARCHAR(20) NOT NULL COMMENT 'BANK_ONLY 银行有平台无 / PLATFORM_ONLY 平台有银行无 / AMOUNT_DIFF 金额不符',
    bank_amount_minor BIGINT NOT NULL DEFAULT 0 COMMENT '银行金额（分）',
    internal_amount_minor BIGINT NOT NULL DEFAULT 0 COMMENT '平台金额（分）',
    diff_minor BIGINT NOT NULL DEFAULT 0 COMMENT '差额（分）',
    remark VARCHAR(255) DEFAULT NULL COMMENT '说明',
    status VARCHAR(20) NOT NULL DEFAULT 'OPEN' COMMENT 'OPEN/RESOLVED',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '生成时间',
    KEY idx_bank_diff_file (file_no)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '银行对账差异';