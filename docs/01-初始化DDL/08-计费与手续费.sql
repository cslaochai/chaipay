-- 领域：08-计费与手续费（规则·阶梯·定价快照·费用明细·商户账单）
-- 库：chaipay    表数：5
-- 说明：跨境收单的收入是「interchange + assessment + markup」三段拆出来的，商户看到的是净额入账。
--       没有逐笔费用明细，就算不出这一笔赚了多少，也解释不了对账时的费用差。

-- ----------------------------
-- fee_rule  计费规则  谁付、按什么算、算多少，一行一条规则，按维度组合命中
-- ----------------------------
CREATE TABLE `fee_rule` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `rule_no` varchar(40) NOT NULL COMMENT '规则号',
  `rule_name` varchar(80) NOT NULL COMMENT '规则名称',
  `scope` varchar(16) NOT NULL COMMENT '作用范围：GLOBAL 全局/CHANNEL 通道/PRODUCT 产品/MERCHANT 商户',
  `scope_ref` varchar(40) DEFAULT NULL COMMENT '范围取值：通道编码、产品编码或商户号',
  `fee_type` varchar(24) NOT NULL COMMENT '费用类型：INTERCHANGE 交换费/ASSESSMENT 卡组织费/MARKUP 收单加价/FX_MARKUP 换汇加点/CROSS_BORDER 跨境费/CHARGEBACK 拒付费/PAYOUT 出款费/SERVICE 服务费',
  `payer` varchar(16) NOT NULL COMMENT '承担方：MERCHANT 商户/PLATFORM 平台/CUSTOMER 消费者',
  `calc_mode` varchar(12) NOT NULL COMMENT '计费方式：PERCENT 比例/FIXED 固定/TIER 阶梯',
  `base_field` varchar(16) NOT NULL DEFAULT 'AMOUNT' COMMENT '计费基数：AMOUNT 金额/COUNT 笔数',
  `currency` varchar(3) NOT NULL COMMENT '计费币种',
  `priority` int NOT NULL DEFAULT 100 COMMENT '优先级，数字小的先命中',
  `effective_from` datetime(6) NOT NULL COMMENT '生效时间',
  `effective_to` datetime(6) DEFAULT NULL COMMENT '失效时间',
  `status` varchar(12) NOT NULL COMMENT '状态：ENABLED/DISABLED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_fee_rule_no` (`rule_no`),
  KEY `idx_fee_rule_scope` (`scope`, `scope_ref`, `fee_type`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='计费规则';

-- ----------------------------
-- fee_rule_tier  阶梯档位  同一规则下的金额区间与对应费率
-- ----------------------------
CREATE TABLE `fee_rule_tier` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `rule_no` varchar(40) NOT NULL COMMENT '规则号',
  `tier_no` int NOT NULL COMMENT '档位序号，从 1 开始',
  `from_minor` bigint NOT NULL COMMENT '区间起（分，含）',
  `to_minor` bigint DEFAULT NULL COMMENT '区间止（分，含），空表示上不封顶',
  `rate_bps` int DEFAULT NULL COMMENT '费率（万分比）',
  `fixed_fee_minor` bigint DEFAULT NULL COMMENT '固定费（分）',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_tier_rule` (`rule_no`, `tier_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='计费阶梯档位';

-- ----------------------------
-- pricing_snapshot  定价快照  下单时把命中的费率钉在这一笔上，之后改价不影响存量交易
-- ----------------------------
CREATE TABLE `pricing_snapshot` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `snapshot_no` varchar(40) NOT NULL COMMENT '快照号',
  `intent_no` varchar(40) NOT NULL COMMENT '支付意图号',
  `merchant_no` varchar(40) NOT NULL COMMENT '商户号',
  `plan_no` varchar(40) DEFAULT NULL COMMENT '命中的费率方案号',
  `scheme` varchar(16) DEFAULT NULL COMMENT '卡组织',
  `card_type` varchar(12) DEFAULT NULL COMMENT '卡种',
  `region` varchar(32) DEFAULT NULL COMMENT '区域',
  `gross_minor` bigint NOT NULL COMMENT '交易金额（分）',
  `currency` varchar(3) NOT NULL COMMENT '交易币种',
  `merchant_fee_minor` bigint NOT NULL DEFAULT 0 COMMENT '向商户收取的费用（分）',
  `platform_cost_minor` bigint NOT NULL DEFAULT 0 COMMENT '我方付给通道/卡组织的成本（分）',
  `revenue_minor` bigint NOT NULL DEFAULT 0 COMMENT '毛利（分）= 商户费 - 成本',
  `fx_rate` decimal(18,6) DEFAULT NULL COMMENT '定价时参考汇率',
  `priced_at` datetime(6) NOT NULL COMMENT '定价时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_pricing_snapshot_no` (`snapshot_no`),
  KEY `idx_pricing_intent` (`intent_no`),
  KEY `idx_pricing_merchant` (`merchant_no`, `priced_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='交易定价快照';

-- ----------------------------
-- fee_detail  费用明细  一行一个费用分项，交易/退款/拒付/出款/换汇都能挂
-- 这是全套表里最不该省的一张：没有它，净额无法还原
-- ----------------------------
CREATE TABLE `fee_detail` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `fee_no` varchar(40) NOT NULL COMMENT '费用流水号',
  `biz_type` varchar(16) NOT NULL COMMENT '业务类型：CAPTURE 请款/REFUND 退款/CHARGEBACK 拒付/PAYOUT 出款/FX 换汇/ADJUST 调账',
  `ref_no` varchar(60) NOT NULL COMMENT '业务单号（尝试号、退款号、出款号等）',
  `intent_no` varchar(40) DEFAULT NULL COMMENT '支付意图号，便于按笔汇总',
  `merchant_no` varchar(40) NOT NULL COMMENT '商户号',
  `channel_code` varchar(40) DEFAULT NULL COMMENT '通道编码',
  `fee_type` varchar(24) NOT NULL COMMENT '费用类型：INTERCHANGE/ASSESSMENT/MARKUP/FX_MARKUP/CROSS_BORDER/CHARGEBACK/PAYOUT/SERVICE',
  `payer` varchar(16) NOT NULL COMMENT '承担方：MERCHANT/PLATFORM/CUSTOMER',
  `calc_base_minor` bigint DEFAULT NULL COMMENT '计费基数（分）',
  `rate_bps` int DEFAULT NULL COMMENT '实际执行费率（万分比）',
  `fixed_fee_minor` bigint DEFAULT NULL COMMENT '固定费（分）',
  `fee_minor` bigint NOT NULL COMMENT '费用金额（分，原币）',
  `currency` varchar(3) NOT NULL COMMENT '费用币种',
  `settle_currency` varchar(3) DEFAULT NULL COMMENT '结算币种',
  `settle_rate` decimal(18,6) DEFAULT NULL COMMENT '折算汇率',
  `fee_minor_settle` bigint DEFAULT NULL COMMENT '折结算币种后的费用（分）',
  `charge_date` date NOT NULL COMMENT '计费日期（日切）',
  `status` varchar(12) NOT NULL COMMENT '状态：ESTIMATED 预估/CONFIRMED 已确认/REVERSED 已冲正',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_fee_no` (`fee_no`),
  KEY `idx_fee_ref` (`ref_no`, `fee_type`),
  KEY `idx_fee_merchant_date` (`merchant_no`, `charge_date`),
  KEY `idx_fee_intent` (`intent_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='逐笔费用明细';

-- ----------------------------
-- fee_bill  商户费用账单  一个商户一个周期一张，是给商户看的「这笔钱怎么少的」
-- ----------------------------
CREATE TABLE `fee_bill` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `bill_no` varchar(40) NOT NULL COMMENT '账单号',
  `merchant_no` varchar(40) NOT NULL COMMENT '商户号',
  `period_start` date NOT NULL COMMENT '周期起',
  `period_end` date NOT NULL COMMENT '周期止',
  `currency` varchar(3) NOT NULL COMMENT '账单币种',
  `biz_count` int NOT NULL DEFAULT 0 COMMENT '交易笔数',
  `gross_minor` bigint NOT NULL DEFAULT 0 COMMENT '交易总额（分）',
  `refund_minor` bigint NOT NULL DEFAULT 0 COMMENT '退款额（分）',
  `chargeback_minor` bigint NOT NULL DEFAULT 0 COMMENT '拒付额（分）',
  `fee_minor` bigint NOT NULL DEFAULT 0 COMMENT '费用合计（分）',
  `fx_cost_minor` bigint NOT NULL DEFAULT 0 COMMENT '换汇成本（分）',
  `adjust_minor` bigint NOT NULL DEFAULT 0 COMMENT '调账（分，可负）',
  `net_minor` bigint NOT NULL DEFAULT 0 COMMENT '净额（分）',
  `status` varchar(12) NOT NULL COMMENT '状态：DRAFT 生成中/CONFIRMED 已确认/INVOICED 已开票',
  `confirmed_at` datetime(6) DEFAULT NULL COMMENT '确认时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_fee_bill_no` (`bill_no`),
  UNIQUE KEY `uk_fee_bill_scope` (`merchant_no`, `period_start`, `period_end`, `currency`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='商户费用账单';