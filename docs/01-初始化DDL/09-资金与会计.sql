-- 领域：09-资金与会计（凭证·会计期间·日终余额·资金账户·资金划转·银行流水·调账）
-- 库：chaipay    表数：8
-- 说明：ledger_entry 只记了「借贷两条腿」，缺凭证头就关不了账；缺资金账户就说不清钱物理上在哪。
--       本文件把「会计账」和「资金账」分开：科目记权责，资金账户记真实头寸，两条线日终对得上才算平。

-- ----------------------------
-- voucher  会计凭证  一次记账一张凭证，分录挂在凭证下，期间关账后不可改
-- ----------------------------
CREATE TABLE `voucher` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `voucher_no` varchar(40) NOT NULL COMMENT '凭证号',
  `voucher_date` date NOT NULL COMMENT '业务日期',
  `period_code` varchar(10) NOT NULL COMMENT '会计期间，如 2026-12',
  `biz_type` varchar(24) NOT NULL COMMENT '业务类型：CAPTURE/REFUND/CHARGEBACK/FX_CONVERSION/MERCHANT_PAYOUT/CHANNEL_SETTLEMENT/ADJUST',
  `ref_no` varchar(60) NOT NULL COMMENT '来源业务单号',
  `currency` varchar(3) NOT NULL COMMENT '凭证币种',
  `total_debit_minor` bigint NOT NULL COMMENT '借方合计（分）',
  `total_credit_minor` bigint NOT NULL COMMENT '贷方合计（分）',
  `entry_count` int NOT NULL COMMENT '分录条数',
  `status` varchar(12) NOT NULL COMMENT '状态：POSTED 已记账/REVERSED 已冲销',
  `posted_at` datetime(6) NOT NULL COMMENT '记账时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_voucher_no` (`voucher_no`),
  KEY `idx_voucher_period` (`period_code`, `voucher_date`),
  KEY `idx_voucher_ref` (`ref_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='会计凭证';

-- ----------------------------
-- accounting_period  会计期间  月度开关，关账后只允许冲正分录，不允许补录
-- ----------------------------
CREATE TABLE `accounting_period` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `period_code` varchar(10) NOT NULL COMMENT '期间编码，如 2026-12',
  `start_date` date NOT NULL COMMENT '期间开始',
  `end_date` date NOT NULL COMMENT '期间结束',
  `status` varchar(12) NOT NULL COMMENT '状态：OPEN 开放/CLOSING 关账中/CLOSED 已关账',
  `closed_by` varchar(40) DEFAULT NULL COMMENT '关账人',
  `closed_at` datetime(6) DEFAULT NULL COMMENT '关账时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_period_code` (`period_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='会计期间';

-- ----------------------------
-- account_balance_daily  科目日终余额  每日一快照，查余额不用扫全表分录
-- ----------------------------
CREATE TABLE `account_balance_daily` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `account_no` varchar(120) NOT NULL COMMENT '科目账号',
  `biz_date` date NOT NULL COMMENT '业务日期',
  `currency` varchar(3) NOT NULL COMMENT '币种',
  `open_minor` bigint NOT NULL DEFAULT 0 COMMENT '期初余额（分，按余额方向）',
  `debit_minor` bigint NOT NULL DEFAULT 0 COMMENT '当日借方发生额（分）',
  `credit_minor` bigint NOT NULL DEFAULT 0 COMMENT '当日贷方发生额（分）',
  `close_minor` bigint NOT NULL DEFAULT 0 COMMENT '期末余额（分）',
  `direction` varchar(8) NOT NULL COMMENT '余额方向：DEBIT/CREDIT',
  `entry_count` int NOT NULL DEFAULT 0 COMMENT '当日分录条数',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_balance_account_date` (`account_no`, `biz_date`),
  KEY `idx_balance_date` (`biz_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='科目日终余额快照';

-- ----------------------------
-- fund_account  资金账户  钱在物理世界上待的地方：备付金户、结算资金池、通道待结户
-- ----------------------------
CREATE TABLE `fund_account` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `fund_account_no` varchar(40) NOT NULL COMMENT '资金账户号',
  `account_type` varchar(24) NOT NULL COMMENT '类型：PIA_CNY 人民币备付金/PIA_FX 外汇备付金/SETTLE_POOL 结算资金池/CHANNEL_POOL 通道待结/BANK_OPERATING 自有营运户',
  `account_name` varchar(120) NOT NULL COMMENT '户名（PIA 户以 PIA 结尾）',
  `bank_name` varchar(120) DEFAULT NULL COMMENT '开户行',
  `bank_country` varchar(2) NOT NULL COMMENT '开户国家',
  `account_no_masked` varchar(40) DEFAULT NULL COMMENT '账号（脱敏）',
  `currency` varchar(3) NOT NULL COMMENT '币种',
  `balance_minor` bigint NOT NULL DEFAULT 0 COMMENT '账面余额（分）',
  `frozen_minor` bigint NOT NULL DEFAULT 0 COMMENT '冻结金额（分）',
  `available_minor` bigint NOT NULL DEFAULT 0 COMMENT '可用余额（分）',
  `last_sync_at` datetime(6) DEFAULT NULL COMMENT '最近一次与银行/通道对平时间',
  `status` varchar(12) NOT NULL COMMENT '状态：ACTIVE/FROZEN/CLOSED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_fund_account_no` (`fund_account_no`),
  KEY `idx_fund_type` (`account_type`, `currency`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='资金账户（备付金/资金池）';

-- ----------------------------
-- fund_transfer  资金划转  户与户之间的搬运：备付金→结算池、结算池→银行、通道→备付金
-- ----------------------------
CREATE TABLE `fund_transfer` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `transfer_no` varchar(40) NOT NULL COMMENT '划转单号',
  `from_account_no` varchar(40) NOT NULL COMMENT '转出资金账户',
  `to_account_no` varchar(40) NOT NULL COMMENT '转入资金账户',
  `transfer_type` varchar(24) NOT NULL COMMENT '类型：INTERNAL 内部划转/FX_SETTLE 结售汇划转/TO_BANK 出银行/FROM_BANK 入银行/CHANNEL_IN 通道入账',
  `currency` varchar(3) NOT NULL COMMENT '币种',
  `amount_minor` bigint NOT NULL COMMENT '金额（分）',
  `bank_ref` varchar(64) DEFAULT NULL COMMENT '银行流水号/回单号',
  `biz_date` date NOT NULL COMMENT '业务日期',
  `status` varchar(12) NOT NULL COMMENT '状态：PENDING/SUCCESS/FAILED',
  `requested_at` datetime(6) NOT NULL COMMENT '发起时间',
  `completed_at` datetime(6) DEFAULT NULL COMMENT '完成时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_transfer_no` (`transfer_no`),
  KEY `idx_transfer_date` (`biz_date`),
  KEY `idx_transfer_from` (`from_account_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='资金划转单';

-- ----------------------------
-- bank_statement  银行对账单  一天一个户一个文件，解析前先落头
-- ----------------------------
CREATE TABLE `bank_statement` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `statement_no` varchar(40) NOT NULL COMMENT '对账单号',
  `fund_account_no` varchar(40) NOT NULL COMMENT '资金账户号',
  `bank_name` varchar(120) NOT NULL COMMENT '银行名称',
  `currency` varchar(3) NOT NULL COMMENT '币种',
  `biz_date` date NOT NULL COMMENT '账单日期',
  `file_name` varchar(200) DEFAULT NULL COMMENT '文件名',
  `file_url` varchar(400) DEFAULT NULL COMMENT '文件地址',
  `record_count` int NOT NULL DEFAULT 0 COMMENT '明细条数',
  `total_credit_minor` bigint NOT NULL DEFAULT 0 COMMENT '收入合计（分）',
  `total_debit_minor` bigint NOT NULL DEFAULT 0 COMMENT '支出合计（分）',
  `parse_status` varchar(12) NOT NULL COMMENT '解析状态：PENDING/PARSED/FAILED',
  `parsed_at` datetime(6) DEFAULT NULL COMMENT '解析完成时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_statement_no` (`statement_no`),
  KEY `idx_statement_account_date` (`fund_account_no`, `biz_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='银行对账单';

-- ----------------------------
-- bank_statement_item  银行流水明细  银行侧的真实资金记录，是三方对账的最终裁决依据
-- ----------------------------
CREATE TABLE `bank_statement_item` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `statement_no` varchar(40) NOT NULL COMMENT '对账单号',
  `fund_account_no` varchar(40) NOT NULL COMMENT '资金账户号',
  `bank_seq_no` varchar(64) NOT NULL COMMENT '银行流水号',
  `txn_time` datetime(6) NOT NULL COMMENT '交易时间',
  `direction` varchar(8) NOT NULL COMMENT '方向：CREDIT 收入/DEBIT 支出',
  `amount_minor` bigint NOT NULL COMMENT '金额（分）',
  `balance_minor` bigint DEFAULT NULL COMMENT '交易后余额（分）',
  `counterparty_name` varchar(120) DEFAULT NULL COMMENT '对方户名',
  `counterparty_account_masked` varchar(40) DEFAULT NULL COMMENT '对方账号（脱敏）',
  `summary` varchar(200) DEFAULT NULL COMMENT '摘要/附言',
  `match_status` varchar(12) NOT NULL COMMENT '匹配状态：UNMATCHED/MATCHED/DIFF',
  `ref_no` varchar(60) DEFAULT NULL COMMENT '匹配到的业务单号',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_bank_seq` (`fund_account_no`, `bank_seq_no`),
  KEY `idx_bank_item_match` (`match_status`, `txn_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='银行流水明细';

-- ----------------------------
-- adjustment  调账单  长短款、费率错算、汇兑损益都走这里，人工审批后出凭证
-- ----------------------------
CREATE TABLE `adjustment` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `adjust_no` varchar(40) NOT NULL COMMENT '调账单号',
  `biz_date` date NOT NULL COMMENT '业务日期',
  `adjust_type` varchar(24) NOT NULL COMMENT '类型：SHORT 短款/LONG 长款/FEE_FIX 费用更正/FX_DIFF 汇兑损益/MANUAL 人工调账',
  `ref_no` varchar(60) DEFAULT NULL COMMENT '来源单号（差异号、批次号）',
  `merchant_no` varchar(40) DEFAULT NULL COMMENT '涉及商户',
  `account_no` varchar(120) NOT NULL COMMENT '调账科目',
  `direction` varchar(8) NOT NULL COMMENT '方向：DEBIT/CREDIT',
  `amount_minor` bigint NOT NULL COMMENT '金额（分）',
  `currency` varchar(3) NOT NULL COMMENT '币种',
  `reason` varchar(300) NOT NULL COMMENT '调账原因，必填',
  `status` varchar(12) NOT NULL COMMENT '状态：PENDING/APPROVED/REJECTED/POSTED',
  `apply_by` varchar(40) NOT NULL COMMENT '申请人',
  `approve_by` varchar(40) DEFAULT NULL COMMENT '审批人',
  `approved_at` datetime(6) DEFAULT NULL COMMENT '审批时间',
  `voucher_no` varchar(40) DEFAULT NULL COMMENT '生成的凭证号',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_adjust_no` (`adjust_no`),
  KEY `idx_adjust_status` (`status`, `biz_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='调账单';