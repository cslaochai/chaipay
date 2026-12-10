-- 领域：25-账户与钱包（账户与钱包）
-- 库：chaipay    表数：21
-- 说明：商户余额不是一个数字，是可用、冻结、在途、待结算、保证金几笔钱的组合。分账账户、虚拟户、钱包各有各的流水。

-- ----------------------------
-- account_freeze  账户冻结  风控、争议、合规各自冻结一部分
-- ----------------------------
CREATE TABLE `account_freeze` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `freeze_no` varchar(40) NOT NULL COMMENT '冻结号',
  `account_no` varchar(40) NOT NULL COMMENT '账户号',
  `biz_type` varchar(24) NOT NULL COMMENT '类型：RISK/DISPUTE/COMPLIANCE/CHARGEBACK',
  `amount_minor` bigint NOT NULL COMMENT '金额（分）',
  `reason` varchar(200) NOT NULL COMMENT '原因',
  `status` varchar(16) NOT NULL COMMENT '状态：FROZEN/RELEASED',
  `frozen_at` datetime(6) NOT NULL COMMENT '冻结时间',
  `released_at` datetime(6) DEFAULT NULL COMMENT '解冻时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_account_freeze_freeze_no` (`freeze_no`),
  KEY `idx_account_freeze_account_no` (`account_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='账户冻结';

-- ----------------------------
-- account_freeze_detail  冻结明细  一次冻结覆盖的多笔业务
-- ----------------------------
CREATE TABLE `account_freeze_detail` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `freeze_no` varchar(40) NOT NULL COMMENT '冻结号',
  `ref_no` varchar(60) NOT NULL COMMENT '业务单号',
  `amount_minor` bigint NOT NULL COMMENT '金额（分）',
  `released_minor` bigint NOT NULL COMMENT '已释放（分）',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_account_freeze_detail_freeze_no` (`freeze_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='冻结明细';

-- ----------------------------
-- account_limit  账户限额  收款、付款、提现各自限额
-- ----------------------------
CREATE TABLE `account_limit` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `account_no` varchar(40) NOT NULL COMMENT '账户号',
  `limit_type` varchar(24) NOT NULL COMMENT '类型：RECEIVE/PAY/WITHDRAW',
  `currency` varchar(3) NOT NULL COMMENT '币种',
  `limit_minor` bigint NOT NULL COMMENT '限额（分）',
  `status` varchar(16) NOT NULL COMMENT '状态：ENABLED/DISABLED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_account_limit_account_no` (`account_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='账户限额';

-- ----------------------------
-- account_limit_usage  账户限额使用  按日累计使用量
-- ----------------------------
CREATE TABLE `account_limit_usage` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `account_no` varchar(40) NOT NULL COMMENT '账户号',
  `limit_type` varchar(24) NOT NULL COMMENT '限额类型',
  `biz_date` date NOT NULL COMMENT '业务日期',
  `used_minor` bigint NOT NULL COMMENT '已用（分）',
  `biz_count` int NOT NULL COMMENT '笔数',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_account_limit_usage_account_no` (`account_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='账户限额使用';

-- ----------------------------
-- account_balance_snapshot  账户余额快照  每日一照，避免扫流水
-- ----------------------------
CREATE TABLE `account_balance_snapshot` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `account_no` varchar(40) NOT NULL COMMENT '账户号',
  `biz_date` date NOT NULL COMMENT '业务日期',
  `balance_minor` bigint NOT NULL COMMENT '余额（分）',
  `frozen_minor` bigint NOT NULL COMMENT '冻结（分）',
  `available_minor` bigint NOT NULL COMMENT '可用（分）',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_account_balance_snapshot_account_no` (`account_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='账户余额快照';

-- ----------------------------
-- account_statement  账户对账单  给商户或代理的周期账单
-- ----------------------------
CREATE TABLE `account_statement` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `statement_no` varchar(40) NOT NULL COMMENT '对账单号',
  `account_no` varchar(40) NOT NULL COMMENT '账户号',
  `period_start` date NOT NULL COMMENT '周期起',
  `period_end` date NOT NULL COMMENT '周期止',
  `open_minor` bigint NOT NULL COMMENT '期初（分）',
  `in_minor` bigint NOT NULL COMMENT '收入（分）',
  `out_minor` bigint NOT NULL COMMENT '支出（分）',
  `close_minor` bigint NOT NULL COMMENT '期末（分）',
  `status` varchar(16) NOT NULL COMMENT '状态：GENERATED/CONFIRMED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_account_statement_statement_no` (`statement_no`),
  KEY `idx_account_statement_account_no` (`account_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='账户对账单';

-- ----------------------------
-- wallet  钱包  商户、个人、代理各有一个多币种钱包
-- ----------------------------
CREATE TABLE `wallet` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `wallet_no` varchar(40) NOT NULL COMMENT '钱包号',
  `owner_type` varchar(16) NOT NULL COMMENT '归属类型：MERCHANT/PERSON/AGENT',
  `owner_no` varchar(40) NOT NULL COMMENT '归属对象号',
  `currency` varchar(3) NOT NULL COMMENT '币种',
  `balance_minor` bigint NOT NULL COMMENT '余额（分）',
  `status` varchar(16) NOT NULL COMMENT '状态：ACTIVE/FROZEN/CLOSED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_wallet_wallet_no` (`wallet_no`),
  KEY `idx_wallet_owner_type` (`owner_type`),
  KEY `idx_wallet_owner_no` (`owner_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='钱包';

-- ----------------------------
-- wallet_txn  钱包流水  每笔变动带余额快照
-- ----------------------------
CREATE TABLE `wallet_txn` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `txn_no` varchar(40) NOT NULL COMMENT '流水号',
  `wallet_no` varchar(40) NOT NULL COMMENT '钱包号',
  `biz_type` varchar(24) NOT NULL COMMENT '类型：TOPUP/PAY/REFUND/WITHDRAW/SETTLE',
  `direction` varchar(8) NOT NULL COMMENT '方向：IN/OUT',
  `amount_minor` bigint NOT NULL COMMENT '金额（分）',
  `balance_minor` bigint NOT NULL COMMENT '变动后余额（分）',
  `ref_no` varchar(60) DEFAULT NULL COMMENT '关联单号',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_wallet_txn_txn_no` (`txn_no`),
  KEY `idx_wallet_txn_wallet_no` (`wallet_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='钱包流水';

-- ----------------------------
-- wallet_topup  钱包充值  充值单与到账结果
-- ----------------------------
CREATE TABLE `wallet_topup` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `topup_no` varchar(40) NOT NULL COMMENT '充值号',
  `wallet_no` varchar(40) NOT NULL COMMENT '钱包号',
  `amount_minor` bigint NOT NULL COMMENT '金额（分）',
  `pay_channel` varchar(32) NOT NULL COMMENT '支付通道',
  `status` varchar(16) NOT NULL COMMENT '状态：PENDING/SUCCESS/FAILED',
  `paid_at` datetime(6) DEFAULT NULL COMMENT '到账时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_wallet_topup_topup_no` (`topup_no`),
  KEY `idx_wallet_topup_wallet_no` (`wallet_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='钱包充值';

-- ----------------------------
-- sub_account  分账账户  分账接收方的余额户
-- ----------------------------
CREATE TABLE `sub_account` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `sub_no` varchar(40) NOT NULL COMMENT '分账户号',
  `merchant_no` varchar(40) NOT NULL COMMENT '归属商户',
  `sub_type` varchar(16) NOT NULL COMMENT '类型：PLATFORM/SUPPLIER/STAFF/PARTNER',
  `currency` varchar(3) NOT NULL COMMENT '币种',
  `balance_minor` bigint NOT NULL COMMENT '余额（分）',
  `status` varchar(16) NOT NULL COMMENT '状态：ACTIVE/FROZEN',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_sub_account_sub_no` (`sub_no`),
  KEY `idx_sub_account_merchant_no` (`merchant_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='分账账户';

-- ----------------------------
-- sub_account_txn  分账账户流水  分入、分回、提现
-- ----------------------------
CREATE TABLE `sub_account_txn` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `txn_no` varchar(40) NOT NULL COMMENT '流水号',
  `sub_no` varchar(40) NOT NULL COMMENT '分账户号',
  `biz_type` varchar(16) NOT NULL COMMENT '类型：IN/RETURN/WITHDRAW',
  `amount_minor` bigint NOT NULL COMMENT '金额（分）',
  `balance_minor` bigint NOT NULL COMMENT '变动后余额（分）',
  `ref_no` varchar(60) DEFAULT NULL COMMENT '关联单号',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_sub_account_txn_txn_no` (`txn_no`),
  KEY `idx_sub_account_txn_sub_no` (`sub_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='分账账户流水';

-- ----------------------------
-- sub_account_settle  分账账户结算  分账户按周期出款
-- ----------------------------
CREATE TABLE `sub_account_settle` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `settle_no` varchar(40) NOT NULL COMMENT '结算号',
  `sub_no` varchar(40) NOT NULL COMMENT '分账户号',
  `period_end` date NOT NULL COMMENT '周期止',
  `amount_minor` bigint NOT NULL COMMENT '金额（分）',
  `status` varchar(16) NOT NULL COMMENT '状态：CALCULATED/PAID/FAILED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_sub_account_settle_settle_no` (`settle_no`),
  KEY `idx_sub_account_settle_sub_no` (`sub_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='分账账户结算';

-- ----------------------------
-- virtual_account  虚拟账户  一个银行户下派生多个虚拟户，靠附言入账
-- ----------------------------
CREATE TABLE `virtual_account` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `va_no` varchar(40) NOT NULL COMMENT '虚拟户号',
  `bank_account_no` varchar(40) NOT NULL COMMENT '所属银行账户',
  `va_type` varchar(16) NOT NULL COMMENT '类型：COLLECTION 收款/PAYOUT 付款',
  `assigned_merchant` varchar(40) DEFAULT NULL COMMENT '分配商户',
  `currency` varchar(3) NOT NULL COMMENT '币种',
  `status` varchar(16) NOT NULL COMMENT '状态：AVAILABLE/ASSIGNED/DISABLED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_virtual_account_va_no` (`va_no`),
  KEY `idx_virtual_account_bank_account_no` (`bank_account_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='虚拟账户';

-- ----------------------------
-- virtual_account_assign  虚拟户分配  虚拟户与商户的绑定历史
-- ----------------------------
CREATE TABLE `virtual_account_assign` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `va_no` varchar(40) NOT NULL COMMENT '虚拟户号',
  `merchant_no` varchar(40) NOT NULL COMMENT '商户号',
  `assigned_at` datetime(6) NOT NULL COMMENT '分配时间',
  `released_at` datetime(6) DEFAULT NULL COMMENT '释放时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_virtual_account_assign_va_no` (`va_no`),
  KEY `idx_virtual_account_assign_merchant_no` (`merchant_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='虚拟户分配';

-- ----------------------------
-- virtual_account_receipt  虚拟户入账  按附言匹配到虚拟户的收款
-- ----------------------------
CREATE TABLE `virtual_account_receipt` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `receipt_no` varchar(40) NOT NULL COMMENT '入账号',
  `va_no` varchar(40) NOT NULL COMMENT '虚拟户号',
  `amount_minor` bigint NOT NULL COMMENT '金额（分）',
  `payer_name` varchar(120) DEFAULT NULL COMMENT '付款人',
  `bank_ref` varchar(64) NOT NULL COMMENT '银行流水号',
  `received_at` datetime(6) NOT NULL COMMENT '到账时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_virtual_account_receipt_receipt_no` (`receipt_no`),
  KEY `idx_virtual_account_receipt_va_no` (`va_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='虚拟户入账';

-- ----------------------------
-- merchant_balance  商户余额  总余额拆成可用、冻结、未结算
-- ----------------------------
CREATE TABLE `merchant_balance` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `merchant_no` varchar(40) NOT NULL COMMENT '商户号',
  `currency` varchar(3) NOT NULL COMMENT '币种',
  `total_minor` bigint NOT NULL COMMENT '总余额（分）',
  `available_minor` bigint NOT NULL COMMENT '可用（分）',
  `frozen_minor` bigint NOT NULL COMMENT '冻结（分）',
  `unsettled_minor` bigint NOT NULL COMMENT '未结算（分）',
  `updated_at` datetime(6) NOT NULL COMMENT '更新时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_merchant_balance_merchant_no` (`merchant_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='商户余额';

-- ----------------------------
-- merchant_in_transit  商户在途资金  T 日交易、T+1 才清算的那笔钱
-- ----------------------------
CREATE TABLE `merchant_in_transit` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `merchant_no` varchar(40) NOT NULL COMMENT '商户号',
  `currency` varchar(3) NOT NULL COMMENT '币种',
  `biz_date` date NOT NULL COMMENT '业务日期',
  `amount_minor` bigint NOT NULL COMMENT '在途金额（分）',
  `expected_settle_date` date DEFAULT NULL COMMENT '预计结算日',
  `status` varchar(16) NOT NULL COMMENT '状态：IN_TRANSIT/SETTLED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_merchant_in_transit_merchant_no` (`merchant_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='商户在途资金';

-- ----------------------------
-- merchant_pending_settle  商户待结算  已清算未出款的钱
-- ----------------------------
CREATE TABLE `merchant_pending_settle` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `merchant_no` varchar(40) NOT NULL COMMENT '商户号',
  `currency` varchar(3) NOT NULL COMMENT '币种',
  `biz_date` date NOT NULL COMMENT '业务日期',
  `gross_minor` bigint NOT NULL COMMENT '交易额（分）',
  `fee_minor` bigint NOT NULL COMMENT '费用（分）',
  `net_minor` bigint NOT NULL COMMENT '待结净额（分）',
  `payout_no` varchar(40) DEFAULT NULL COMMENT '出款单号',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_merchant_pending_settle_merchant_no` (`merchant_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='商户待结算';

-- ----------------------------
-- reserve_account  保证金账户  高风险商户按比例留存
-- ----------------------------
CREATE TABLE `reserve_account` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `reserve_no` varchar(40) NOT NULL COMMENT '保证金号',
  `merchant_no` varchar(40) NOT NULL COMMENT '商户号',
  `currency` varchar(3) NOT NULL COMMENT '币种',
  `balance_minor` bigint NOT NULL COMMENT '余额（分）',
  `reserve_bps` int NOT NULL COMMENT '留存比例（万分比）',
  `status` varchar(16) NOT NULL COMMENT '状态：ACTIVE/RELEASED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_reserve_account_reserve_no` (`reserve_no`),
  KEY `idx_reserve_account_merchant_no` (`merchant_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='保证金账户';

-- ----------------------------
-- reserve_release  保证金释放  合作结束或风险解除后释放
-- ----------------------------
CREATE TABLE `reserve_release` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `release_no` varchar(40) NOT NULL COMMENT '释放号',
  `reserve_no` varchar(40) NOT NULL COMMENT '保证金号',
  `amount_minor` bigint NOT NULL COMMENT '金额（分）',
  `reason` varchar(200) DEFAULT NULL COMMENT '原因',
  `released_at` datetime(6) DEFAULT NULL COMMENT '释放时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_reserve_release_release_no` (`release_no`),
  KEY `idx_reserve_release_reserve_no` (`reserve_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='保证金释放';

-- ----------------------------
-- account_reconcile  账户账实核对  账面余额与银行余额每日对一次
-- ----------------------------
CREATE TABLE `account_reconcile` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `reconcile_no` varchar(40) NOT NULL COMMENT '核对号',
  `account_no` varchar(40) NOT NULL COMMENT '账户号',
  `biz_date` date NOT NULL COMMENT '日期',
  `book_minor` bigint NOT NULL COMMENT '账面（分）',
  `bank_minor` bigint NOT NULL COMMENT '银行（分）',
  `diff_minor` bigint NOT NULL COMMENT '差异（分）',
  `status` varchar(16) NOT NULL COMMENT '状态：MATCHED/DIFF/PENDING',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_account_reconcile_reconcile_no` (`reconcile_no`),
  KEY `idx_account_reconcile_account_no` (`account_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='账户账实核对';
