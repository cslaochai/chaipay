-- 领域：01-支付核心（支付意图·支付尝试·退款·幂等·风控）
-- 库：chaipay    表数：5
-- 说明：MySQL 8 建表脚本，空库按 01→06 顺序执行。主键一律 bigint，由应用侧雪花算法生成，列上不带 AUTO_INCREMENT。

-- ----------------------------
-- payment_intent  支付意图  商户的一笔收款诉求，重试只新增 attempt，intent_no 对商户恒定
-- ----------------------------
CREATE TABLE `payment_intent` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `intent_no` varchar(40) NOT NULL COMMENT '支付意图号',
  `merchant_no` varchar(40) NOT NULL COMMENT '商户号',
  `merchant_name` varchar(80) NOT NULL COMMENT '商户名称快照',
  `order_no` varchar(80) NOT NULL COMMENT '商户订单号，参与幂等校验',
  `amount_minor` bigint NOT NULL COMMENT '交易金额（分）',
  `currency` varchar(3) NOT NULL COMMENT '交易币种',
  `settle_currency` varchar(3) NOT NULL COMMENT '结算币种',
  `settle_amount_minor` bigint NOT NULL COMMENT '结算金额（分）',
  `fee_minor` bigint NOT NULL COMMENT '商户承担的手续费（分）',
  `platform_fee_minor` bigint NOT NULL COMMENT '平台留存收入（分）',
  `channel_cost_minor` bigint NOT NULL COMMENT '通道成本（分）',
  `capture_mode` varchar(10) NOT NULL COMMENT '请款方式：AUTO/MANUAL',
  `status` varchar(24) NOT NULL COMMENT '状态：CREATED/AUTHORIZING/AUTHORIZED/CAPTURED/PARTIALLY_REFUNDED/REFUNDED/CANCELED/FAILED',
  `refunded_amount_minor` bigint NOT NULL COMMENT '累计已退金额（分）',
  `channel_code` varchar(40) DEFAULT NULL COMMENT '成交通道',
  `country` varchar(2) DEFAULT NULL COMMENT '发卡行国家',
  `card_bin` varchar(8) DEFAULT NULL COMMENT '卡 BIN 前 8 位',
  `payment_method` varchar(20) DEFAULT NULL COMMENT '支付方式',
  `fx_quote_no` varchar(40) DEFAULT NULL COMMENT '锁汇报价单号',
  `fx_rate` decimal(18,6) DEFAULT NULL COMMENT '锁汇汇率',
  `risk_decision` varchar(10) DEFAULT NULL COMMENT '风控结论：PASS/REJECT/STEP_UP',
  `risk_reason` varchar(200) DEFAULT NULL COMMENT '风控原因',
  `risk_at` datetime(6) DEFAULT NULL COMMENT '风控决策时间，链路时间轴用',
  `fail_reason` varchar(200) DEFAULT NULL COMMENT '失败原因',
  `captured_at` datetime(6) DEFAULT NULL COMMENT '请款时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  `updated_at` datetime(6) NOT NULL COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_intent_no` (`intent_no`),
  KEY `idx_intent_merchant` (`merchant_no`),
  KEY `idx_intent_status` (`status`),
  KEY `idx_intent_captured` (`status`, `captured_at`),
  KEY `idx_intent_created` (`created_at`, `id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='支付意图';

-- ----------------------------
-- payment_attempt  支付尝试  一次路由到某条通道的扣款，决策原因与延迟都落在这一行
-- ----------------------------
CREATE TABLE `payment_attempt` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `attempt_no` varchar(40) NOT NULL COMMENT '支付尝试号',
  `intent_no` varchar(40) NOT NULL COMMENT '支付意图号',
  `amount_minor` bigint NOT NULL COMMENT '尝试金额（分）',
  `currency` varchar(3) NOT NULL COMMENT '交易币种',
  `settle_amount_minor` bigint NOT NULL COMMENT '换算后的结算金额（分）',
  `fee_minor` bigint NOT NULL COMMENT '商户手续费（分）',
  `platform_fee_minor` bigint NOT NULL COMMENT '平台留存（分）',
  `channel_cost_minor` bigint NOT NULL COMMENT '通道成本（分）',
  `channel_code` varchar(40) NOT NULL COMMENT '通道编码',
  `channel_name` varchar(80) NOT NULL COMMENT '通道名称快照',
  `channel_ref` varchar(64) DEFAULT NULL COMMENT '通道侧流水号',
  `status` varchar(16) NOT NULL COMMENT '状态：PENDING_3DS/PENDING_PAY/SUCCEEDED/DECLINED/TIMEOUT_UNKNOWN/ERROR',
  `route_score` double NOT NULL COMMENT '路由打分',
  `route_reason` varchar(500) DEFAULT NULL COMMENT '路由决策原因',
  `decline_code` varchar(40) DEFAULT NULL COMMENT '通道拒绝码',
  `message` varchar(200) DEFAULT NULL COMMENT '通道返回信息',
  `latency_ms` int NOT NULL COMMENT '通道耗时（毫秒）',
  `settled` bit(1) NOT NULL COMMENT '是否已进清算批次',
  `settlement_batch_no` varchar(40) DEFAULT NULL COMMENT '清算批次号',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  `finished_at` datetime(6) DEFAULT NULL COMMENT '完成时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_attempt_no` (`attempt_no`),
  KEY `idx_attempt_intent` (`intent_no`),
  KEY `idx_attempt_created` (`created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='支付尝试';

-- ----------------------------
-- refund  退款  按 intent_no + refund_no 记一笔，退款成功后由账本出反向分录
-- ----------------------------
CREATE TABLE `refund` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `refund_no` varchar(40) NOT NULL COMMENT '退款单号',
  `intent_no` varchar(40) NOT NULL COMMENT '原支付意图号',
  `merchant_no` varchar(40) NOT NULL COMMENT '商户号',
  `amount_minor` bigint NOT NULL COMMENT '退款金额（分）',
  `currency` varchar(3) NOT NULL COMMENT '退款币种',
  `settle_amount_minor` bigint NOT NULL COMMENT '结算口径退款金额（分）',
  `fee_minor` bigint NOT NULL COMMENT '退还的手续费（分）',
  `status` varchar(12) NOT NULL COMMENT '状态：CREATED（代客退款待复核）/SUCCEEDED/FAILED',
  `channel_ref` varchar(64) DEFAULT NULL COMMENT '通道退款流水号',
  `reason` varchar(200) DEFAULT NULL COMMENT '退款原因',
  `ticket_no` varchar(40) DEFAULT NULL COMMENT '关联客服工单号，代客退款的依据；商户自己发起的退款为空',
  `operator` varchar(40) DEFAULT NULL COMMENT '操作人，审批通过的单子记审批人',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_refund_no` (`refund_no`),
  KEY `idx_refund_intent` (`intent_no`),
  KEY `idx_refund_created` (`created_at`, `id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='退款单';

-- ----------------------------
-- idempotency_record  幂等记录  商户号 + 幂等键唯一，重放时回放上次响应
-- ----------------------------
CREATE TABLE `idempotency_record` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `merchant_no` varchar(40) NOT NULL COMMENT '商户号',
  `idem_key` varchar(80) NOT NULL COMMENT '商户侧幂等键',
  `request_hash` varchar(64) NOT NULL COMMENT '请求指纹，同键不同体直接拒',
  `status` varchar(15) NOT NULL COMMENT '状态：IN_PROGRESS/COMPLETED/FAILED',
  `response_ref` varchar(80) DEFAULT NULL COMMENT '上次响应引用（单号）',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  `expires_at` datetime(6) NOT NULL COMMENT '过期时间，过期后可清理',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_idem` (`merchant_no`,`idem_key`),
  KEY `idx_idem_expire` (`expires_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='幂等记录';

-- ----------------------------
-- risk_event  风控事件  规则命中的一笔流水，按规则、通道、商户出统计
-- ----------------------------
CREATE TABLE `risk_event` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `intent_no` varchar(40) DEFAULT NULL COMMENT '支付意图号',
  `merchant_no` varchar(40) NOT NULL COMMENT '商户号',
  `decision` varchar(10) NOT NULL COMMENT '结论：PASS/REJECT/STEP_UP',
  `score` int NOT NULL COMMENT '风险分',
  `reason` varchar(200) NOT NULL COMMENT '命中规则说明',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='风控事件';
