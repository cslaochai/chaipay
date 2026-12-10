-- 领域：22-卡组织报文与拒付（卡组织报文与拒付）
-- 库：chaipay    表数：17
-- 说明：卡侧的真实世界是 ISO8583 报文与清算文件；拒付是一条有举证期限、有再请款、有仲裁的多阶段流程，不是一张 dispute 能装下的。

-- ----------------------------
-- scheme_message  卡组织报文  授权与清算报文头，原始长度留档
-- ----------------------------
CREATE TABLE `scheme_message` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `msg_no` varchar(40) NOT NULL COMMENT '报文号',
  `channel_code` varchar(40) NOT NULL COMMENT '通道编码',
  `mti` varchar(8) NOT NULL COMMENT '消息类型 0100/0110/0200/0210',
  `stan` varchar(8) DEFAULT NULL COMMENT '系统跟踪号',
  `rrn` varchar(32) DEFAULT NULL COMMENT '检索参考号',
  `amount_minor` bigint NOT NULL COMMENT '金额（分）',
  `currency` varchar(3) NOT NULL COMMENT '币种',
  `raw_length` int NOT NULL COMMENT '原报文长度',
  `status` varchar(16) NOT NULL COMMENT '处理状态：RECEIVED/PARSED/FAILED',
  `received_at` datetime(6) NOT NULL COMMENT '接收时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_scheme_message_msg_no` (`msg_no`),
  KEY `idx_scheme_message_channel_code` (`channel_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='卡组织报文';

-- ----------------------------
-- scheme_message_field  报文字段  按域号存字段值，便于排查
-- ----------------------------
CREATE TABLE `scheme_message_field` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `msg_no` varchar(40) NOT NULL COMMENT '报文号',
  `field_no` int NOT NULL COMMENT '域号',
  `field_value` varchar(500) DEFAULT NULL COMMENT '域值',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_scheme_message_field_msg_no` (`msg_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='报文字段';

-- ----------------------------
-- scheme_message_log  报文处理日志  每一步处理的结果与耗时
-- ----------------------------
CREATE TABLE `scheme_message_log` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `msg_no` varchar(40) NOT NULL COMMENT '报文号',
  `step` varchar(32) NOT NULL COMMENT '处理步骤',
  `result` varchar(16) NOT NULL COMMENT '结果：OK/FAIL',
  `cost_ms` int NOT NULL COMMENT '耗时（毫秒）',
  `logged_at` datetime(6) NOT NULL COMMENT '记录时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_scheme_message_log_msg_no` (`msg_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='报文处理日志';

-- ----------------------------
-- iso8583_field_dict  8583 字段字典  域号、类型、长度规范
-- ----------------------------
CREATE TABLE `iso8583_field_dict` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `field_no` int NOT NULL COMMENT '域号',
  `field_name` varchar(60) NOT NULL COMMENT '字段名',
  `field_type` varchar(16) NOT NULL COMMENT '类型：NUMERIC/LLVAR/LLLVAR/FIXED',
  `max_length` int NOT NULL COMMENT '最大长度',
  `description` varchar(200) DEFAULT NULL COMMENT '说明',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_iso8583_field_dict_field_no` (`field_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='8583 字段字典';

-- ----------------------------
-- clearing_batch  清算批组  一个日切内按卡种或币种分组的明细集合
-- ----------------------------
CREATE TABLE `clearing_batch` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `batch_no` varchar(50) NOT NULL COMMENT '批组号',
  `channel_code` varchar(40) NOT NULL COMMENT '通道编码',
  `biz_date` date NOT NULL COMMENT '清算日期',
  `currency` varchar(3) NOT NULL COMMENT '币种',
  `item_count` int NOT NULL COMMENT '笔数',
  `gross_minor` bigint NOT NULL COMMENT '总额（分）',
  `net_minor` bigint NOT NULL COMMENT '净额（分）',
  `status` varchar(16) NOT NULL COMMENT '状态：CREATED/CONFIRMED/REJECTED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_clearing_batch_batch_no` (`batch_no`),
  KEY `idx_clearing_batch_channel_code` (`channel_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='清算批组';

-- ----------------------------
-- clearing_summary  清算汇总  按渠道币种日切的正负向汇总
-- ----------------------------
CREATE TABLE `clearing_summary` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `summary_no` varchar(50) NOT NULL COMMENT '汇总号',
  `channel_code` varchar(40) NOT NULL COMMENT '通道编码',
  `biz_date` date NOT NULL COMMENT '清算日期',
  `currency` varchar(3) NOT NULL COMMENT '币种',
  `sale_count` int NOT NULL COMMENT '消费笔数',
  `sale_minor` bigint NOT NULL COMMENT '消费额（分）',
  `refund_minor` bigint NOT NULL COMMENT '退款额（分）',
  `chargeback_minor` bigint NOT NULL COMMENT '拒付额（分）',
  `fee_minor` bigint NOT NULL COMMENT '费用（分）',
  `net_minor` bigint NOT NULL COMMENT '净额（分）',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_clearing_summary_summary_no` (`summary_no`),
  KEY `idx_clearing_summary_channel_code` (`channel_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='清算汇总';

-- ----------------------------
-- clearing_reject  清算退回  格式错、重复、金额不符被卡组织退回的记录
-- ----------------------------
CREATE TABLE `clearing_reject` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `reject_no` varchar(40) NOT NULL COMMENT '退回号',
  `file_no` varchar(40) NOT NULL COMMENT '文件号',
  `channel_ref` varchar(64) NOT NULL COMMENT '通道流水号',
  `reject_code` varchar(16) NOT NULL COMMENT '退回码',
  `reject_reason` varchar(200) DEFAULT NULL COMMENT '退回原因',
  `amount_minor` bigint NOT NULL COMMENT '金额（分）',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_clearing_reject_reject_no` (`reject_no`),
  KEY `idx_clearing_reject_file_no` (`file_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='清算退回';

-- ----------------------------
-- settlement_report  结算报告  卡组织给机构的结算汇总
-- ----------------------------
CREATE TABLE `settlement_report` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `report_no` varchar(40) NOT NULL COMMENT '报告号',
  `channel_code` varchar(40) NOT NULL COMMENT '通道编码',
  `biz_date` date NOT NULL COMMENT '业务日期',
  `currency` varchar(3) NOT NULL COMMENT '币种',
  `settle_date` date DEFAULT NULL COMMENT '结算日期',
  `gross_minor` bigint NOT NULL COMMENT '总额（分）',
  `fee_minor` bigint NOT NULL COMMENT '费用（分）',
  `net_minor` bigint NOT NULL COMMENT '净额（分）',
  `status` varchar(16) NOT NULL COMMENT '状态：PENDING/CONFIRMED/DISPUTED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_settlement_report_report_no` (`report_no`),
  KEY `idx_settlement_report_channel_code` (`channel_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='结算报告';

-- ----------------------------
-- settlement_report_item  结算报告明细  报告内的逐笔
-- ----------------------------
CREATE TABLE `settlement_report_item` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `report_no` varchar(40) NOT NULL COMMENT '报告号',
  `channel_ref` varchar(64) NOT NULL COMMENT '通道流水号',
  `amount_minor` bigint NOT NULL COMMENT '金额（分）',
  `fee_minor` bigint NOT NULL COMMENT '费用（分）',
  `net_minor` bigint NOT NULL COMMENT '净额（分）',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_settlement_report_item_report_no` (`report_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='结算报告明细';

-- ----------------------------
-- interchange_rate  交换费率表  按卡组织卡种区域行业分档
-- ----------------------------
CREATE TABLE `interchange_rate` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `rate_no` varchar(40) NOT NULL COMMENT '费率号',
  `scheme` varchar(16) NOT NULL COMMENT '卡组织',
  `card_type` varchar(12) NOT NULL COMMENT '卡种',
  `region` varchar(32) NOT NULL COMMENT '区域',
  `mcc_group` varchar(16) DEFAULT NULL COMMENT '行业组',
  `rate_bps` int NOT NULL COMMENT '费率（万分比）',
  `fixed_minor` bigint NOT NULL COMMENT '固定费（分）',
  `effective_from` date NOT NULL COMMENT '生效日期',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_interchange_rate_rate_no` (`rate_no`),
  KEY `idx_interchange_rate_scheme` (`scheme`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='交换费率表';

-- ----------------------------
-- scheme_fee_schedule  卡组织费用表  assessment 等卡组织自收费
-- ----------------------------
CREATE TABLE `scheme_fee_schedule` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `schedule_no` varchar(40) NOT NULL COMMENT '费用表号',
  `scheme` varchar(16) NOT NULL COMMENT '卡组织',
  `fee_type` varchar(24) NOT NULL COMMENT '费用类型：ASSESSMENT/CROSS_BORDER/BRAND_USAGE',
  `country_code` varchar(2) NOT NULL COMMENT '国家',
  `rate_bps` int NOT NULL COMMENT '费率（万分比）',
  `fixed_minor` bigint NOT NULL COMMENT '固定费（分）',
  `currency` varchar(3) NOT NULL COMMENT '币种',
  `effective_from` date NOT NULL COMMENT '生效日期',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_scheme_fee_schedule_schedule_no` (`schedule_no`),
  KEY `idx_scheme_fee_schedule_scheme` (`scheme`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='卡组织费用表';

-- ----------------------------
-- chargeback_reason_code  拒付原因码  原因码决定举证要求与责任方
-- ----------------------------
CREATE TABLE `chargeback_reason_code` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `code` varchar(16) NOT NULL COMMENT '原因码',
  `scheme` varchar(16) NOT NULL COMMENT '卡组织',
  `reason_desc` varchar(200) NOT NULL COMMENT '描述',
  `liability` varchar(16) NOT NULL COMMENT '责任方：ISSUER/ACQUIRER',
  `evidence_days` int NOT NULL COMMENT '举证天数',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_chargeback_reason_code_code` (`code`),
  KEY `idx_chargeback_reason_code_scheme` (`scheme`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='拒付原因码';

-- ----------------------------
-- chargeback_lifecycle  拒付生命周期  调单→拒付→再请款→仲裁的每个阶段
-- ----------------------------
CREATE TABLE `chargeback_lifecycle` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `lifecycle_no` varchar(40) NOT NULL COMMENT '流程号',
  `dispute_no` varchar(40) NOT NULL COMMENT '拒付单号',
  `stage` varchar(24) NOT NULL COMMENT '阶段：RETRIEVAL/CHARGEBACK/REPRESENTMENT/ARBITRATION/CLOSED',
  `deadline` datetime(6) DEFAULT NULL COMMENT '本阶段截止',
  `completed_at` datetime(6) DEFAULT NULL COMMENT '完成时间',
  `note` varchar(200) DEFAULT NULL COMMENT '备注',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_chargeback_lifecycle_lifecycle_no` (`lifecycle_no`),
  KEY `idx_chargeback_lifecycle_dispute_no` (`dispute_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='拒付生命周期';

-- ----------------------------
-- chargeback_document  拒付举证材料  签名、物流、IP、授权记录
-- ----------------------------
CREATE TABLE `chargeback_document` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `doc_no` varchar(40) NOT NULL COMMENT '材料号',
  `dispute_no` varchar(40) NOT NULL COMMENT '拒付单号',
  `doc_type` varchar(24) NOT NULL COMMENT '类型：SIGNATURE/LOGISTICS/IP/AUTH_RECORD/INVOICE',
  `file_url` varchar(400) NOT NULL COMMENT '文件地址',
  `uploaded_at` datetime(6) NOT NULL COMMENT '上传时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_chargeback_document_doc_no` (`doc_no`),
  KEY `idx_chargeback_document_dispute_no` (`dispute_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='拒付举证材料';

-- ----------------------------
-- representment  再请款  商户举证后反向提给发卡行
-- ----------------------------
CREATE TABLE `representment` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `represent_no` varchar(40) NOT NULL COMMENT '再请款号',
  `dispute_no` varchar(40) NOT NULL COMMENT '拒付单号',
  `amount_minor` bigint NOT NULL COMMENT '金额（分）',
  `evidence_summary` varchar(300) DEFAULT NULL COMMENT '举证摘要',
  `submitted_at` datetime(6) NOT NULL COMMENT '提交时间',
  `status` varchar(16) NOT NULL COMMENT '状态：SUBMITTED/ACCEPTED/REJECTED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_representment_represent_no` (`represent_no`),
  KEY `idx_representment_dispute_no` (`dispute_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='再请款';

-- ----------------------------
-- retrieval_request  调单请求  发卡行先要材料，还没到拒付
-- ----------------------------
CREATE TABLE `retrieval_request` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `retrieval_no` varchar(40) NOT NULL COMMENT '调单号',
  `dispute_no` varchar(40) DEFAULT NULL COMMENT '关联拒付单',
  `channel_ref` varchar(64) NOT NULL COMMENT '通道流水号',
  `due_date` date NOT NULL COMMENT '回复期限',
  `status` varchar(16) NOT NULL COMMENT '状态：OPEN/REPLIED/EXPIRED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_retrieval_request_retrieval_no` (`retrieval_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='调单请求';

-- ----------------------------
-- arbitration  仲裁  双方僵持后由卡组织裁决
-- ----------------------------
CREATE TABLE `arbitration` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `arbitration_no` varchar(40) NOT NULL COMMENT '仲裁号',
  `dispute_no` varchar(40) NOT NULL COMMENT '拒付单号',
  `scheme` varchar(16) NOT NULL COMMENT '卡组织',
  `result` varchar(16) DEFAULT NULL COMMENT '裁决结果：WON/LOST/SPLIT',
  `decided_at` datetime(6) DEFAULT NULL COMMENT '裁决时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_arbitration_arbitration_no` (`arbitration_no`),
  KEY `idx_arbitration_dispute_no` (`dispute_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='仲裁';
