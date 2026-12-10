-- 领域：13-风控与合规（规则·名单·命中·案件·KYC·受益人·反洗钱报告）
-- 库：chaipay    表数：7
-- 说明：原来只有 risk_event 一条流水，看不出「谁的规则命中、命中后谁处理、最后报没报」。
--       风控要能回溯到规则版本，合规要能回溯到主体身份与受益所有人，这是持牌经营的最低要求。

-- ----------------------------
-- risk_rule  风控规则  表达式 + 动作 + 优先级，规则改动即新增版本，历史命中不受影响
-- ----------------------------
CREATE TABLE `risk_rule` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `rule_no` varchar(40) NOT NULL COMMENT '规则号',
  `rule_name` varchar(80) NOT NULL COMMENT '规则名称',
  `rule_group` varchar(24) NOT NULL COMMENT '规则分组：FRAUD 欺诈/AML 反洗钱/CREDIT 信用/LIMIT 限额/LIST 名单',
  `expression` varchar(500) NOT NULL COMMENT '规则表达式，如 amount > 500000 && country in (RU,NG)',
  `action` varchar(20) NOT NULL COMMENT '命中动作：PASS/REVIEW 人工复核/REJECT 拒绝/CHALLENGE_3DS 强认证',
  `priority` int NOT NULL DEFAULT 100 COMMENT '优先级，数字小的先执行',
  `version` int NOT NULL DEFAULT 1 COMMENT '版本号',
  `enabled` tinyint NOT NULL DEFAULT 1 COMMENT '是否启用：1 是',
  `effective_from` datetime(6) NOT NULL COMMENT '生效时间',
  `effective_to` datetime(6) DEFAULT NULL COMMENT '失效时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_risk_rule_no_ver` (`rule_no`, `version`),
  KEY `idx_risk_rule_group` (`rule_group`, `enabled`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='风控规则';

-- ----------------------------
-- risk_list  名单  黑/白/灰/制裁/PEP，按维度存值，命中一次记一次
-- ----------------------------
CREATE TABLE `risk_list` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `list_no` varchar(40) NOT NULL COMMENT '名单项号',
  `list_type` varchar(16) NOT NULL COMMENT '名单类型：BLACK 黑名单/WHITE 白名单/GREY 灰名单/SANCTION 制裁/PEP 政要',
  `dimension` varchar(20) NOT NULL COMMENT '维度：MERCHANT/CARD_BIN/IP/EMAIL/PHONE/COUNTRY/BANK_ACCOUNT/NAME',
  `list_value` varchar(200) NOT NULL COMMENT '维度取值',
  `source` varchar(60) DEFAULT NULL COMMENT '名单来源（自建、卡组织、监管、第三方）',
  `reason` varchar(300) DEFAULT NULL COMMENT '列入原因',
  `enabled` tinyint NOT NULL DEFAULT 1 COMMENT '是否启用：1 是',
  `expire_at` datetime(6) DEFAULT NULL COMMENT '失效时间，空表示长期',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_risk_list_no` (`list_no`),
  UNIQUE KEY `uk_risk_list_value` (`list_type`, `dimension`, `list_value`),
  KEY `idx_risk_list_dim` (`dimension`, `enabled`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='风控名单';

-- ----------------------------
-- risk_list_hit  名单命中  谁在什么时候撞了哪条名单，做了处置没有
-- ----------------------------
CREATE TABLE `risk_list_hit` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `hit_no` varchar(40) NOT NULL COMMENT '命中号',
  `list_no` varchar(40) NOT NULL COMMENT '名单项号',
  `dimension` varchar(20) NOT NULL COMMENT '维度',
  `list_value` varchar(200) NOT NULL COMMENT '命中取值',
  `ref_type` varchar(16) NOT NULL COMMENT '关联类型：INTENT/ATTEMPT/PAYOUT/MERCHANT/DECLARATION',
  `ref_no` varchar(60) NOT NULL COMMENT '关联单号',
  `merchant_no` varchar(40) DEFAULT NULL COMMENT '商户号',
  `action_taken` varchar(20) DEFAULT NULL COMMENT '处置动作：PASS/REJECT/HOLD/REPORT',
  `hit_at` datetime(6) NOT NULL COMMENT '命中时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_risk_hit_no` (`hit_no`),
  KEY `idx_risk_hit_ref` (`ref_no`),
  KEY `idx_risk_hit_time` (`hit_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='名单命中记录';

-- ----------------------------
-- risk_case  风控案件  一次处置一个案件，复核后给出放行/拒绝/上报的结论
-- ----------------------------
CREATE TABLE `risk_case` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `case_no` varchar(40) NOT NULL COMMENT '案件号',
  `ref_type` varchar(16) NOT NULL COMMENT '关联类型：INTENT/ATTEMPT/PAYOUT/MERCHANT',
  `ref_no` varchar(60) NOT NULL COMMENT '关联单号',
  `merchant_no` varchar(40) DEFAULT NULL COMMENT '商户号',
  `risk_level` varchar(8) NOT NULL COMMENT '风险等级：HIGH/MID/LOW',
  `hit_rules` varchar(300) DEFAULT NULL COMMENT '命中的规则号（逗号分隔）',
  `amount_minor` bigint DEFAULT NULL COMMENT '涉及金额（分）',
  `currency` varchar(3) DEFAULT NULL COMMENT '币种',
  `status` varchar(16) NOT NULL COMMENT '状态：OPEN/REVIEWING/RELEASED 放行/BLOCKED 拦截/REPORTED 已上报',
  `assignee` varchar(40) DEFAULT NULL COMMENT '处理人',
  `decision` varchar(300) DEFAULT NULL COMMENT '处置结论',
  `closed_at` datetime(6) DEFAULT NULL COMMENT '关闭时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_risk_case_no` (`case_no`),
  KEY `idx_risk_case_status` (`status`, `risk_level`),
  KEY `idx_risk_case_ref` (`ref_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='风控案件';

-- ----------------------------
-- kyc_case  KYC 尽调  分级尽调、定期复审，高风险商户要持续尽调
-- ----------------------------
CREATE TABLE `kyc_case` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `kyc_no` varchar(40) NOT NULL COMMENT '尽调案件号',
  `merchant_no` varchar(40) NOT NULL COMMENT '商户号',
  `subject_type` varchar(16) NOT NULL COMMENT '主体类型：ENTERPRISE/INDIVIDUAL/PERSON',
  `kyc_level` varchar(16) NOT NULL COMMENT '尽调等级：SIMPLIFIED 简化/STANDARD 标准/ENHANCED 强化',
  `risk_rating` varchar(8) DEFAULT NULL COMMENT '风险评级：HIGH/MID/LOW',
  `status` varchar(16) NOT NULL COMMENT '状态：PENDING/IN_REVIEW/APPROVED/REJECTED/RE_KYC 待复审',
  `reviewer` varchar(40) DEFAULT NULL COMMENT '审核人',
  `review_at` datetime(6) DEFAULT NULL COMMENT '审核时间',
  `next_review_date` date DEFAULT NULL COMMENT '下次复审日期',
  `remark` varchar(300) DEFAULT NULL COMMENT '备注',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_kyc_no` (`kyc_no`),
  KEY `idx_kyc_merchant` (`merchant_no`, `status`),
  KEY `idx_kyc_next_review` (`next_review_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='KYC 尽调案件';

-- ----------------------------
-- kyc_beneficiary  受益所有人  穿透到自然人与持股比例，是反洗钱硬要求
-- ----------------------------
CREATE TABLE `kyc_beneficiary` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `ubo_no` varchar(40) NOT NULL COMMENT '受益人号',
  `merchant_no` varchar(40) NOT NULL COMMENT '商户号',
  `kyc_no` varchar(40) DEFAULT NULL COMMENT '尽调案件号',
  `name` varchar(60) NOT NULL COMMENT '姓名',
  `id_type` varchar(16) DEFAULT NULL COMMENT '证件类型：ID_CARD/PASSPORT/LICENSE',
  `id_no_masked` varchar(40) DEFAULT NULL COMMENT '证件号（脱敏）',
  `nationality` varchar(2) DEFAULT NULL COMMENT '国籍',
  `country_code` varchar(2) DEFAULT NULL COMMENT '居住国家',
  `ownership_bps` int DEFAULT NULL COMMENT '持股比例（万分比），25% 以上须识别',
  `is_controller` tinyint NOT NULL DEFAULT 0 COMMENT '是否实际控制人：1 是',
  `verify_status` varchar(12) NOT NULL COMMENT '核验状态：PENDING/PASSED/REJECTED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_ubo_no` (`ubo_no`),
  KEY `idx_ubo_merchant` (`merchant_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='受益所有人';

-- ----------------------------
-- aml_report  反洗钱报告  大额与可疑交易，报送状态与回执要留档
-- ----------------------------
CREATE TABLE `aml_report` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `report_no` varchar(40) NOT NULL COMMENT '报告号',
  `report_type` varchar(16) NOT NULL COMMENT '类型：LARGE 大额/SUSPICIOUS 可疑',
  `ref_type` varchar(16) NOT NULL COMMENT '关联类型：MERCHANT/INTENT/PAYOUT/DECLARATION',
  `ref_no` varchar(60) NOT NULL COMMENT '关联单号',
  `merchant_no` varchar(40) DEFAULT NULL COMMENT '商户号',
  `amount_minor` bigint NOT NULL COMMENT '金额（分）',
  `currency` varchar(3) NOT NULL COMMENT '币种',
  `amount_usd_minor` bigint DEFAULT NULL COMMENT '折美元金额（分）',
  `rule_hit` varchar(200) DEFAULT NULL COMMENT '触发依据（规则号或监管口径）',
  `summary` varchar(500) NOT NULL COMMENT '报告摘要',
  `status` varchar(12) NOT NULL COMMENT '状态：DRAFT/SUBMITTED/ACCEPTED/REJECTED',
  `submitted_at` datetime(6) DEFAULT NULL COMMENT '报送时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_aml_report_no` (`report_no`),
  KEY `idx_aml_type` (`report_type`, `status`),
  KEY `idx_aml_merchant` (`merchant_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='反洗钱报告';