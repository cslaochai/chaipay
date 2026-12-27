-- 领域：04-开放平台（扫码交易·平台退款·异步通知）
-- 库：chaipay    表数：3
-- 说明：类支付宝的扫码支付侧，app_id + 商户签名进入，out_trade_no / out_refund_no 对商户幂等。

-- ----------------------------
-- chaipay_trade  扫码交易  out_trade_no 是商户单号，trade_no 是平台单号，两者都唯一
-- ----------------------------
CREATE TABLE `chaipay_trade` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `trade_no` varchar(64) NOT NULL COMMENT '平台交易号',
  `out_trade_no` varchar(64) NOT NULL COMMENT '商户订单号',
  `app_id` varchar(32) NOT NULL COMMENT '开放平台应用号',
  `merchant_no` varchar(40) NOT NULL COMMENT '商户号',
  `subject` varchar(128) NOT NULL COMMENT '交易标题',
  `amount_minor` bigint NOT NULL COMMENT '交易金额（分）',
  `refunded_amount_minor` bigint NOT NULL COMMENT '累计已退金额（分）',
  `currency` varchar(3) NOT NULL COMMENT '币种',
  `status` varchar(20) NOT NULL COMMENT '状态：WAIT_BUYER_PAY/TRADE_SUCCESS/TRADE_CLOSED/TRADE_FINISHED',
  `buyer_id` varchar(64) DEFAULT NULL COMMENT '付款方标识',
  `qr_code` varchar(300) DEFAULT NULL COMMENT '收银台二维码内容',
  `notify_url` varchar(300) DEFAULT NULL COMMENT '商户异步通知地址',
  `applied` bit(1) DEFAULT NULL COMMENT '是否已通知到账',
  `paid_at` datetime(6) DEFAULT NULL COMMENT '支付时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  `updated_at` datetime(6) NOT NULL COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_cp_trade_no` (`trade_no`),
  UNIQUE KEY `uk_cp_out_trade_no` (`out_trade_no`),
  KEY `idx_cp_paid_at` (`paid_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='开放平台扫码交易';

-- ----------------------------
-- chaipay_refund  平台退款单  交易表只有一个累计已退金额，按 out_refund_no 幂等才能分辨重试
-- ----------------------------
CREATE TABLE `chaipay_refund` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `trade_no` varchar(64) NOT NULL COMMENT '平台交易号',
  `out_trade_no` varchar(64) NOT NULL COMMENT '商户订单号',
  `out_refund_no` varchar(64) NOT NULL COMMENT '商户退款单号',
  `refund_no` varchar(64) NOT NULL COMMENT '平台退款单号',
  `amount_minor` bigint NOT NULL COMMENT '退款金额（分）',
  `currency` varchar(3) NOT NULL COMMENT '币种',
  `status` varchar(20) NOT NULL COMMENT '状态：REFUND_SUCCESS/REFUND_FAILED',
  `reason` varchar(200) DEFAULT NULL COMMENT '退款原因',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_cp_out_refund_no` (`out_refund_no`),
  KEY `idx_cp_refund_trade_no` (`trade_no`),
  KEY `idx_cp_refund_created` (`created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='开放平台退款单';

-- ----------------------------
-- chaipay_notify_task  异步通知任务  失败可重投，退避时间落在 next_retry_at
-- ----------------------------
CREATE TABLE `chaipay_notify_task` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `trade_no` varchar(64) NOT NULL COMMENT '平台交易号',
  `payload` longtext NOT NULL COMMENT '通知报文',
  `state` varchar(12) NOT NULL COMMENT '状态：PENDING/SUCCESS/FAILED',
  `attempt` int NOT NULL COMMENT '已尝试次数',
  `last_response` varchar(500) DEFAULT NULL COMMENT '上次响应摘要',
  `next_retry_at` datetime(6) NOT NULL COMMENT '下次重试时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_cp_task_state` (`state`,`next_retry_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='异步通知任务';
