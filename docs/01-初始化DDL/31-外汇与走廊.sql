-- 领域：31-外汇与走廊（外汇与走廊）
-- 库：chaipay    表数：9
-- 说明：货币对、报价申请与使用、换汇分摊、外汇头寸与对冲、DCC 交易、跨境走廊与路由，把「换汇」从一次乘法变成一笔有据可查的业务。

-- ----------------------------
-- currency_pair  货币对  可交易货币对与精度
-- ----------------------------
CREATE TABLE `currency_pair` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `pair_code` varchar(16) NOT NULL COMMENT '货币对',
  `base_currency` varchar(3) NOT NULL COMMENT '卖出币种',
  `quote_currency` varchar(3) NOT NULL COMMENT '买入币种',
  `quote_precision` int NOT NULL COMMENT '报价精度（小数位）',
  `status` varchar(16) NOT NULL COMMENT '状态：ACTIVE/DISABLED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_currency_pair_pair_code` (`pair_code`),
  KEY `idx_currency_pair_base_currency` (`base_currency`),
  KEY `idx_currency_pair_quote_currency` (`quote_currency`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='货币对';

-- ----------------------------
-- fx_quote_request  报价请求  商户询价的记录
-- ----------------------------
CREATE TABLE `fx_quote_request` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `request_no` varchar(40) NOT NULL COMMENT '请求号',
  `merchant_no` varchar(40) NOT NULL COMMENT '商户号',
  `base_currency` varchar(3) NOT NULL COMMENT '卖出币种',
  `quote_currency` varchar(3) NOT NULL COMMENT '买入币种',
  `amount_minor` bigint NOT NULL COMMENT '金额（分）',
  `requested_at` datetime(6) NOT NULL COMMENT '请求时间',
  `status` varchar(16) NOT NULL COMMENT '状态：PENDING/QUOTED/REJECTED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_fx_quote_request_request_no` (`request_no`),
  KEY `idx_fx_quote_request_merchant_no` (`merchant_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='报价请求';

-- ----------------------------
-- fx_quote_usage  报价使用记录  锁汇报价被哪笔业务用掉了
-- ----------------------------
CREATE TABLE `fx_quote_usage` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `usage_no` varchar(40) NOT NULL COMMENT '使用号',
  `quote_no` varchar(40) NOT NULL COMMENT '报价号',
  `ref_no` varchar(60) NOT NULL COMMENT '业务单号',
  `used_amount_minor` bigint NOT NULL COMMENT '使用金额（分）',
  `used_at` datetime(6) NOT NULL COMMENT '使用时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_fx_quote_usage_usage_no` (`usage_no`),
  KEY `idx_fx_quote_usage_quote_no` (`quote_no`),
  KEY `idx_fx_quote_usage_ref_no` (`ref_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='报价使用记录';

-- ----------------------------
-- fx_deal_allocation  换汇分摊  一次换汇分摊到多笔交易
-- ----------------------------
CREATE TABLE `fx_deal_allocation` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `alloc_no` varchar(40) NOT NULL COMMENT '分摊号',
  `deal_no` varchar(40) NOT NULL COMMENT '成交号',
  `ref_type` varchar(16) NOT NULL COMMENT '业务类型：TRADE/PAYOUT',
  `ref_no` varchar(60) NOT NULL COMMENT '业务单号',
  `amount_minor` bigint NOT NULL COMMENT '分摊金额（分）',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_fx_deal_allocation_alloc_no` (`alloc_no`),
  KEY `idx_fx_deal_allocation_deal_no` (`deal_no`),
  KEY `idx_fx_deal_allocation_ref_no` (`ref_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='换汇分摊';

-- ----------------------------
-- fx_position  外汇头寸  各币种的长短头
-- ----------------------------
CREATE TABLE `fx_position` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `position_no` varchar(40) NOT NULL COMMENT '头寸号',
  `currency` varchar(3) NOT NULL COMMENT '币种',
  `position_date` date NOT NULL COMMENT '头寸日期',
  `long_minor` bigint NOT NULL COMMENT '多头（分）',
  `short_minor` bigint NOT NULL COMMENT '空头（分）',
  `net_minor` bigint NOT NULL COMMENT '净头寸（分）',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_fx_position_position_no` (`position_no`),
  KEY `idx_fx_position_currency` (`currency`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='外汇头寸';

-- ----------------------------
-- fx_hedge  外汇对冲  头寸超限时的远期或掉期
-- ----------------------------
CREATE TABLE `fx_hedge` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `hedge_no` varchar(40) NOT NULL COMMENT '对冲号',
  `currency` varchar(3) NOT NULL COMMENT '币种',
  `hedge_type` varchar(16) NOT NULL COMMENT '类型：FORWARD/SWAP/SPOT',
  `notional_minor` bigint NOT NULL COMMENT '名义本金（分）',
  `rate` decimal(18,6) NOT NULL COMMENT '约定汇率',
  `counterparty` varchar(80) DEFAULT NULL COMMENT '对手方',
  `status` varchar(16) NOT NULL COMMENT '状态：OPEN/CLOSED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_fx_hedge_hedge_no` (`hedge_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='外汇对冲';

-- ----------------------------
-- dcc_transaction  DCC 交易  消费者用本币付款的加价明细
-- ----------------------------
CREATE TABLE `dcc_transaction` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `dcc_no` varchar(40) NOT NULL COMMENT 'DCC 号',
  `attempt_no` varchar(40) NOT NULL COMMENT '支付尝试号',
  `original_currency` varchar(3) NOT NULL COMMENT '原币种',
  `dcc_currency` varchar(3) NOT NULL COMMENT '展示币种',
  `dcc_rate` decimal(18,6) NOT NULL COMMENT 'DCC 汇率',
  `markup_minor` bigint NOT NULL COMMENT '加价金额（分）',
  `accepted` tinyint NOT NULL COMMENT '消费者是否接受：1 是',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_dcc_transaction_dcc_no` (`dcc_no`),
  KEY `idx_dcc_transaction_attempt_no` (`attempt_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='DCC 交易';

-- ----------------------------
-- corridor  跨境走廊  从哪国到哪国的资金通路
-- ----------------------------
CREATE TABLE `corridor` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `corridor_code` varchar(32) NOT NULL COMMENT '走廊编码',
  `from_country` varchar(2) NOT NULL COMMENT '付款国',
  `to_country` varchar(2) NOT NULL COMMENT '收款国',
  `from_currency` varchar(3) NOT NULL COMMENT '付款币种',
  `to_currency` varchar(3) NOT NULL COMMENT '收款币种',
  `status` varchar(16) NOT NULL COMMENT '状态：ACTIVE/DISABLED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_corridor_corridor_code` (`corridor_code`),
  KEY `idx_corridor_from_country` (`from_country`),
  KEY `idx_corridor_to_country` (`to_country`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='跨境走廊';

-- ----------------------------
-- corridor_rule  走廊规则  每个走廊走哪些通道、限额多少
-- ----------------------------
CREATE TABLE `corridor_rule` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `rule_no` varchar(40) NOT NULL COMMENT '规则号',
  `corridor_code` varchar(32) NOT NULL COMMENT '走廊编码',
  `channel_code` varchar(40) NOT NULL COMMENT '通道编码',
  `priority` int NOT NULL COMMENT '优先级',
  `min_amount_minor` bigint NOT NULL COMMENT '最小金额（分）',
  `max_amount_minor` bigint NOT NULL COMMENT '最大金额（分）',
  `entity_no` varchar(40) DEFAULT NULL COMMENT '落地持牌主体号，指向 licensed_entity',
  `clearing_path` varchar(16) NOT NULL DEFAULT 'CARD' COMMENT '清算路径：CARD 卡组织/LOCAL 本地清算/WALLET 钱包双边',
  `settle_cycle` varchar(16) NOT NULL DEFAULT 'T+1' COMMENT '结算周期：T+0/T+1/T+3/WEEKLY',
  `daily_limit_minor` bigint NOT NULL DEFAULT 0 COMMENT '单日限额（收款币种最小单位），0 为不限',
  `requires_doc` tinyint NOT NULL DEFAULT 0 COMMENT '是否要求贸易背景单据：0 否 1 是',
  `payer_type` varchar(8) NOT NULL DEFAULT 'C' COMMENT '付款方类型：C 个人/B 企业',
  `status` varchar(16) NOT NULL COMMENT '状态：ENABLED/DISABLED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_corridor_rule_rule_no` (`rule_no`),
  KEY `idx_corridor_rule_corridor_code` (`corridor_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='走廊规则';
