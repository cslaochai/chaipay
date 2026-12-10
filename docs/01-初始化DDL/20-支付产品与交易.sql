-- 领域：20-支付产品与交易（支付产品与交易）
-- 库：chaipay    表数：30
-- 说明：产品是一层可配置的能力，交易是一棵有子单有商品有金额构成的树。授权、请款、撤销、预授权、代扣、分账各自成单，不再压在一张 intent 上。

-- ----------------------------
-- pay_product  支付产品  收单/分账/代付/钱包等产品定义
-- ----------------------------
CREATE TABLE `pay_product` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `product_code` varchar(32) NOT NULL COMMENT '产品编码',
  `product_name` varchar(80) NOT NULL COMMENT '产品名称',
  `product_type` varchar(24) NOT NULL COMMENT '类型：ACQUIRING 收单/PROFIT_SHARING 分账/PAYOUT 代付/WALLET 钱包/BILLING 计费',
  `settle_mode` varchar(16) NOT NULL COMMENT '结算方式：REALTIME 实时/T1 隔日/BATCH 批量',
  `sort_no` int NOT NULL COMMENT '排序号',
  `status` varchar(16) NOT NULL COMMENT '状态：ENABLED/DISABLED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_pay_product_product_code` (`product_code`),
  KEY `idx_pay_product_product_type` (`product_type`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='支付产品';

-- ----------------------------
-- pay_product_channel  产品通道绑定  一个产品可走哪些通道，带优先级
-- ----------------------------
CREATE TABLE `pay_product_channel` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `product_code` varchar(32) NOT NULL COMMENT '产品编码',
  `channel_code` varchar(40) NOT NULL COMMENT '通道编码',
  `priority` int NOT NULL COMMENT '优先级',
  `status` varchar(16) NOT NULL COMMENT '状态：ENABLED/DISABLED',
  `effective_from` datetime(6) DEFAULT NULL COMMENT '生效时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_pay_product_channel_product_code` (`product_code`),
  KEY `idx_pay_product_channel_channel_code` (`channel_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='产品通道绑定';

-- ----------------------------
-- pay_scene  支付场景  线上/线下/小程序/APP，场景决定可用产品与终端
-- ----------------------------
CREATE TABLE `pay_scene` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `scene_code` varchar(32) NOT NULL COMMENT '场景编码',
  `scene_name` varchar(60) NOT NULL COMMENT '场景名称',
  `product_code` varchar(32) NOT NULL COMMENT '所属产品',
  `terminal_type` varchar(16) NOT NULL COMMENT '终端类型：WEB/APP/MINI/H5/POS/QR',
  `status` varchar(16) NOT NULL COMMENT '状态：ENABLED/DISABLED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_pay_scene_scene_code` (`scene_code`),
  KEY `idx_pay_scene_product_code` (`product_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='支付场景';

-- ----------------------------
-- pay_method  支付方式  卡、钱包、转账、A2A、直扣、BNPL、现金凭证
-- ----------------------------
CREATE TABLE `pay_method` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `method_code` varchar(32) NOT NULL COMMENT '方式编码',
  `method_name` varchar(60) NOT NULL COMMENT '方式名称',
  `method_type` varchar(24) NOT NULL COMMENT '类型：CARD/WALLET/TRANSFER/A2A/DIRECT_DEBIT/BNPL/CASH',
  `country_code` varchar(2) NOT NULL COMMENT '适用国家',
  `status` varchar(16) NOT NULL COMMENT '状态：ENABLED/DISABLED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_pay_method_method_code` (`method_code`),
  KEY `idx_pay_method_method_type` (`method_type`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='支付方式';

-- ----------------------------
-- pay_method_limit  支付方式限额  按方式与币种设单笔、日、月限额
-- ----------------------------
CREATE TABLE `pay_method_limit` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `method_code` varchar(32) NOT NULL COMMENT '方式编码',
  `currency` varchar(3) NOT NULL COMMENT '币种',
  `single_limit_minor` bigint NOT NULL COMMENT '单笔限额（分）',
  `daily_limit_minor` bigint NOT NULL COMMENT '日限额（分）',
  `monthly_limit_minor` bigint NOT NULL COMMENT '月限额（分）',
  `status` varchar(16) NOT NULL COMMENT '状态：ENABLED/DISABLED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_pay_method_limit_method_code` (`method_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='支付方式限额';

-- ----------------------------
-- trade_item  交易商品明细  一笔交易的 SKU 行，优惠与开票都按行算
-- ----------------------------
CREATE TABLE `trade_item` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `trade_no` varchar(40) NOT NULL COMMENT '交易号',
  `item_no` int NOT NULL COMMENT '行号',
  `item_name` varchar(120) NOT NULL COMMENT '商品名称',
  `goods_id` varchar(64) DEFAULT NULL COMMENT '商品编码',
  `quantity` int NOT NULL COMMENT '数量',
  `unit_price_minor` bigint NOT NULL COMMENT '单价（分）',
  `amount_minor` bigint NOT NULL COMMENT '行金额（分）',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_trade_item_trade_no` (`trade_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='交易商品明细';

-- ----------------------------
-- trade_amount  交易金额构成  总额/可优惠/商家实收/用户实付/开票金额分开记
-- ----------------------------
CREATE TABLE `trade_amount` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `trade_no` varchar(40) NOT NULL COMMENT '交易号',
  `total_minor` bigint NOT NULL COMMENT '订单总额（分）',
  `discountable_minor` bigint NOT NULL COMMENT '可优惠金额（分）',
  `receipt_minor` bigint NOT NULL COMMENT '商家实收（分）',
  `buyer_pay_minor` bigint NOT NULL COMMENT '用户实付（分）',
  `invoice_minor` bigint NOT NULL COMMENT '开票金额（分）',
  `merchant_discount_minor` bigint NOT NULL COMMENT '商家优惠（分）',
  `platform_discount_minor` bigint NOT NULL COMMENT '平台优惠（分）',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_trade_amount_trade_no` (`trade_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='交易金额构成';

-- ----------------------------
-- trade_split  合单子单  一次支付收多个商户的钱，子单各自结算
-- ----------------------------
CREATE TABLE `trade_split` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `trade_no` varchar(40) NOT NULL COMMENT '主交易号',
  `sub_trade_no` varchar(40) NOT NULL COMMENT '子单号',
  `merchant_no` varchar(40) NOT NULL COMMENT '子单商户',
  `amount_minor` bigint NOT NULL COMMENT '子单金额（分）',
  `status` varchar(16) NOT NULL COMMENT '状态：INIT/SUCCESS/REFUNDED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_trade_split_trade_no` (`trade_no`),
  UNIQUE KEY `uk_trade_split_sub_trade_no` (`sub_trade_no`),
  KEY `idx_trade_split_merchant_no` (`merchant_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='合单子单';

-- ----------------------------
-- trade_status_log  交易状态流转  每次状态迁移留一条，便于还原时序
-- ----------------------------
CREATE TABLE `trade_status_log` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `trade_no` varchar(40) NOT NULL COMMENT '交易号',
  `from_status` varchar(24) NOT NULL COMMENT '原状态',
  `to_status` varchar(24) NOT NULL COMMENT '新状态',
  `reason` varchar(200) DEFAULT NULL COMMENT '变更原因',
  `operator` varchar(40) DEFAULT NULL COMMENT '操作方：SYSTEM/CHANNEL/OPERATOR',
  `changed_at` datetime(6) NOT NULL COMMENT '变更时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_trade_status_log_trade_no` (`trade_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='交易状态流转';

-- ----------------------------
-- trade_attach  交易附加数据  商品明细与场景信息，报文原样留存
-- ----------------------------
CREATE TABLE `trade_attach` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `trade_no` varchar(40) NOT NULL COMMENT '交易号',
  `attach` varchar(500) DEFAULT NULL COMMENT '商户附加数据',
  `goods_detail` longtext DEFAULT NULL COMMENT '商品明细报文',
  `scene_info` longtext DEFAULT NULL COMMENT '场景信息报文',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_trade_attach_trade_no` (`trade_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='交易附加数据';

-- ----------------------------
-- trade_ext  交易环境信息  设备、IP、UA，拒付举证与风控都要用
-- ----------------------------
CREATE TABLE `trade_ext` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `trade_no` varchar(40) NOT NULL COMMENT '交易号',
  `device_id` varchar(64) DEFAULT NULL COMMENT '设备标识',
  `client_ip` varchar(64) DEFAULT NULL COMMENT '客户端 IP',
  `user_agent` varchar(300) DEFAULT NULL COMMENT '浏览器 UA',
  `accept_language` varchar(32) DEFAULT NULL COMMENT '语言',
  `referer` varchar(300) DEFAULT NULL COMMENT '来源页',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_trade_ext_trade_no` (`trade_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='交易环境信息';

-- ----------------------------
-- auth_request  授权请求  送卡组织前的请求快照
-- ----------------------------
CREATE TABLE `auth_request` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `auth_no` varchar(40) NOT NULL COMMENT '授权号',
  `attempt_no` varchar(40) NOT NULL COMMENT '支付尝试号',
  `amount_minor` bigint NOT NULL COMMENT '授权金额（分）',
  `currency` varchar(3) NOT NULL COMMENT '币种',
  `request_time` datetime(6) NOT NULL COMMENT '请求时间',
  `channel_request_id` varchar(64) DEFAULT NULL COMMENT '通道请求号',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_auth_request_auth_no` (`auth_no`),
  KEY `idx_auth_request_attempt_no` (`attempt_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='授权请求';

-- ----------------------------
-- auth_result  授权结果  发卡行裁决结果与返回码
-- ----------------------------
CREATE TABLE `auth_result` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `auth_no` varchar(40) NOT NULL COMMENT '授权号',
  `result_code` varchar(16) NOT NULL COMMENT '结果码',
  `result_msg` varchar(200) DEFAULT NULL COMMENT '结果描述',
  `auth_code` varchar(16) DEFAULT NULL COMMENT '授权码',
  `rrn` varchar(32) DEFAULT NULL COMMENT '检索参考号 RRN',
  `response_time` datetime(6) NOT NULL COMMENT '响应时间',
  `cost_ms` int NOT NULL COMMENT '耗时（毫秒）',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_auth_result_auth_no` (`auth_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='授权结果';

-- ----------------------------
-- auth_hold  授权冻结  授权额度被占用、请款、释放的全过程
-- ----------------------------
CREATE TABLE `auth_hold` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `auth_no` varchar(40) NOT NULL COMMENT '授权号',
  `hold_minor` bigint NOT NULL COMMENT '冻结金额（分）',
  `captured_minor` bigint NOT NULL COMMENT '已请款（分）',
  `released_minor` bigint NOT NULL COMMENT '已释放（分）',
  `expire_at` datetime(6) NOT NULL COMMENT '冻结到期',
  `status` varchar(16) NOT NULL COMMENT '状态：HELD/PARTIAL_CAPTURED/CAPTURED/RELEASED/EXPIRED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_auth_hold_auth_no` (`auth_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='授权冻结';

-- ----------------------------
-- capture  请款单  授权转应收，支持部分请款与多次请款
-- ----------------------------
CREATE TABLE `capture` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `capture_no` varchar(40) NOT NULL COMMENT '请款号',
  `auth_no` varchar(40) NOT NULL COMMENT '授权号',
  `amount_minor` bigint NOT NULL COMMENT '请款金额（分）',
  `currency` varchar(3) NOT NULL COMMENT '币种',
  `status` varchar(16) NOT NULL COMMENT '状态：INIT/SUBMITTED/SUCCESS/FAILED',
  `captured_at` datetime(6) DEFAULT NULL COMMENT '请款成功时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_capture_capture_no` (`capture_no`),
  KEY `idx_capture_auth_no` (`auth_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='请款单';

-- ----------------------------
-- capture_item  请款明细  一次请款覆盖的多笔交易
-- ----------------------------
CREATE TABLE `capture_item` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `capture_no` varchar(40) NOT NULL COMMENT '请款号',
  `trade_no` varchar(40) NOT NULL COMMENT '交易号',
  `amount_minor` bigint NOT NULL COMMENT '金额（分）',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_capture_item_capture_no` (`capture_no`),
  KEY `idx_capture_item_trade_no` (`trade_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='请款明细';

-- ----------------------------
-- void_record  撤销记录  当日撤销，未清算前可撤
-- ----------------------------
CREATE TABLE `void_record` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `void_no` varchar(40) NOT NULL COMMENT '撤销号',
  `auth_no` varchar(40) NOT NULL COMMENT '授权号',
  `amount_minor` bigint NOT NULL COMMENT '撤销金额（分）',
  `reason` varchar(200) DEFAULT NULL COMMENT '撤销原因',
  `status` varchar(16) NOT NULL COMMENT '状态：INIT/SUCCESS/FAILED',
  `voided_at` datetime(6) DEFAULT NULL COMMENT '撤销时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_void_record_void_no` (`void_no`),
  KEY `idx_void_record_auth_no` (`auth_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='撤销记录';

-- ----------------------------
-- preauth  预授权  押金、租车、酒店场景先冻结后结算
-- ----------------------------
CREATE TABLE `preauth` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `preauth_no` varchar(40) NOT NULL COMMENT '预授权号',
  `attempt_no` varchar(40) NOT NULL COMMENT '支付尝试号',
  `amount_minor` bigint NOT NULL COMMENT '预授权金额（分）',
  `currency` varchar(3) NOT NULL COMMENT '币种',
  `hold_days` int NOT NULL COMMENT '冻结天数',
  `expire_at` datetime(6) NOT NULL COMMENT '到期时间',
  `status` varchar(16) NOT NULL COMMENT '状态：HELD/SETTLED/RELEASED/EXPIRED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_preauth_preauth_no` (`preauth_no`),
  KEY `idx_preauth_attempt_no` (`attempt_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='预授权';

-- ----------------------------
-- preauth_settle  预授权完成  按实际消费结算，剩余额度退回
-- ----------------------------
CREATE TABLE `preauth_settle` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `settle_no` varchar(40) NOT NULL COMMENT '完成号',
  `preauth_no` varchar(40) NOT NULL COMMENT '预授权号',
  `settle_amount_minor` bigint NOT NULL COMMENT '实际结算金额（分）',
  `status` varchar(16) NOT NULL COMMENT '状态：INIT/SUCCESS/FAILED',
  `settled_at` datetime(6) DEFAULT NULL COMMENT '完成时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_preauth_settle_settle_no` (`settle_no`),
  KEY `idx_preauth_settle_preauth_no` (`preauth_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='预授权完成';

-- ----------------------------
-- preauth_release  预授权解冻  整笔或部分释放冻结额度
-- ----------------------------
CREATE TABLE `preauth_release` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `release_no` varchar(40) NOT NULL COMMENT '解冻号',
  `preauth_no` varchar(40) NOT NULL COMMENT '预授权号',
  `release_amount_minor` bigint NOT NULL COMMENT '解冻金额（分）',
  `reason` varchar(200) DEFAULT NULL COMMENT '解冻原因',
  `released_at` datetime(6) DEFAULT NULL COMMENT '解冻时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_preauth_release_release_no` (`release_no`),
  KEY `idx_preauth_release_preauth_no` (`preauth_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='预授权解冻';

-- ----------------------------
-- refund_item  退款明细  一次退款覆盖的交易行
-- ----------------------------
CREATE TABLE `refund_item` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `refund_no` varchar(40) NOT NULL COMMENT '退款号',
  `trade_no` varchar(40) NOT NULL COMMENT '交易号',
  `amount_minor` bigint NOT NULL COMMENT '退款金额（分）',
  `reason` varchar(200) DEFAULT NULL COMMENT '退款原因',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_refund_item_refund_no` (`refund_no`),
  KEY `idx_refund_item_trade_no` (`trade_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='退款明细';

-- ----------------------------
-- refund_fee_return  退款费用回冲  退款时哪些费用退、哪些不退，逐项记
-- ----------------------------
CREATE TABLE `refund_fee_return` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `refund_no` varchar(40) NOT NULL COMMENT '退款号',
  `fee_type` varchar(24) NOT NULL COMMENT '费用类型',
  `return_minor` bigint NOT NULL COMMENT '回冲金额（分）',
  `currency` varchar(3) NOT NULL COMMENT '币种',
  `calc_rule` varchar(120) DEFAULT NULL COMMENT '回冲规则说明',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_refund_fee_return_refund_no` (`refund_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='退款费用回冲';

-- ----------------------------
-- agreement  代扣签约  用户授权商户按期扣款的合同关系
-- ----------------------------
CREATE TABLE `agreement` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `agreement_no` varchar(40) NOT NULL COMMENT '签约号',
  `merchant_no` varchar(40) NOT NULL COMMENT '商户号',
  `customer_id` varchar(64) NOT NULL COMMENT '客户标识（脱敏）',
  `method_code` varchar(32) NOT NULL COMMENT '支付方式',
  `sign_channel` varchar(16) NOT NULL COMMENT '签约渠道：H5/APP/MINI/PAPER',
  `status` varchar(16) NOT NULL COMMENT '状态：SIGNED/UNSIGNED/FROZEN',
  `signed_at` datetime(6) DEFAULT NULL COMMENT '签约时间',
  `expire_at` datetime(6) DEFAULT NULL COMMENT '到期时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_agreement_agreement_no` (`agreement_no`),
  KEY `idx_agreement_merchant_no` (`merchant_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='代扣签约';

-- ----------------------------
-- agreement_plan  扣款计划  按期扣款的周期与金额
-- ----------------------------
CREATE TABLE `agreement_plan` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `plan_no` varchar(40) NOT NULL COMMENT '计划号',
  `agreement_no` varchar(40) NOT NULL COMMENT '签约号',
  `period_type` varchar(16) NOT NULL COMMENT '周期：DAY/WEEK/MONTH/YEAR',
  `period_count` int NOT NULL COMMENT '周期数',
  `amount_minor` bigint NOT NULL COMMENT '每期金额（分）',
  `start_date` date NOT NULL COMMENT '开始日期',
  `end_date` date DEFAULT NULL COMMENT '结束日期',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_agreement_plan_plan_no` (`plan_no`),
  KEY `idx_agreement_plan_agreement_no` (`agreement_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='扣款计划';

-- ----------------------------
-- deduct_task  代扣任务  一次扣款一行，失败按策略重试
-- ----------------------------
CREATE TABLE `deduct_task` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `task_no` varchar(40) NOT NULL COMMENT '任务号',
  `plan_no` varchar(40) NOT NULL COMMENT '计划号',
  `agreement_no` varchar(40) NOT NULL COMMENT '签约号',
  `due_date` date NOT NULL COMMENT '应扣日期',
  `amount_minor` bigint NOT NULL COMMENT '扣款金额（分）',
  `retry_count` int NOT NULL COMMENT '重试次数',
  `status` varchar(16) NOT NULL COMMENT '状态：PENDING/SUCCESS/FAILED/CANCELLED',
  `executed_at` datetime(6) DEFAULT NULL COMMENT '执行时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_deduct_task_task_no` (`task_no`),
  KEY `idx_deduct_task_plan_no` (`plan_no`),
  KEY `idx_deduct_task_agreement_no` (`agreement_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='代扣任务';

-- ----------------------------
-- profit_sharing_order  分账单  一笔交易的钱分给多个接收方
-- ----------------------------
CREATE TABLE `profit_sharing_order` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `ps_no` varchar(40) NOT NULL COMMENT '分账单号',
  `trade_no` varchar(40) NOT NULL COMMENT '交易号',
  `total_minor` bigint NOT NULL COMMENT '分账总额（分）',
  `currency` varchar(3) NOT NULL COMMENT '币种',
  `status` varchar(16) NOT NULL COMMENT '状态：INIT/PROCESSING/FINISHED/RETURNED',
  `finished_at` datetime(6) DEFAULT NULL COMMENT '完成时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_profit_sharing_order_ps_no` (`ps_no`),
  KEY `idx_profit_sharing_order_trade_no` (`trade_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='分账单';

-- ----------------------------
-- profit_sharing_receiver  分账接收方  分账单下每个收款方与金额
-- ----------------------------
CREATE TABLE `profit_sharing_receiver` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `receiver_no` varchar(40) NOT NULL COMMENT '接收方号',
  `ps_no` varchar(40) NOT NULL COMMENT '分账单号',
  `receiver_type` varchar(16) NOT NULL COMMENT '类型：MERCHANT/PERSON/PLATFORM',
  `receiver_account` varchar(40) NOT NULL COMMENT '收款账户',
  `ratio_bps` int DEFAULT NULL COMMENT '分成比例（万分比）',
  `amount_minor` bigint NOT NULL COMMENT '分账金额（分）',
  `status` varchar(16) NOT NULL COMMENT '状态：PENDING/SUCCESS/FAILED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_profit_sharing_receiver_receiver_no` (`receiver_no`),
  KEY `idx_profit_sharing_receiver_ps_no` (`ps_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='分账接收方';

-- ----------------------------
-- profit_sharing_detail  分账明细  接收方维度的执行结果
-- ----------------------------
CREATE TABLE `profit_sharing_detail` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `ps_no` varchar(40) NOT NULL COMMENT '分账单号',
  `receiver_no` varchar(40) NOT NULL COMMENT '接收方号',
  `amount_minor` bigint NOT NULL COMMENT '金额（分）',
  `result_code` varchar(16) DEFAULT NULL COMMENT '结果码',
  `fail_reason` varchar(200) DEFAULT NULL COMMENT '失败原因',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_profit_sharing_detail_ps_no` (`ps_no`),
  KEY `idx_profit_sharing_detail_receiver_no` (`receiver_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='分账明细';

-- ----------------------------
-- profit_sharing_return  分账回退  退款时把已分出去的钱追回
-- ----------------------------
CREATE TABLE `profit_sharing_return` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `return_no` varchar(40) NOT NULL COMMENT '回退号',
  `ps_no` varchar(40) NOT NULL COMMENT '分账单号',
  `receiver_no` varchar(40) NOT NULL COMMENT '接收方号',
  `amount_minor` bigint NOT NULL COMMENT '回退金额（分）',
  `status` varchar(16) NOT NULL COMMENT '状态：INIT/SUCCESS/FAILED',
  `returned_at` datetime(6) DEFAULT NULL COMMENT '回退时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_profit_sharing_return_return_no` (`return_no`),
  KEY `idx_profit_sharing_return_ps_no` (`ps_no`),
  KEY `idx_profit_sharing_return_receiver_no` (`receiver_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='分账回退';

-- ----------------------------
-- profit_sharing_rule  分账规则  按比例或固定额预设分账，交易后自动分
-- ----------------------------
CREATE TABLE `profit_sharing_rule` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `rule_no` varchar(40) NOT NULL COMMENT '规则号',
  `merchant_no` varchar(40) NOT NULL COMMENT '商户号',
  `receiver_account` varchar(40) NOT NULL COMMENT '接收方账户',
  `ratio_bps` int NOT NULL COMMENT '比例（万分比）',
  `fixed_minor` bigint NOT NULL COMMENT '固定金额（分）',
  `priority` int NOT NULL COMMENT '优先级',
  `status` varchar(16) NOT NULL COMMENT '状态：ENABLED/DISABLED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_profit_sharing_rule_rule_no` (`rule_no`),
  KEY `idx_profit_sharing_rule_merchant_no` (`merchant_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='分账规则';
