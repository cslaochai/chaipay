-- 领域：12-跨境与外汇（币种·牌价·换汇成交·涉外申报·真实性材料·DCC·3DS·卡令牌）
-- 库：chaipay    表数：8
-- 说明：跨境的复杂度全在这几处：交易币种≠清算币种≠结算币种，中间要换汇；换汇受 T+1 结售汇约束；
--       每笔跨境收付都要能逐笔还原到申报；卡侧还要 3DS 与 DCC。

-- ----------------------------
-- currency  币种字典  小数位不是都两位，日元 0 位、科威特第纳尔 3 位，算错就是资损
-- ----------------------------
CREATE TABLE `currency` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `currency_code` varchar(3) NOT NULL COMMENT 'ISO 4217 币种码',
  `name_cn` varchar(40) NOT NULL COMMENT '中文名',
  `name_en` varchar(60) DEFAULT NULL COMMENT '英文名',
  `minor_unit` int NOT NULL DEFAULT 2 COMMENT '小数位（分位）',
  `country_code` varchar(2) DEFAULT NULL COMMENT '主要流通国家',
  `is_settle` tinyint NOT NULL DEFAULT 0 COMMENT '是否可作结算币种：1 是',
  `is_quote` tinyint NOT NULL DEFAULT 0 COMMENT '是否可作报价币种：1 是',
  `status` varchar(12) NOT NULL COMMENT '状态：ACTIVE/DISABLED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_currency_code` (`currency_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='币种字典';

-- ----------------------------
-- fx_rate_history  牌价历史  合作银行给的中间价/买入价/卖出价，按时间留档，报价可溯源
-- ----------------------------
CREATE TABLE `fx_rate_history` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `rate_no` varchar(40) NOT NULL COMMENT '记录号',
  `base_currency` varchar(3) NOT NULL COMMENT '卖出币种',
  `quote_currency` varchar(3) NOT NULL COMMENT '买入币种',
  `rate_type` varchar(12) NOT NULL COMMENT '类型：MID 中间价/BID 买入/ASK 卖出/BANK 银行挂牌',
  `rate` decimal(18,6) NOT NULL COMMENT '汇率',
  `source` varchar(24) NOT NULL COMMENT '来源：BANK 合作银行/PUBLIC 公开牌价/MANUAL 手工',
  `effective_date` date NOT NULL COMMENT '适用日期',
  `quoted_at` datetime(6) NOT NULL COMMENT '报价时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_fx_rate_no` (`rate_no`),
  KEY `idx_fx_rate_pair` (`base_currency`, `quote_currency`, `rate_type`, `effective_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='汇率牌价历史';

-- ----------------------------
-- fx_deal  换汇成交  报价（fx_quote）是意向，成交才是事实；结售汇必须留银行流水号
-- ----------------------------
CREATE TABLE `fx_deal` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `deal_no` varchar(40) NOT NULL COMMENT '成交号',
  `deal_type` varchar(16) NOT NULL COMMENT '类型：SETTLE 结汇/SALE 售汇/BUY 买入/SELL 卖出',
  `base_currency` varchar(3) NOT NULL COMMENT '卖出币种',
  `quote_currency` varchar(3) NOT NULL COMMENT '买入币种',
  `amount_minor` bigint NOT NULL COMMENT '卖出金额（分）',
  `rate` decimal(18,6) NOT NULL COMMENT '成交汇率',
  `converted_minor` bigint NOT NULL COMMENT '买入金额（分）',
  `quote_no` varchar(40) DEFAULT NULL COMMENT '关联锁汇报价号',
  `bank_ref` varchar(64) DEFAULT NULL COMMENT '银行成交流水号',
  `deal_date` date NOT NULL COMMENT '成交日期',
  `value_date` date DEFAULT NULL COMMENT '起息日',
  `status` varchar(12) NOT NULL COMMENT '状态：PENDING/SUCCESS/FAILED/REVERSED',
  `voucher_no` varchar(40) DEFAULT NULL COMMENT '生成的凭证号',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_fx_deal_no` (`deal_no`),
  KEY `idx_fx_deal_date` (`deal_date`),
  KEY `idx_fx_deal_quote` (`quote_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='换汇成交';

-- ----------------------------
-- declaration  涉外收付申报  逐笔还原到交易编码，单笔 5 万美元以上单独报
-- ----------------------------
CREATE TABLE `declaration` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `declaration_no` varchar(40) NOT NULL COMMENT '申报号',
  `biz_type` varchar(16) NOT NULL COMMENT '收付类型：COLLECTION 涉外收款/PAYMENT 涉外付款',
  `ref_type` varchar(16) NOT NULL COMMENT '关联类型：TRADE 交易/PAYOUT 出款/REFUND 退款',
  `ref_no` varchar(60) NOT NULL COMMENT '关联单号',
  `merchant_no` varchar(40) DEFAULT NULL COMMENT '商户号',
  `amount_minor` bigint NOT NULL COMMENT '金额（分）',
  `currency` varchar(3) NOT NULL COMMENT '币种',
  `amount_usd_minor` bigint DEFAULT NULL COMMENT '折美元金额（分），监管口径按美元统计',
  `trade_code` varchar(12) NOT NULL COMMENT '国际收支交易编码，如 223029 其他私人旅行',
  `payer_name` varchar(120) DEFAULT NULL COMMENT '付款人',
  `payee_name` varchar(120) DEFAULT NULL COMMENT '收款人',
  `country_code` varchar(2) DEFAULT NULL COMMENT '对方国家/地区',
  `declare_type` varchar(12) NOT NULL COMMENT '申报方式：SELF 直接申报/AGENT 间接申报（银行代报）',
  `status` varchar(16) NOT NULL COMMENT '状态：PENDING/SUBMITTED/ACCEPTED/REJECTED/CORRECTED',
  `bank_ref` varchar(64) DEFAULT NULL COMMENT '银行/数字外管回执号',
  `submitted_at` datetime(6) DEFAULT NULL COMMENT '报送时间',
  `accepted_at` datetime(6) DEFAULT NULL COMMENT '受理时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_declaration_no` (`declaration_no`),
  KEY `idx_declaration_ref` (`ref_no`),
  KEY `idx_declaration_status` (`status`, `submitted_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='涉外收付申报';

-- ----------------------------
-- trade_doc  交易真实性材料  外汇业务的核心义务：每笔钱都要能还原到一笔真实交易
-- ----------------------------
CREATE TABLE `trade_doc` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `doc_no` varchar(40) NOT NULL COMMENT '材料号',
  `ref_type` varchar(16) NOT NULL COMMENT '关联类型：TRADE 交易/PAYOUT 出款/DECLARATION 申报',
  `ref_no` varchar(60) NOT NULL COMMENT '关联单号',
  `merchant_no` varchar(40) DEFAULT NULL COMMENT '商户号',
  `doc_type` varchar(24) NOT NULL COMMENT '材料类型：ORDER 订单/LOGISTICS 物流/INVOICE 发票/CONTRACT 合同/CUSTOMS 报关单/SCREENSHOT 网站截图',
  `doc_ref_no` varchar(64) DEFAULT NULL COMMENT '材料编号（订单号、运单号）',
  `amount_minor` bigint DEFAULT NULL COMMENT '材料金额（分）',
  `currency` varchar(3) DEFAULT NULL COMMENT '材料币种',
  `file_url` varchar(400) DEFAULT NULL COMMENT '文件地址',
  `verify_status` varchar(12) NOT NULL COMMENT '核验状态：PENDING/PASSED/REJECTED',
  `verify_by` varchar(40) DEFAULT NULL COMMENT '核验人',
  `verified_at` datetime(6) DEFAULT NULL COMMENT '核验时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_trade_doc_no` (`doc_no`),
  KEY `idx_trade_doc_ref` (`ref_no`, `doc_type`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='交易真实性材料';

-- ----------------------------
-- dcc_rule  DCC 规则  让消费者用本币付款，加价部分是我们的收入，也是投诉高发点
-- ----------------------------
CREATE TABLE `dcc_rule` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `rule_no` varchar(40) NOT NULL COMMENT '规则号',
  `scope` varchar(16) NOT NULL COMMENT '范围：GLOBAL/MERCHANT/COUNTRY/CARD_BRAND',
  `scope_ref` varchar(40) DEFAULT NULL COMMENT '范围取值',
  `base_currency` varchar(3) NOT NULL COMMENT '交易币种',
  `quote_currency` varchar(3) NOT NULL COMMENT '对客展示币种',
  `markup_bps` int NOT NULL COMMENT 'DCC 加价（万分比）',
  `enabled` tinyint NOT NULL DEFAULT 1 COMMENT '是否启用：1 是',
  `effective_from` datetime(6) NOT NULL COMMENT '生效时间',
  `effective_to` datetime(6) DEFAULT NULL COMMENT '失效时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_dcc_rule_no` (`rule_no`),
  KEY `idx_dcc_scope` (`scope`, `scope_ref`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='DCC 动态货币转换规则';

-- ----------------------------
-- three_ds_verification  3DS 验证记录  强客户认证的凭证，拒付举证时靠它赢
-- ----------------------------
CREATE TABLE `three_ds_verification` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `verify_no` varchar(40) NOT NULL COMMENT '验证号',
  `intent_no` varchar(40) NOT NULL COMMENT '支付意图号',
  `attempt_no` varchar(40) DEFAULT NULL COMMENT '支付尝试号',
  `ds_version` varchar(8) NOT NULL COMMENT '协议版本：2.1/2.2',
  `result` varchar(20) NOT NULL COMMENT '结果：AUTHENTICATED 已认证/ATTEMPTED 尝试认证/FAILED 失败/NOT_ENROLLED 未注册',
  `eci` varchar(4) DEFAULT NULL COMMENT 'ECI 值',
  `cavv` varchar(64) DEFAULT NULL COMMENT 'CAVV 认证值',
  `ds_trans_id` varchar(64) DEFAULT NULL COMMENT 'DS 交易号',
  `challenge_flag` tinyint NOT NULL DEFAULT 0 COMMENT '是否走过挑战流程：1 是',
  `duration_ms` int DEFAULT NULL COMMENT '耗时（毫秒）',
  `verified_at` datetime(6) NOT NULL COMMENT '验证时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_3ds_verify_no` (`verify_no`),
  KEY `idx_3ds_intent` (`intent_no`),
  KEY `idx_3ds_result` (`result`, `verified_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='3DS 验证记录';

-- ----------------------------
-- card_token  卡令牌  只存令牌与后四位，不落 PAN，PCI 范围最小化
-- ----------------------------
CREATE TABLE `card_token` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `token_no` varchar(40) NOT NULL COMMENT '令牌号',
  `merchant_no` varchar(40) DEFAULT NULL COMMENT '归属商户，网络令牌可为空',
  `token_type` varchar(16) NOT NULL COMMENT '令牌类型：NETWORK 卡组织令牌/MERCHANT 商户令牌',
  `card_brand` varchar(16) NOT NULL COMMENT '卡组织',
  `bin` varchar(8) NOT NULL COMMENT '卡 BIN（前六位）',
  `last4` varchar(4) NOT NULL COMMENT '卡号后四位',
  `expiry_month` int DEFAULT NULL COMMENT '有效期月',
  `expiry_year` int DEFAULT NULL COMMENT '有效期年',
  `card_country` varchar(2) DEFAULT NULL COMMENT '发卡国',
  `status` varchar(12) NOT NULL COMMENT '状态：ACTIVE/EXPIRED/REVOKED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_card_token_no` (`token_no`),
  KEY `idx_card_token_bin` (`bin`, `card_brand`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='卡令牌';