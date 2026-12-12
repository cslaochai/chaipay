-- 领域：27-清结算与出款（清结算与出款）
-- 库：chaipay    表数：17
-- 说明：批量出款、出款通道与路由、结算日历、暂扣与释放、退票、审批与通知，出款是资金链上风险最高的一段。

-- ----------------------------
-- payout_batch  批量出款批次  一次提交多笔，银行按批回执
-- ----------------------------
CREATE TABLE `payout_batch` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `batch_no` varchar(40) NOT NULL COMMENT '批次号',
  `batch_type` varchar(16) NOT NULL COMMENT '类型：MERCHANT 商户/AGENT 代理/SUB 分账户',
  `currency` varchar(3) NOT NULL COMMENT '币种',
  `item_count` int NOT NULL COMMENT '笔数',
  `total_minor` bigint NOT NULL COMMENT '合计（分）',
  `status` varchar(16) NOT NULL COMMENT '状态：CREATED/SUBMITTED/PARTIAL/SUCCESS/FAILED',
  `submitted_at` datetime(6) DEFAULT NULL COMMENT '提交时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_payout_batch_batch_no` (`batch_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='批量出款批次';

-- ----------------------------
-- payout_batch_item  批量出款明细  批次内每笔出款
-- ----------------------------
CREATE TABLE `payout_batch_item` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `batch_no` varchar(40) NOT NULL COMMENT '批次号',
  `payout_no` varchar(40) NOT NULL COMMENT '出款单号',
  `amount_minor` bigint NOT NULL COMMENT '金额（分）',
  `status` varchar(16) NOT NULL COMMENT '状态：PENDING/SUCCESS/FAILED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_payout_batch_item_batch_no` (`batch_no`),
  KEY `idx_payout_batch_item_payout_no` (`payout_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='批量出款明细';

-- ----------------------------
-- payout_channel  出款通道  银行代付、钱包代付、卡代付
-- ----------------------------
CREATE TABLE `payout_channel` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `channel_code` varchar(40) NOT NULL COMMENT '通道编码',
  `channel_name` varchar(80) NOT NULL COMMENT '通道名称',
  `channel_type` varchar(24) NOT NULL COMMENT '类型：BANK/WALLET/CARD',
  `country_code` varchar(2) NOT NULL COMMENT '国家',
  `status` varchar(16) NOT NULL COMMENT '状态：ACTIVE/DISABLED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_payout_channel_channel_code` (`channel_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='出款通道';

-- ----------------------------
-- payout_channel_config  出款通道配置  每个通道的单笔区间与费用
-- ----------------------------
CREATE TABLE `payout_channel_config` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `channel_code` varchar(40) NOT NULL COMMENT '通道编码',
  `currency` varchar(3) NOT NULL COMMENT '币种',
  `min_amount_minor` bigint NOT NULL COMMENT '最小金额（分）',
  `max_amount_minor` bigint NOT NULL COMMENT '最大金额（分）',
  `fee_minor` bigint NOT NULL COMMENT '通道费（分）',
  `status` varchar(16) NOT NULL COMMENT '状态：ENABLED/DISABLED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_payout_channel_config_channel_code` (`channel_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='出款通道配置';

-- ----------------------------
-- payout_route  出款路由  按币种与国家选通道
-- ----------------------------
CREATE TABLE `payout_route` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `route_no` varchar(40) NOT NULL COMMENT '路由号',
  `currency` varchar(3) NOT NULL COMMENT '币种',
  `country_code` varchar(2) NOT NULL COMMENT '国家',
  `channel_code` varchar(40) NOT NULL COMMENT '通道编码',
  `priority` int NOT NULL COMMENT '优先级',
  `status` varchar(16) NOT NULL COMMENT '状态：ENABLED/DISABLED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_payout_route_route_no` (`route_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='出款路由';

-- ----------------------------
-- payout_fee  出款费用  一笔出款收多少、成本多少
-- ----------------------------
CREATE TABLE `payout_fee` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `fee_no` varchar(40) NOT NULL COMMENT '费用号',
  `payout_no` varchar(40) NOT NULL COMMENT '出款单号',
  `fee_type` varchar(24) NOT NULL COMMENT '类型：CHANNEL_FEE/SERVICE_FEE/FX_FEE',
  `amount_minor` bigint NOT NULL COMMENT '金额（分）',
  `currency` varchar(3) NOT NULL COMMENT '币种',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_payout_fee_fee_no` (`fee_no`),
  KEY `idx_payout_fee_payout_no` (`payout_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='出款费用';

-- ----------------------------
-- settlement_calendar  结算日历  工作日与节假日决定顺延
-- ----------------------------
CREATE TABLE `settlement_calendar` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `calendar_no` varchar(40) NOT NULL COMMENT '日历号',
  `country_code` varchar(2) NOT NULL COMMENT '国家',
  `biz_date` date NOT NULL COMMENT '日期',
  `day_type` varchar(16) NOT NULL COMMENT '类型：WORKDAY/HOLIDAY/WEEKEND',
  `name` varchar(60) DEFAULT NULL COMMENT '节日名称',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_settlement_calendar_calendar_no` (`calendar_no`),
  KEY `idx_settlement_calendar_country_code` (`country_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='结算日历';

-- ----------------------------
-- settlement_cycle_config  结算周期配置  按范围设 T+N 与日切
-- ----------------------------
CREATE TABLE `settlement_cycle_config` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `config_no` varchar(40) NOT NULL COMMENT '配置号',
  `scope` varchar(16) NOT NULL COMMENT '范围：GLOBAL/MERCHANT/CHANNEL/CURRENCY',
  `scope_ref` varchar(40) NOT NULL COMMENT '范围取值',
  `cycle_type` varchar(16) NOT NULL COMMENT '周期：T0/T1/T3/WEEKLY/MONTHLY',
  `cutoff_time` varchar(8) NOT NULL COMMENT '日切时点',
  `status` varchar(16) NOT NULL COMMENT '状态：ENABLED/DISABLED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_settlement_cycle_config_config_no` (`config_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='结算周期配置';

-- ----------------------------
-- settlement_hold  结算暂扣  风险、争议、保证金导致的暂扣
-- ----------------------------
CREATE TABLE `settlement_hold` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `hold_no` varchar(40) NOT NULL COMMENT '暂扣号',
  `merchant_no` varchar(40) NOT NULL COMMENT '商户号',
  `hold_type` varchar(24) NOT NULL COMMENT '类型：RISK/DISPUTE/RESERVE/MANUAL',
  `amount_minor` bigint NOT NULL COMMENT '金额（分）',
  `currency` varchar(3) NOT NULL COMMENT '币种',
  `reason` varchar(300) NOT NULL COMMENT '原因',
  `status` varchar(16) NOT NULL COMMENT '状态：HOLDING/RELEASED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_settlement_hold_hold_no` (`hold_no`),
  KEY `idx_settlement_hold_merchant_no` (`merchant_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='结算暂扣';

-- ----------------------------
-- settlement_release  暂扣释放  解除暂扣并回到可结算余额
-- ----------------------------
CREATE TABLE `settlement_release` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `release_no` varchar(40) NOT NULL COMMENT '释放号',
  `hold_no` varchar(40) NOT NULL COMMENT '暂扣号',
  `amount_minor` bigint NOT NULL COMMENT '金额（分）',
  `released_at` datetime(6) NOT NULL COMMENT '释放时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_settlement_release_release_no` (`release_no`),
  KEY `idx_settlement_release_hold_no` (`hold_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='暂扣释放';

-- ----------------------------
-- bank_return  退票  户名不符、账户冻结被退回
-- ----------------------------
CREATE TABLE `bank_return` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `return_no` varchar(40) NOT NULL COMMENT '退票号',
  `payout_no` varchar(40) NOT NULL COMMENT '出款单号',
  `return_code` varchar(16) NOT NULL COMMENT '退回码',
  `amount_minor` bigint NOT NULL COMMENT '金额（分）',
  `return_reason` varchar(200) DEFAULT NULL COMMENT '退回原因',
  `returned_at` datetime(6) NOT NULL COMMENT '退回时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_bank_return_return_no` (`return_no`),
  KEY `idx_bank_return_payout_no` (`payout_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='退票';

-- ----------------------------
-- bank_return_item  退票明细  退票涉及的出款明细行
-- ----------------------------
CREATE TABLE `bank_return_item` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `return_no` varchar(40) NOT NULL COMMENT '退票号',
  `ref_no` varchar(60) NOT NULL COMMENT '关联明细',
  `amount_minor` bigint NOT NULL COMMENT '金额（分）',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_bank_return_item_return_no` (`return_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='退票明细';

-- ----------------------------
-- payout_approval  出款审批  提交与复核的留痕（状态机驱动，两级：提交、复核）
-- ----------------------------
CREATE TABLE `payout_approval` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `approval_no` varchar(40) NOT NULL COMMENT '审批号',
  `payout_no` varchar(40) NOT NULL COMMENT '出款单号',
  `level_no` int NOT NULL COMMENT '审批级次：1 提交、2 复核',
  `approver` varchar(40) NOT NULL COMMENT '操作人（提交人/复核人）',
  `result` varchar(16) DEFAULT NULL COMMENT '结果：APPLY 提交/PASS 通过/REJECT 退回',
  `remark` varchar(300) DEFAULT NULL COMMENT '审批意见或退回原因',
  `approved_at` datetime(6) DEFAULT NULL COMMENT '审批时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_payout_approval_approval_no` (`approval_no`),
  KEY `idx_payout_approval_payout_no` (`payout_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='出款审批';

-- ----------------------------
-- payout_notify  出款通知  给商户的到账通知
-- ----------------------------
CREATE TABLE `payout_notify` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `notify_no` varchar(40) NOT NULL COMMENT '通知号',
  `payout_no` varchar(40) NOT NULL COMMENT '出款单号',
  `notify_channel` varchar(16) NOT NULL COMMENT '渠道：WEBHOOK/SMS/EMAIL',
  `status` varchar(16) NOT NULL COMMENT '状态：PENDING/SENT/FAILED',
  `sent_at` datetime(6) DEFAULT NULL COMMENT '发送时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_payout_notify_notify_no` (`notify_no`),
  KEY `idx_payout_notify_payout_no` (`payout_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='出款通知';

-- ----------------------------
-- settlement_statement  结算单  给商户看的结算总表
-- ----------------------------
CREATE TABLE `settlement_statement` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `statement_no` varchar(40) NOT NULL COMMENT '结算单号',
  `merchant_no` varchar(40) NOT NULL COMMENT '商户号',
  `period_start` date NOT NULL COMMENT '周期起',
  `period_end` date NOT NULL COMMENT '周期止',
  `currency` varchar(3) NOT NULL COMMENT '币种',
  `net_minor` bigint NOT NULL COMMENT '净额（分）',
  `status` varchar(16) NOT NULL COMMENT '状态：GENERATED/CONFIRMED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_settlement_statement_statement_no` (`statement_no`),
  KEY `idx_settlement_statement_merchant_no` (`merchant_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='结算单';

-- ----------------------------
-- settlement_statement_item  结算单明细  结算单内的出款与调整
-- ----------------------------
CREATE TABLE `settlement_statement_item` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `statement_no` varchar(40) NOT NULL COMMENT '结算单号',
  `payout_no` varchar(40) NOT NULL COMMENT '出款单号',
  `amount_minor` bigint NOT NULL COMMENT '金额（分）',
  `biz_date` date NOT NULL COMMENT '业务日期',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_settlement_statement_item_statement_no` (`statement_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='结算单明细';

-- ----------------------------
-- clearing_task  清算任务  每个渠道每天一次清算调度
-- ----------------------------
CREATE TABLE `clearing_task` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `task_no` varchar(40) NOT NULL COMMENT '任务号',
  `channel_code` varchar(40) NOT NULL COMMENT '通道编码',
  `biz_date` date NOT NULL COMMENT '清算日期',
  `task_type` varchar(24) NOT NULL COMMENT '类型：FETCH 取文件/PARSE 解析/BATCH 出批',
  `status` varchar(16) NOT NULL COMMENT '状态：PENDING/RUNNING/SUCCESS/FAILED',
  `started_at` datetime(6) DEFAULT NULL COMMENT '开始时间',
  `finished_at` datetime(6) DEFAULT NULL COMMENT '结束时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_clearing_task_task_no` (`task_no`),
  KEY `idx_clearing_task_channel_code` (`channel_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='清算任务';
