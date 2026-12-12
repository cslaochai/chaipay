-- 领域：10-清算结算与出款（清算文件·清算明细·出款单·出款明细·结算日历·银行回执）
-- 库：chaipay    表数：6
-- 说明：结算方向是两段。第一段「机构 ↔ 卡组织/收单行」靠清算文件，第二段「我们 ↔ 商户」靠出款单。
--       原来的 settlement_batch 只覆盖第一段的汇总，缺文件、缺逐笔、缺出款，商户那一段其实没闭环。

-- ----------------------------
-- clearing_file  清算文件  卡组织/通道给的回单文件，先落头再解析，解析失败可重跑
-- ----------------------------
CREATE TABLE `clearing_file` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `file_no` varchar(40) NOT NULL COMMENT '文件号',
  `channel_code` varchar(40) NOT NULL COMMENT '通道编码',
  `file_type` varchar(16) NOT NULL COMMENT '文件类型：TRADE 交易明细/FEE 费用/CHARGEBACK 拒付/SETTLE 结算汇总',
  `biz_date` date NOT NULL COMMENT '清算日期',
  `currency` varchar(3) NOT NULL COMMENT '清算币种',
  `file_name` varchar(200) NOT NULL COMMENT '文件名',
  `file_url` varchar(400) DEFAULT NULL COMMENT '文件地址',
  `file_md5` varchar(64) DEFAULT NULL COMMENT '文件校验和，防重复与篡改',
  `record_count` int NOT NULL DEFAULT 0 COMMENT '记录条数',
  `total_amount_minor` bigint NOT NULL DEFAULT 0 COMMENT '金额合计（分）',
  `parse_status` varchar(12) NOT NULL COMMENT '解析状态：PENDING/PARSING/PARSED/FAILED',
  `parsed_at` datetime(6) DEFAULT NULL COMMENT '解析完成时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_clearing_file_no` (`file_no`),
  UNIQUE KEY `uk_clearing_file_scope` (`channel_code`, `file_type`, `biz_date`, `currency`),
  KEY `idx_clearing_file_status` (`parse_status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='清算文件登记';

-- ----------------------------
-- clearing_item  清算明细  文件解析出来的逐笔记录，费用三段在这里拆开
-- ----------------------------
CREATE TABLE `clearing_item` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `file_no` varchar(40) NOT NULL COMMENT '文件号',
  `channel_code` varchar(40) NOT NULL COMMENT '通道编码',
  `biz_date` date NOT NULL COMMENT '清算日期',
  `txn_type` varchar(16) NOT NULL COMMENT '交易类型：SALE 消费/REFUND 退款/CHARGEBACK 拒付/ADJUST 调整',
  `channel_ref` varchar(64) NOT NULL COMMENT '通道/卡组织流水号',
  `attempt_no` varchar(40) DEFAULT NULL COMMENT '匹配到的支付尝试号',
  `intent_no` varchar(40) DEFAULT NULL COMMENT '支付意图号',
  `gross_minor` bigint NOT NULL COMMENT '交易金额（分）',
  `interchange_minor` bigint NOT NULL DEFAULT 0 COMMENT '交换费（分，付发卡行）',
  `scheme_fee_minor` bigint NOT NULL DEFAULT 0 COMMENT '卡组织费（分）',
  `other_fee_minor` bigint NOT NULL DEFAULT 0 COMMENT '其他费用（分，跨境费/服务费等）',
  `net_minor` bigint NOT NULL COMMENT '净额（分）= gross - 各项费用',
  `currency` varchar(3) NOT NULL COMMENT '交易币种',
  `settle_currency` varchar(3) DEFAULT NULL COMMENT '清算币种',
  `settle_rate` decimal(18,6) DEFAULT NULL COMMENT '清算汇率',
  `card_brand` varchar(16) DEFAULT NULL COMMENT '卡组织',
  `card_type` varchar(12) DEFAULT NULL COMMENT '卡种',
  `country_code` varchar(2) DEFAULT NULL COMMENT '发卡国',
  `txn_time` datetime(6) NOT NULL COMMENT '交易发生时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_clearing_item_ref` (`channel_code`, `channel_ref`, `txn_type`),
  KEY `idx_clearing_item_file` (`file_no`),
  KEY `idx_clearing_item_attempt` (`attempt_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='清算明细';

-- ----------------------------
-- settlement_payout  商户出款单  我们该给商户打多少钱，一张单就是一次打款指令
-- ----------------------------
CREATE TABLE `settlement_payout` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `payout_no` varchar(40) NOT NULL COMMENT '出款单号',
  `merchant_no` varchar(40) NOT NULL COMMENT '商户号',
  `settle_account_no` varchar(40) NOT NULL COMMENT '收款结算账户',
  `currency` varchar(3) NOT NULL COMMENT '结算币种（打给商户的币种）',
  `period_start` date NOT NULL COMMENT '结算周期起',
  `period_end` date NOT NULL COMMENT '结算周期止',
  `item_count` int NOT NULL DEFAULT 0 COMMENT '明细笔数',
  `gross_minor` bigint NOT NULL DEFAULT 0 COMMENT '交易总额（分）',
  `refund_minor` bigint NOT NULL DEFAULT 0 COMMENT '退款额（分）',
  `chargeback_minor` bigint NOT NULL DEFAULT 0 COMMENT '拒付额（分）',
  `fee_minor` bigint NOT NULL DEFAULT 0 COMMENT '费用合计（分）',
  `fx_cost_minor` bigint NOT NULL DEFAULT 0 COMMENT '换汇成本（分）',
  `adjust_minor` bigint NOT NULL DEFAULT 0 COMMENT '调账（分）',
  `net_minor` bigint NOT NULL COMMENT '出款净额（分）',
  `fx_rate` decimal(18,6) DEFAULT NULL COMMENT '本次出款使用的换汇汇率',
  `fx_deal_no` varchar(40) DEFAULT NULL COMMENT '关联换汇成交号',
  `status` varchar(16) NOT NULL COMMENT '状态：CALCULATED/PENDING_APPROVAL/SUBMITTED/SUCCESS/FAILED/RETURNED/REJECTED',
  `submitted_at` datetime(6) DEFAULT NULL COMMENT '提交银行时间',
  `completed_at` datetime(6) DEFAULT NULL COMMENT '到账时间',
  `bank_receipt_no` varchar(40) DEFAULT NULL COMMENT '银行回执号',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_payout_no` (`payout_no`),
  KEY `idx_payout_merchant` (`merchant_no`, `period_end`),
  KEY `idx_payout_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='商户出款单';

-- ----------------------------
-- payout_item  出款明细  净额是怎么组成的：gross + refund + chargeback + fee + fx + adjust
-- 这张表是「商户问为什么少了两万块」时的唯一答案
-- ----------------------------
CREATE TABLE `payout_item` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `payout_no` varchar(40) NOT NULL COMMENT '出款单号',
  `source_type` varchar(16) NOT NULL COMMENT '来源类型：TRADE 交易/REFUND 退款/CHARGEBACK 拒付/FEE 费用/ADJUST 调账/FX 换汇',
  `source_no` varchar(60) NOT NULL COMMENT '来源单号',
  `biz_date` date NOT NULL COMMENT '业务日期',
  `amount_minor` bigint NOT NULL COMMENT '原币金额（分，退款拒付为负）',
  `currency` varchar(3) NOT NULL COMMENT '原币币种',
  `amount_settle_minor` bigint NOT NULL COMMENT '折结算币种金额（分）',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_payout_item_no` (`payout_no`),
  KEY `idx_payout_item_source` (`source_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='出款明细';

-- ----------------------------
-- payout_schedule  结算日历与规则  T+1 还是 T+3、几点切、多少钱起打、遇节假日怎么办
-- ----------------------------
CREATE TABLE `payout_schedule` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `schedule_no` varchar(40) NOT NULL COMMENT '规则号',
  `scope` varchar(16) NOT NULL COMMENT '作用范围：MERCHANT/CHANNEL/PRODUCT/CURRENCY',
  `scope_ref` varchar(40) DEFAULT NULL COMMENT '范围取值',
  `cycle_type` varchar(16) NOT NULL COMMENT '周期：T0 实时/T1/T3/WEEKLY 周结/MONTHLY 月结',
  `cutoff_time` varchar(8) NOT NULL DEFAULT '23:59:59' COMMENT '日切时点，之后算次日',
  `min_amount_minor` bigint NOT NULL DEFAULT 0 COMMENT '起打金额（分），不足顺延（微信跨境就是 800USD 等值起打）',
  `currency` varchar(3) NOT NULL COMMENT '适用币种',
  `holiday_rule` varchar(16) NOT NULL DEFAULT 'NEXT' COMMENT '节假日规则：NEXT 顺延/WORKDAY 提前到最近工作日/NONE 不顺延',
  `status` varchar(12) NOT NULL COMMENT '状态：ENABLED/DISABLED',
  `effective_from` datetime(6) NOT NULL COMMENT '生效时间',
  `effective_to` datetime(6) DEFAULT NULL COMMENT '失效时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_schedule_no` (`schedule_no`),
  KEY `idx_schedule_scope` (`scope`, `scope_ref`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='结算日历与出款规则';

-- ----------------------------
-- bank_receipt  银行回执  出款提交后的落地凭证，失败与退票必须留痕
-- ----------------------------
CREATE TABLE `bank_receipt` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `receipt_no` varchar(40) NOT NULL COMMENT '回执号',
  `payout_no` varchar(40) NOT NULL COMMENT '出款单号',
  `fund_account_no` varchar(40) NOT NULL COMMENT '付款资金账户',
  `bank_ref_no` varchar(64) DEFAULT NULL COMMENT '银行指令号',
  `amount_minor` bigint NOT NULL COMMENT '金额（分）',
  `currency` varchar(3) NOT NULL COMMENT '币种',
  `result` varchar(12) NOT NULL COMMENT '结果：SUCCESS/FAILED/RETURNED',
  `fail_reason` varchar(300) DEFAULT NULL COMMENT '失败原因（户名不符、账户冻结等）',
  `returned_amount_minor` bigint DEFAULT NULL COMMENT '退票金额（分）',
  `returned_at` datetime(6) DEFAULT NULL COMMENT '退票时间',
  `received_at` datetime(6) NOT NULL COMMENT '回执到达时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_bank_receipt_no` (`receipt_no`),
  KEY `idx_receipt_payout` (`payout_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='银行回执';