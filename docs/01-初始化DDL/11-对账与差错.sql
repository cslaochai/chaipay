-- 领域：11-对账与差错（对账批次·对账文件·明细匹配·差异台账·差错工单）
-- 库：chaipay    表数：5
-- 说明：原来只有 recon_record 一张，是「结果」而不是「过程」。真实对账是三层：
--       批次（今天跟谁对）→ 文件（基准从哪来）→ 明细（哪一笔对不上）→ 差异台账（差多少、谁欠谁）→ 工单（谁去处理）。

-- ----------------------------
-- recon_batch  对账批次  一个日期一个对手方一个币种跑一次，跑完出匹配数与差异额
-- ----------------------------
CREATE TABLE `recon_batch` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `batch_no` varchar(50) NOT NULL COMMENT '对账批次号',
  `biz_date` date NOT NULL COMMENT '对账日期',
  `scope` varchar(16) NOT NULL COMMENT '对账范围：CHANNEL 渠道/BANK 银行/MERCHANT 商户侧',
  `scope_ref` varchar(40) DEFAULT NULL COMMENT '范围取值：通道编码或资金账户号',
  `currency` varchar(3) NOT NULL COMMENT '币种',
  `internal_count` int NOT NULL DEFAULT 0 COMMENT '我方笔数',
  `internal_minor` bigint NOT NULL DEFAULT 0 COMMENT '我方金额（分）',
  `external_count` int NOT NULL DEFAULT 0 COMMENT '对方笔数',
  `external_minor` bigint NOT NULL DEFAULT 0 COMMENT '对方金额（分）',
  `matched_count` int NOT NULL DEFAULT 0 COMMENT '匹配成功笔数',
  `diff_count` int NOT NULL DEFAULT 0 COMMENT '差异笔数',
  `diff_minor` bigint NOT NULL DEFAULT 0 COMMENT '差异金额（分）',
  `status` varchar(12) NOT NULL COMMENT '状态：RUNNING/MATCHED 全平/DIFF 有差异/CLOSED 已处理',
  `started_at` datetime(6) NOT NULL COMMENT '开始时间',
  `finished_at` datetime(6) DEFAULT NULL COMMENT '结束时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_recon_batch_no` (`batch_no`),
  KEY `idx_recon_batch_date` (`biz_date`, `scope`, `scope_ref`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='对账批次';

-- ----------------------------
-- recon_file  对账文件  一批可能用到多个文件（渠道交易明细、结算汇总、银行流水）
-- ----------------------------
CREATE TABLE `recon_file` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `file_no` varchar(40) NOT NULL COMMENT '文件号',
  `batch_no` varchar(50) NOT NULL COMMENT '对账批次号',
  `file_source` varchar(16) NOT NULL COMMENT '文件来源：CHANNEL 渠道/BANK 银行/SELF 我方导出',
  `file_name` varchar(200) NOT NULL COMMENT '文件名',
  `file_url` varchar(400) DEFAULT NULL COMMENT '文件地址',
  `file_md5` varchar(64) DEFAULT NULL COMMENT '校验和',
  `record_count` int NOT NULL DEFAULT 0 COMMENT '记录条数',
  `parse_status` varchar(12) NOT NULL COMMENT '解析状态：PENDING/PARSED/FAILED',
  `parsed_at` datetime(6) DEFAULT NULL COMMENT '解析时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_recon_file_no` (`file_no`),
  KEY `idx_recon_file_batch` (`batch_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='对账文件登记';

-- ----------------------------
-- recon_item  明细匹配  一条记录一个匹配结论，对不上就标类型，不做任何自动调平
-- ----------------------------
CREATE TABLE `recon_item` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `batch_no` varchar(50) NOT NULL COMMENT '对账批次号',
  `source_type` varchar(16) NOT NULL COMMENT '记录来源：INTERNAL 我方/CHANNEL 渠道/BANK 银行',
  `our_ref` varchar(60) DEFAULT NULL COMMENT '我方单号',
  `external_ref` varchar(64) DEFAULT NULL COMMENT '对方单号',
  `our_amount_minor` bigint DEFAULT NULL COMMENT '我方金额（分）',
  `external_amount_minor` bigint DEFAULT NULL COMMENT '对方金额（分）',
  `our_fee_minor` bigint DEFAULT NULL COMMENT '我方费用（分）',
  `external_fee_minor` bigint DEFAULT NULL COMMENT '对方费用（分）',
  `diff_minor` bigint NOT NULL DEFAULT 0 COMMENT '差异金额（分）',
  `match_status` varchar(20) NOT NULL COMMENT '匹配结论：MATCHED/AMOUNT_DIFF/FEE_DIFF/ONLY_OURS 我方有对方无/ONLY_EXTERNAL 对方有我方无/DUPLICATE 重复',
  `currency` varchar(3) NOT NULL COMMENT '币种',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_recon_item_batch` (`batch_no`, `match_status`),
  KEY `idx_recon_item_our_ref` (`our_ref`),
  KEY `idx_recon_item_ext_ref` (`external_ref`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='对账明细匹配';

-- ----------------------------
-- recon_diff  差异台账  长短款挂账，差的钱先挂这儿，处理多少记多少，不允许一次抹平
-- ----------------------------
CREATE TABLE `recon_diff` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `diff_no` varchar(40) NOT NULL COMMENT '差异号',
  `batch_no` varchar(50) NOT NULL COMMENT '对账批次号',
  `diff_type` varchar(20) NOT NULL COMMENT '差异类型：SHORT 短款/LONG 长款/ONLY_OURS/ONLY_EXTERNAL/DUPLICATE/FEE_DIFF',
  `amount_minor` bigint NOT NULL COMMENT '差异金额（分，正为长款）',
  `handled_minor` bigint NOT NULL DEFAULT 0 COMMENT '已处理金额（分）',
  `currency` varchar(3) NOT NULL COMMENT '币种',
  `reason` varchar(300) DEFAULT NULL COMMENT '差异原因分析',
  `status` varchar(12) NOT NULL COMMENT '状态：OPEN 待处理/HANDLING 处理中/RESOLVED 已解决/WRITTEN_OFF 已核销',
  `owner` varchar(40) DEFAULT NULL COMMENT '责任人',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  `resolved_at` datetime(6) DEFAULT NULL COMMENT '解决时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_recon_diff_no` (`diff_no`),
  KEY `idx_recon_diff_status` (`status`),
  KEY `idx_recon_diff_batch` (`batch_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='对账差异台账';

-- ----------------------------
-- recon_case  差错工单  一笔差异派给谁、做了什么、结论是什么，全流程留痕
-- ----------------------------
CREATE TABLE `recon_case` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `case_no` varchar(40) NOT NULL COMMENT '工单号',
  `diff_no` varchar(40) NOT NULL COMMENT '差异号',
  `channel_code` varchar(40) DEFAULT NULL COMMENT '涉及通道',
  `merchant_no` varchar(40) DEFAULT NULL COMMENT '涉及商户',
  `issue_type` varchar(24) NOT NULL COMMENT '问题类型：MISSING 漏单/DUPLICATE 重复清算/AMOUNT 金额不符/FEE 费用错算/RETURN 退票',
  `description` varchar(500) NOT NULL COMMENT '问题描述',
  `action` varchar(500) DEFAULT NULL COMMENT '处理动作（补单、调账、找通道核实）',
  `result` varchar(300) DEFAULT NULL COMMENT '处理结论',
  `status` varchar(16) NOT NULL COMMENT '状态：OPEN/IN_PROGRESS/PENDING_EXTERNAL/CLOSED',
  `assignee` varchar(40) DEFAULT NULL COMMENT '处理人',
  `due_at` datetime(6) DEFAULT NULL COMMENT '要求完成时间',
  `closed_at` datetime(6) DEFAULT NULL COMMENT '关闭时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_recon_case_no` (`case_no`),
  KEY `idx_recon_case_status` (`status`, `due_at`),
  KEY `idx_recon_case_diff` (`diff_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='差错处理工单';