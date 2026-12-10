-- 领域：30-合规与申报（合规与申报）
-- 库：chaipay    表数：16
-- 说明：KYC 有问卷、筛查、复审；制裁与 PEP 要留命中；申报要能拆笔、能批量、能更正。这一域的表是牌照的证明材料。

-- ----------------------------
-- kyc_document  尽调材料  尽调过程中收集的每份材料
-- ----------------------------
CREATE TABLE `kyc_document` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `doc_no` varchar(40) NOT NULL COMMENT '材料号',
  `kyc_no` varchar(40) NOT NULL COMMENT '尽调案件号',
  `doc_type` varchar(24) NOT NULL COMMENT '类型：LICENSE/ID/ADDRESS_PROOF/FINANCIAL/BENEFICIAL',
  `file_url` varchar(400) NOT NULL COMMENT '文件地址',
  `expire_date` date DEFAULT NULL COMMENT '到期日期',
  `status` varchar(16) NOT NULL COMMENT '状态：PENDING/ACCEPTED/REJECTED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_kyc_document_doc_no` (`doc_no`),
  KEY `idx_kyc_document_kyc_no` (`kyc_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='尽调材料';

-- ----------------------------
-- kyc_questionnaire  尽调问卷  分级尽调的问答与打分
-- ----------------------------
CREATE TABLE `kyc_questionnaire` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `qa_no` varchar(40) NOT NULL COMMENT '问答号',
  `kyc_no` varchar(40) NOT NULL COMMENT '尽调案件号',
  `question` varchar(200) NOT NULL COMMENT '问题',
  `answer` varchar(500) NOT NULL COMMENT '回答',
  `score` int DEFAULT NULL COMMENT '得分',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_kyc_questionnaire_qa_no` (`qa_no`),
  KEY `idx_kyc_questionnaire_kyc_no` (`kyc_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='尽调问卷';

-- ----------------------------
-- kyc_screening  尽调筛查  制裁、PEP、负面舆情三项筛查
-- ----------------------------
CREATE TABLE `kyc_screening` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `screen_no` varchar(40) NOT NULL COMMENT '筛查号',
  `kyc_no` varchar(40) NOT NULL COMMENT '尽调案件号',
  `screen_type` varchar(24) NOT NULL COMMENT '类型：SANCTION/PEP/ADVERSE_MEDIA',
  `result` varchar(16) NOT NULL COMMENT '结果：CLEAR/HIT/UNKNOWN',
  `detail` varchar(500) DEFAULT NULL COMMENT '详情',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_kyc_screening_screen_no` (`screen_no`),
  KEY `idx_kyc_screening_kyc_no` (`kyc_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='尽调筛查';

-- ----------------------------
-- kyc_review_log  尽调复审记录  定期复审与触发式复审
-- ----------------------------
CREATE TABLE `kyc_review_log` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `log_no` varchar(40) NOT NULL COMMENT '记录号',
  `kyc_no` varchar(40) NOT NULL COMMENT '尽调案件号',
  `review_type` varchar(16) NOT NULL COMMENT '类型：PERIODIC/TRIGGERED/INITIAL',
  `conclusion` varchar(200) DEFAULT NULL COMMENT '结论',
  `reviewer` varchar(40) NOT NULL COMMENT '审核人',
  `reviewed_at` datetime(6) NOT NULL COMMENT '复审时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_kyc_review_log_log_no` (`log_no`),
  KEY `idx_kyc_review_log_kyc_no` (`kyc_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='尽调复审记录';

-- ----------------------------
-- ubo_verify  受益人核验  穿透核验的记录
-- ----------------------------
CREATE TABLE `ubo_verify` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `verify_no` varchar(40) NOT NULL COMMENT '核验号',
  `ubo_no` varchar(40) NOT NULL COMMENT '受益人名号',
  `verify_type` varchar(24) NOT NULL COMMENT '类型：DOCUMENT/REGISTRY/INTERVIEW',
  `result` varchar(16) NOT NULL COMMENT '结果：PASS/FAIL',
  `evidence_url` varchar(400) DEFAULT NULL COMMENT '证据文件',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_ubo_verify_verify_no` (`verify_no`),
  KEY `idx_ubo_verify_ubo_no` (`ubo_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='受益人核验';

-- ----------------------------
-- sanction_screen  制裁筛查  每笔跨境业务前的必查项
-- ----------------------------
CREATE TABLE `sanction_screen` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `screen_no` varchar(40) NOT NULL COMMENT '筛查号',
  `ref_type` varchar(16) NOT NULL COMMENT '对象类型：MERCHANT/PAYOUT/DECLARATION/UBO',
  `ref_no` varchar(60) NOT NULL COMMENT '对象单号',
  `screen_source` varchar(40) NOT NULL COMMENT '名单源',
  `result` varchar(16) NOT NULL COMMENT '结果：CLEAR/HIT',
  `matched_count` int NOT NULL COMMENT '命中条数',
  `screened_at` datetime(6) NOT NULL COMMENT '筛查时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_sanction_screen_screen_no` (`screen_no`),
  KEY `idx_sanction_screen_ref_no` (`ref_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='制裁筛查';

-- ----------------------------
-- sanction_match  制裁命中  姓名相似度与处置
-- ----------------------------
CREATE TABLE `sanction_match` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `match_no` varchar(40) NOT NULL COMMENT '命中号',
  `screen_no` varchar(40) NOT NULL COMMENT '筛查号',
  `list_name` varchar(40) NOT NULL COMMENT '名单名称',
  `matched_name` varchar(120) NOT NULL COMMENT '命中姓名',
  `similarity_bps` int NOT NULL COMMENT '相似度（万分比）',
  `action` varchar(16) DEFAULT NULL COMMENT '处置：FALSE_POSITIVE/BLOCK/REPORT',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_sanction_match_match_no` (`match_no`),
  KEY `idx_sanction_match_screen_no` (`screen_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='制裁命中';

-- ----------------------------
-- sanction_source  制裁名单源  名单版本与同步时间
-- ----------------------------
CREATE TABLE `sanction_source` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `source_code` varchar(40) NOT NULL COMMENT '来源编码',
  `source_name` varchar(80) NOT NULL COMMENT '来源名称',
  `update_cycle` varchar(16) NOT NULL COMMENT '更新周期：DAILY/WEEKLY',
  `last_sync_at` datetime(6) DEFAULT NULL COMMENT '最近同步',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_sanction_source_source_code` (`source_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='制裁名单源';

-- ----------------------------
-- aml_rule  反洗钱规则  大额、拆分、异常频次的判定
-- ----------------------------
CREATE TABLE `aml_rule` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `rule_no` varchar(40) NOT NULL COMMENT '规则号',
  `rule_name` varchar(80) NOT NULL COMMENT '规则名称',
  `rule_type` varchar(24) NOT NULL COMMENT '类型：LARGE/STRUCTURING/VELOCITY/GEO',
  `expression` varchar(500) NOT NULL COMMENT '表达式',
  `action` varchar(16) NOT NULL COMMENT '动作：ALERT/REPORT',
  `status` varchar(16) NOT NULL COMMENT '状态：ENABLED/DISABLED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_aml_rule_rule_no` (`rule_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='反洗钱规则';

-- ----------------------------
-- aml_alert  反洗钱预警  规则命中后先出预警
-- ----------------------------
CREATE TABLE `aml_alert` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `alert_no` varchar(40) NOT NULL COMMENT '预警号',
  `rule_no` varchar(40) NOT NULL COMMENT '规则号',
  `ref_type` varchar(16) NOT NULL COMMENT '对象类型',
  `ref_no` varchar(60) NOT NULL COMMENT '对象单号',
  `amount_minor` bigint NOT NULL COMMENT '金额（分）',
  `risk_level` varchar(8) NOT NULL COMMENT '风险等级',
  `status` varchar(16) NOT NULL COMMENT '状态：OPEN/REVIEWING/CLOSED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_aml_alert_alert_no` (`alert_no`),
  KEY `idx_aml_alert_rule_no` (`rule_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='反洗钱预警';

-- ----------------------------
-- aml_case  反洗钱案件  预警升级后的调查
-- ----------------------------
CREATE TABLE `aml_case` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `case_no` varchar(40) NOT NULL COMMENT '案件号',
  `alert_no` varchar(40) NOT NULL COMMENT '预警号',
  `merchant_no` varchar(40) NOT NULL COMMENT '商户号',
  `investigation` varchar(500) DEFAULT NULL COMMENT '调查记录',
  `conclusion` varchar(200) DEFAULT NULL COMMENT '结论',
  `status` varchar(16) NOT NULL COMMENT '状态：OPEN/REPORTED/CLOSED',
  `closed_at` datetime(6) DEFAULT NULL COMMENT '关闭时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_aml_case_case_no` (`case_no`),
  KEY `idx_aml_case_alert_no` (`alert_no`),
  KEY `idx_aml_case_merchant_no` (`merchant_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='反洗钱案件';

-- ----------------------------
-- declaration_item  申报明细  一次申报拆到每一笔
-- ----------------------------
CREATE TABLE `declaration_item` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `item_no` varchar(40) NOT NULL COMMENT '明细号',
  `declaration_no` varchar(40) NOT NULL COMMENT '申报号',
  `trade_code` varchar(12) NOT NULL COMMENT '交易编码',
  `amount_minor` bigint NOT NULL COMMENT '金额（分）',
  `currency` varchar(3) NOT NULL COMMENT '币种',
  `amount_usd_minor` bigint NOT NULL COMMENT '折美元（分）',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_declaration_item_item_no` (`item_no`),
  KEY `idx_declaration_item_declaration_no` (`declaration_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='申报明细';

-- ----------------------------
-- declaration_batch  申报批次  按日或按月打包报送
-- ----------------------------
CREATE TABLE `declaration_batch` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `batch_no` varchar(40) NOT NULL COMMENT '批次号',
  `declare_date` date NOT NULL COMMENT '申报日期',
  `declare_type` varchar(12) NOT NULL COMMENT '方式：SELF/AGENT',
  `item_count` int NOT NULL COMMENT '笔数',
  `total_usd_minor` bigint NOT NULL COMMENT '折美元合计（分）',
  `status` varchar(16) NOT NULL COMMENT '状态：DRAFT/SUBMITTED/ACCEPTED/REJECTED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_declaration_batch_batch_no` (`batch_no`),
  KEY `idx_declaration_batch_declare_date` (`declare_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='申报批次';

-- ----------------------------
-- declaration_correction  申报更正  报错了要能改，且留痕
-- ----------------------------
CREATE TABLE `declaration_correction` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `correction_no` varchar(40) NOT NULL COMMENT '更正号',
  `declaration_no` varchar(40) NOT NULL COMMENT '申报号',
  `field_name` varchar(40) NOT NULL COMMENT '字段名',
  `old_value` varchar(200) NOT NULL COMMENT '原值',
  `new_value` varchar(200) NOT NULL COMMENT '新值',
  `status` varchar(16) NOT NULL COMMENT '状态：PENDING/ACCEPTED/REJECTED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_declaration_correction_correction_no` (`correction_no`),
  KEY `idx_declaration_correction_declaration_no` (`declaration_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='申报更正';

-- ----------------------------
-- customs_declaration  清关申报  跨境电商向海关推送支付信息
-- ----------------------------
CREATE TABLE `customs_declaration` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `customs_no` varchar(40) NOT NULL COMMENT '申报号',
  `trade_no` varchar(40) NOT NULL COMMENT '交易号',
  `customs_code` varchar(16) NOT NULL COMMENT '海关代码',
  `declare_amount_minor` bigint NOT NULL COMMENT '申报金额（分）',
  `currency` varchar(3) NOT NULL COMMENT '币种',
  `status` varchar(16) NOT NULL COMMENT '状态：PENDING/SUBMITTED/ACCEPTED/FAILED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_customs_declaration_customs_no` (`customs_no`),
  KEY `idx_customs_declaration_trade_no` (`trade_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='清关申报';

-- ----------------------------
-- pep_check  政要筛查  PEP 与关联人核查
-- ----------------------------
CREATE TABLE `pep_check` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `check_no` varchar(40) NOT NULL COMMENT '核查号',
  `ref_type` varchar(16) NOT NULL COMMENT '对象类型',
  `ref_no` varchar(60) NOT NULL COMMENT '对象单号',
  `result` varchar(16) NOT NULL COMMENT '结果：CLEAR/HIT',
  `detail` varchar(300) DEFAULT NULL COMMENT '详情',
  `checked_at` datetime(6) NOT NULL COMMENT '核查时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_pep_check_check_no` (`check_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='政要筛查';
