-- 领域：05-支付账户（账户·流水·充值·提现）
-- 库：chaipay    表数：4
-- 说明：账户余额与流水、账本分录、充值/提现单据、渠道回单四面核对；余额只由流水推动。

-- ----------------------------
-- pay_account  支付账户  可用余额与冻结余额分列，限额在开户时定死
-- ----------------------------
CREATE TABLE `pay_account` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `account_no` varchar(40) NOT NULL COMMENT '账户号',
  `owner_type` varchar(16) NOT NULL COMMENT '开户主体类型：BUYER/MERCHANT/PLATFORM',
  `owner_id` varchar(64) NOT NULL COMMENT '开户主体标识',
  `owner_name` varchar(64) NOT NULL COMMENT '开户主体名称',
  `currency` varchar(3) NOT NULL COMMENT '账户币种',
  `available_minor` bigint NOT NULL COMMENT '可用余额（分）',
  `frozen_minor` bigint NOT NULL COMMENT '冻结余额（分）',
  `single_limit_minor` bigint NOT NULL COMMENT '单笔限额（分）',
  `daily_limit_minor` bigint NOT NULL COMMENT '日累计限额（分）',
  `status` varchar(16) NOT NULL COMMENT '状态：ACTIVE/FROZEN/CLOSED',
  `created_at` datetime(6) NOT NULL COMMENT '开户时间',
  `updated_at` datetime(6) NOT NULL COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_pay_account_no` (`account_no`),
  KEY `idx_pay_account_owner` (`owner_type`,`owner_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='支付账户';

-- ----------------------------
-- pay_account_txn  账户流水  每次余额变动一条，记变动后的余额快照，便于逐笔对平
-- ----------------------------
CREATE TABLE `pay_account_txn` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `txn_no` varchar(40) NOT NULL COMMENT '流水号',
  `account_no` varchar(40) NOT NULL COMMENT '账户号',
  `biz_type` varchar(24) NOT NULL COMMENT '业务类型：RECHARGE/WITHDRAW/FREEZE/UNFREEZE/PAY',
  `biz_no` varchar(64) NOT NULL COMMENT '业务单号',
  `direction` varchar(8) NOT NULL COMMENT '方向：IN 入账 / OUT 出账',
  `amount_minor` bigint NOT NULL COMMENT '变动金额（分）',
  `available_after_minor` bigint NOT NULL COMMENT '变动后可用余额（分）',
  `frozen_after_minor` bigint NOT NULL COMMENT '变动后冻结余额（分）',
  `remark` varchar(120) DEFAULT NULL COMMENT '备注',
  `created_at` datetime(6) NOT NULL COMMENT '记账时间',
  PRIMARY KEY (`id`),
  KEY `idx_pay_txn_account` (`account_no`,`id`),
  KEY `idx_pay_txn_biz` (`biz_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='账户流水';

-- ----------------------------
-- pay_recharge_order  充值单  有有效期，超时关闭；到账以渠道回单为准
-- ----------------------------
CREATE TABLE `pay_recharge_order` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `recharge_no` varchar(40) NOT NULL COMMENT '充值单号',
  `account_no` varchar(40) NOT NULL COMMENT '账户号',
  `amount_minor` bigint NOT NULL COMMENT '充值金额（分）',
  `currency` varchar(3) NOT NULL COMMENT '币种',
  `channel` varchar(16) NOT NULL COMMENT '充值渠道',
  `channel_txn_no` varchar(64) DEFAULT NULL COMMENT '渠道流水号',
  `status` varchar(16) NOT NULL COMMENT '状态：PENDING/SUCCESS/CLOSED',
  `close_reason` varchar(120) DEFAULT NULL COMMENT '关闭原因',
  `paid_at` datetime(6) DEFAULT NULL COMMENT '到账时间',
  `expire_at` datetime(6) NOT NULL COMMENT '过期时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_recharge_no` (`recharge_no`),
  KEY `idx_recharge_account` (`account_no`,`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='充值单';

-- ----------------------------
-- pay_withdraw_order  提现单  先冻结后出账，失败原路解冻
-- ----------------------------
CREATE TABLE `pay_withdraw_order` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `withdraw_no` varchar(40) NOT NULL COMMENT '提现单号',
  `account_no` varchar(40) NOT NULL COMMENT '账户号',
  `amount_minor` bigint NOT NULL COMMENT '提现金额（分）',
  `fee_minor` bigint NOT NULL COMMENT '提现手续费（分）',
  `currency` varchar(3) NOT NULL COMMENT '币种',
  `status` varchar(16) NOT NULL COMMENT '状态：APPLIED/SUCCESS/FAILED',
  `channel_txn_no` varchar(64) DEFAULT NULL COMMENT '渠道流水号',
  `arrive_date` date NOT NULL COMMENT '预计到账日',
  `fail_reason` varchar(120) DEFAULT NULL COMMENT '失败原因',
  `finished_at` datetime(6) DEFAULT NULL COMMENT '完成时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_withdraw_no` (`withdraw_no`),
  KEY `idx_withdraw_account` (`account_no`,`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='提现单';
