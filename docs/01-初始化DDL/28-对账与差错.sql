-- 领域：28-对账与差错（对账与差错）
-- 库：chaipay    表数：13
-- 说明：对账是可配置的：匹配规则、任务、汇总、差异类型、渠道配置、文件模板与解析规则。三层结构之外，还差这一层「怎么对」的配置。

-- ----------------------------
-- recon_rule  对账匹配规则  按什么字段匹配、容差多少
-- ----------------------------
CREATE TABLE `recon_rule` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `rule_no` varchar(40) NOT NULL COMMENT '规则号',
  `scope` varchar(16) NOT NULL COMMENT '范围：CHANNEL/BANK/MERCHANT',
  `scope_ref` varchar(40) NOT NULL COMMENT '范围取值',
  `match_field` varchar(64) NOT NULL COMMENT '匹配字段组合',
  `tolerance_minor` bigint NOT NULL COMMENT '金额容差（分）',
  `priority` int NOT NULL COMMENT '优先级',
  `status` varchar(16) NOT NULL COMMENT '状态：ENABLED/DISABLED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_recon_rule_rule_no` (`rule_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='对账匹配规则';

-- ----------------------------
-- recon_task  对账任务  一次跑批的生命周期
-- ----------------------------
CREATE TABLE `recon_task` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `task_no` varchar(40) NOT NULL COMMENT '任务号',
  `biz_date` date NOT NULL COMMENT '对账日期',
  `scope` varchar(16) NOT NULL COMMENT '范围',
  `scope_ref` varchar(40) NOT NULL COMMENT '范围取值',
  `status` varchar(16) NOT NULL COMMENT '状态：PENDING/RUNNING/SUCCESS/FAILED',
  `started_at` datetime(6) DEFAULT NULL COMMENT '开始时间',
  `finished_at` datetime(6) DEFAULT NULL COMMENT '结束时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_recon_task_task_no` (`task_no`),
  KEY `idx_recon_task_biz_date` (`biz_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='对账任务';

-- ----------------------------
-- recon_summary  对账汇总  匹配额与差异额的一行结论
-- ----------------------------
CREATE TABLE `recon_summary` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `summary_no` varchar(40) NOT NULL COMMENT '汇总号',
  `biz_date` date NOT NULL COMMENT '对账日期',
  `scope` varchar(16) NOT NULL COMMENT '范围',
  `matched_minor` bigint NOT NULL COMMENT '匹配金额（分）',
  `diff_minor` bigint NOT NULL COMMENT '差异金额（分）',
  `diff_count` int NOT NULL COMMENT '差异笔数',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_recon_summary_summary_no` (`summary_no`),
  KEY `idx_recon_summary_biz_date` (`biz_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='对账汇总';

-- ----------------------------
-- recon_mismatch_type  差异类型字典  长短款、重复、金额不符的分类
-- ----------------------------
CREATE TABLE `recon_mismatch_type` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `type_code` varchar(24) NOT NULL COMMENT '类型编码',
  `type_name` varchar(60) NOT NULL COMMENT '类型名称',
  `level` varchar(8) NOT NULL COMMENT '严重级别：HIGH/MID/LOW',
  `auto_handle` tinyint NOT NULL COMMENT '是否允许自动处理：1 是',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_recon_mismatch_type_type_code` (`type_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='差异类型字典';

-- ----------------------------
-- channel_recon_config  渠道对账配置  几点取文件、用哪个模板
-- ----------------------------
CREATE TABLE `channel_recon_config` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `config_no` varchar(40) NOT NULL COMMENT '配置号',
  `channel_code` varchar(40) NOT NULL COMMENT '通道编码',
  `file_type` varchar(24) NOT NULL COMMENT '文件类型：TRADE/FEE/SETTLE',
  `fetch_time` varchar(8) NOT NULL COMMENT '取文件时间',
  `template_no` varchar(40) NOT NULL COMMENT '文件模板号',
  `status` varchar(16) NOT NULL COMMENT '状态：ENABLED/DISABLED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_channel_recon_config_config_no` (`config_no`),
  KEY `idx_channel_recon_config_channel_code` (`channel_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='渠道对账配置';

-- ----------------------------
-- file_template  文件模板  分隔符、编码、表头行
-- ----------------------------
CREATE TABLE `file_template` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `template_no` varchar(40) NOT NULL COMMENT '模板号',
  `template_name` varchar(80) NOT NULL COMMENT '模板名称',
  `file_type` varchar(24) NOT NULL COMMENT '文件类型',
  `delimiter` varchar(8) NOT NULL COMMENT '分隔符',
  `encoding` varchar(16) NOT NULL COMMENT '编码',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_file_template_template_no` (`template_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='文件模板';

-- ----------------------------
-- file_parse_rule  文件解析规则  列号到字段的映射
-- ----------------------------
CREATE TABLE `file_parse_rule` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `rule_no` varchar(40) NOT NULL COMMENT '规则号',
  `template_no` varchar(40) NOT NULL COMMENT '模板号',
  `column_no` int NOT NULL COMMENT '列号',
  `column_name` varchar(60) NOT NULL COMMENT '字段名',
  `data_type` varchar(16) NOT NULL COMMENT '类型：STRING/AMOUNT/DATE',
  `required` tinyint NOT NULL COMMENT '是否必填：1 是',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_file_parse_rule_rule_no` (`rule_no`),
  KEY `idx_file_parse_rule_template_no` (`template_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='文件解析规则';

-- ----------------------------
-- file_parse_log  文件解析日志  解析每一步的结果
-- ----------------------------
CREATE TABLE `file_parse_log` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `log_no` varchar(40) NOT NULL COMMENT '日志号',
  `file_no` varchar(40) NOT NULL COMMENT '文件号',
  `step` varchar(24) NOT NULL COMMENT '步骤：DOWNLOAD/PARSE/VALIDATE',
  `result` varchar(16) NOT NULL COMMENT '结果：OK/FAIL',
  `message` varchar(500) DEFAULT NULL COMMENT '信息',
  `logged_at` datetime(6) NOT NULL COMMENT '记录时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_file_parse_log_log_no` (`log_no`),
  KEY `idx_file_parse_log_file_no` (`file_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='文件解析日志';

-- ----------------------------
-- ledger_recon  账实核对  分录汇总与资金账户余额比对
-- ----------------------------
CREATE TABLE `ledger_recon` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `recon_no` varchar(40) NOT NULL COMMENT '核对号',
  `period_code` varchar(10) NOT NULL COMMENT '会计期间',
  `currency` varchar(3) NOT NULL COMMENT '币种',
  `ledger_minor` bigint NOT NULL COMMENT '账簿余额（分）',
  `fund_minor` bigint NOT NULL COMMENT '资金余额（分）',
  `diff_minor` bigint NOT NULL COMMENT '差异（分）',
  `status` varchar(16) NOT NULL COMMENT '状态：MATCHED/DIFF',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_ledger_recon_recon_no` (`recon_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='账实核对';

-- ----------------------------
-- internal_recon  内部账核对  交易表与分录表的自洽检查
-- ----------------------------
CREATE TABLE `internal_recon` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `recon_no` varchar(40) NOT NULL COMMENT '核对号',
  `biz_date` date NOT NULL COMMENT '日期',
  `left_type` varchar(16) NOT NULL COMMENT '左侧来源：TRADE/PAYOUT',
  `right_type` varchar(16) NOT NULL COMMENT '右侧来源：LEDGER/FEE',
  `diff_count` int NOT NULL COMMENT '差异笔数',
  `diff_minor` bigint NOT NULL COMMENT '差异金额（分）',
  `status` varchar(16) NOT NULL COMMENT '状态：MATCHED/DIFF',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_internal_recon_recon_no` (`recon_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='内部账核对';

-- ----------------------------
-- recon_report  对账报告  给财务与通道的日报
-- ----------------------------
CREATE TABLE `recon_report` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `report_no` varchar(40) NOT NULL COMMENT '报告号',
  `biz_date` date NOT NULL COMMENT '日期',
  `report_type` varchar(16) NOT NULL COMMENT '类型：DAILY/MONTHLY/CHANNEL',
  `file_url` varchar(400) DEFAULT NULL COMMENT '文件地址',
  `status` varchar(16) NOT NULL COMMENT '状态：GENERATING/READY/FAILED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_recon_report_report_no` (`report_no`),
  KEY `idx_recon_report_biz_date` (`biz_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='对账报告';

-- ----------------------------
-- diff_adjust_rel  差异调账关联  差异与调账单的对应关系
-- ----------------------------
CREATE TABLE `diff_adjust_rel` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `rel_no` varchar(40) NOT NULL COMMENT '关联号',
  `diff_no` varchar(40) NOT NULL COMMENT '差异号',
  `adjust_no` varchar(40) NOT NULL COMMENT '调账单号',
  `amount_minor` bigint NOT NULL COMMENT '金额（分）',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_diff_adjust_rel_rel_no` (`rel_no`),
  KEY `idx_diff_adjust_rel_diff_no` (`diff_no`),
  KEY `idx_diff_adjust_rel_adjust_no` (`adjust_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='差异调账关联';

-- ----------------------------
-- recon_case_reply  工单回复  差错工单的沟通记录
-- ----------------------------
CREATE TABLE `recon_case_reply` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `reply_no` varchar(40) NOT NULL COMMENT '回复号',
  `case_no` varchar(40) NOT NULL COMMENT '工单号',
  `content` varchar(500) NOT NULL COMMENT '回复内容',
  `operator` varchar(40) NOT NULL COMMENT '回复人',
  `replied_at` datetime(6) NOT NULL COMMENT '回复时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_recon_case_reply_reply_no` (`reply_no`),
  KEY `idx_recon_case_reply_case_no` (`case_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='工单回复';
