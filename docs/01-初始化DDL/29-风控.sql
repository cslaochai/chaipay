-- 领域：29-风控（风控）
-- 库：chaipay    表数：15
-- 说明：规则要能配条件、配动作、能版本化；评分要能解释是哪几个特征打出来的；设备与 IP 要能沉淀信誉。

-- ----------------------------
-- risk_rule_condition  规则条件  一条规则的多个判断条件
-- ----------------------------
CREATE TABLE `risk_rule_condition` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `cond_no` varchar(40) NOT NULL COMMENT '条件号',
  `rule_no` varchar(40) NOT NULL COMMENT '规则号',
  `field_name` varchar(60) NOT NULL COMMENT '字段名',
  `operator` varchar(8) NOT NULL COMMENT '运算符：GT/LT/EQ/IN/NOT_IN/BETWEEN',
  `value` varchar(200) NOT NULL COMMENT '比较值',
  `logic` varchar(8) NOT NULL COMMENT '与上一条件的组合：AND/OR',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_risk_rule_condition_cond_no` (`cond_no`),
  KEY `idx_risk_rule_condition_rule_no` (`rule_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='规则条件';

-- ----------------------------
-- risk_rule_action  规则动作  命中后做什么
-- ----------------------------
CREATE TABLE `risk_rule_action` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `action_no` varchar(40) NOT NULL COMMENT '动作号',
  `rule_no` varchar(40) NOT NULL COMMENT '规则号',
  `action_type` varchar(24) NOT NULL COMMENT '动作：PASS/REJECT/REVIEW/CHALLENGE_3DS/LIMIT',
  `params` varchar(300) DEFAULT NULL COMMENT '动作参数',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_risk_rule_action_action_no` (`action_no`),
  KEY `idx_risk_rule_action_rule_no` (`rule_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='规则动作';

-- ----------------------------
-- risk_rule_version  规则版本  规则快照，历史判定可回溯
-- ----------------------------
CREATE TABLE `risk_rule_version` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `version_no` varchar(40) NOT NULL COMMENT '版本号',
  `rule_no` varchar(40) NOT NULL COMMENT '规则号',
  `version` int NOT NULL COMMENT '版本序号',
  `content` longtext NOT NULL COMMENT '规则完整定义',
  `status` varchar(16) NOT NULL COMMENT '状态：DRAFT/ACTIVE/RETIRED',
  `published_at` datetime(6) DEFAULT NULL COMMENT '发布时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_risk_rule_version_version_no` (`version_no`),
  KEY `idx_risk_rule_version_rule_no` (`rule_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='规则版本';

-- ----------------------------
-- risk_model  风控模型  评分卡或规则集的组合
-- ----------------------------
CREATE TABLE `risk_model` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `model_no` varchar(40) NOT NULL COMMENT '模型号',
  `model_name` varchar(80) NOT NULL COMMENT '模型名称',
  `model_type` varchar(24) NOT NULL COMMENT '类型：SCORECARD/RULESET/ML',
  `version` varchar(16) NOT NULL COMMENT '版本',
  `status` varchar(16) NOT NULL COMMENT '状态：ACTIVE/RETIRED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_risk_model_model_no` (`model_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='风控模型';

-- ----------------------------
-- risk_feature  特征定义  评分用到的每个特征
-- ----------------------------
CREATE TABLE `risk_feature` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `feature_code` varchar(40) NOT NULL COMMENT '特征编码',
  `feature_name` varchar(60) NOT NULL COMMENT '特征名称',
  `data_type` varchar(16) NOT NULL COMMENT '类型：NUMBER/STRING/BOOL',
  `window_min` int DEFAULT NULL COMMENT '统计窗口（分钟）',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_risk_feature_feature_code` (`feature_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='特征定义';

-- ----------------------------
-- risk_model_feature  模型特征  模型与特征的权重关系
-- ----------------------------
CREATE TABLE `risk_model_feature` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `model_no` varchar(40) NOT NULL COMMENT '模型号',
  `feature_code` varchar(40) NOT NULL COMMENT '特征编码',
  `weight_bps` int NOT NULL COMMENT '权重（万分比）',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_risk_model_feature_model_no` (`model_no`),
  KEY `idx_risk_model_feature_feature_code` (`feature_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='模型特征';

-- ----------------------------
-- risk_score  评分记录  一次判定的总分与等级
-- ----------------------------
CREATE TABLE `risk_score` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `score_no` varchar(40) NOT NULL COMMENT '评分号',
  `ref_type` varchar(16) NOT NULL COMMENT '对象类型：INTENT/ATTEMPT/PAYOUT',
  `ref_no` varchar(60) NOT NULL COMMENT '对象单号',
  `model_no` varchar(40) DEFAULT NULL COMMENT '模型号',
  `total_score` int NOT NULL COMMENT '总分',
  `risk_level` varchar(8) NOT NULL COMMENT '等级：HIGH/MID/LOW',
  `scored_at` datetime(6) NOT NULL COMMENT '评分时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_risk_score_score_no` (`score_no`),
  KEY `idx_risk_score_ref_no` (`ref_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='评分记录';

-- ----------------------------
-- risk_score_detail  评分明细  分数由哪几个特征贡献
-- ----------------------------
CREATE TABLE `risk_score_detail` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `score_no` varchar(40) NOT NULL COMMENT '评分号',
  `feature_code` varchar(40) NOT NULL COMMENT '特征编码',
  `feature_value` varchar(120) NOT NULL COMMENT '特征值',
  `score` int NOT NULL COMMENT '贡献分',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_risk_score_detail_score_no` (`score_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='评分明细';

-- ----------------------------
-- device_fingerprint  设备指纹  同一设备多次换卡换号的识别依据
-- ----------------------------
CREATE TABLE `device_fingerprint` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `device_id` varchar(64) NOT NULL COMMENT '设备标识',
  `fingerprint` varchar(120) NOT NULL COMMENT '指纹摘要',
  `os` varchar(32) DEFAULT NULL COMMENT '操作系统',
  `browser` varchar(32) DEFAULT NULL COMMENT '浏览器',
  `first_seen` datetime(6) NOT NULL COMMENT '首次出现',
  `last_seen` datetime(6) NOT NULL COMMENT '最近出现',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_device_fingerprint_device_id` (`device_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='设备指纹';

-- ----------------------------
-- ip_reputation  IP 信誉  IP 的国家、代理标记与历史命中
-- ----------------------------
CREATE TABLE `ip_reputation` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `ip_no` varchar(40) NOT NULL COMMENT '记录号',
  `ip_value` varchar(64) NOT NULL COMMENT 'IP',
  `country_code` varchar(2) DEFAULT NULL COMMENT '归属国家',
  `risk_level` varchar(8) NOT NULL COMMENT '风险等级',
  `hit_count` int NOT NULL COMMENT '命中次数',
  `updated_at` datetime(6) NOT NULL COMMENT '更新时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_ip_reputation_ip_no` (`ip_no`),
  UNIQUE KEY `uk_ip_reputation_ip_value` (`ip_value`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='IP 信誉';

-- ----------------------------
-- velocity_counter  频次计数  滑动窗口内的笔数或金额
-- ----------------------------
CREATE TABLE `velocity_counter` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `counter_no` varchar(40) NOT NULL COMMENT '计数号',
  `counter_key` varchar(120) NOT NULL COMMENT '计数维度键',
  `window_type` varchar(16) NOT NULL COMMENT '窗口：1M/10M/1H/1D',
  `window_start` datetime(6) NOT NULL COMMENT '窗口起点',
  `count_value` int NOT NULL COMMENT '计数值',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_velocity_counter_counter_no` (`counter_no`),
  KEY `idx_velocity_counter_counter_key` (`counter_key`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='频次计数';

-- ----------------------------
-- velocity_rule  频次规则  多少笔、多少金额触发动作
-- ----------------------------
CREATE TABLE `velocity_rule` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `rule_no` varchar(40) NOT NULL COMMENT '规则号',
  `dimension` varchar(24) NOT NULL COMMENT '维度：CARD/IP/DEVICE/MERCHANT/EMAIL',
  `window_sec` int NOT NULL COMMENT '窗口秒数',
  `threshold` int NOT NULL COMMENT '阈值',
  `action` varchar(16) NOT NULL COMMENT '动作：REVIEW/REJECT',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_velocity_rule_rule_no` (`rule_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='频次规则';

-- ----------------------------
-- risk_case_action  案件处置动作  复核过程中的每一步
-- ----------------------------
CREATE TABLE `risk_case_action` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `action_no` varchar(40) NOT NULL COMMENT '动作号',
  `case_no` varchar(40) NOT NULL COMMENT '案件号',
  `action_type` varchar(24) NOT NULL COMMENT '动作：REVIEW/RELEASE/BLOCK/REPORT',
  `remark` varchar(300) DEFAULT NULL COMMENT '说明',
  `operator` varchar(40) NOT NULL COMMENT '操作人',
  `acted_at` datetime(6) NOT NULL COMMENT '操作时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_risk_case_action_action_no` (`action_no`),
  KEY `idx_risk_case_action_case_no` (`case_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='案件处置动作';

-- ----------------------------
-- risk_case_evidence  案件证据  截图、日志、对话片段
-- ----------------------------
CREATE TABLE `risk_case_evidence` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `evidence_no` varchar(40) NOT NULL COMMENT '证据号',
  `case_no` varchar(40) NOT NULL COMMENT '案件号',
  `evidence_type` varchar(24) NOT NULL COMMENT '类型：SCREENSHOT/LOG/CHAT/DOCUMENT',
  `file_url` varchar(400) DEFAULT NULL COMMENT '文件地址',
  `content` varchar(500) DEFAULT NULL COMMENT '文字内容',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_risk_case_evidence_evidence_no` (`evidence_no`),
  KEY `idx_risk_case_evidence_case_no` (`case_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='案件证据';

-- ----------------------------
-- chargeback_alert  拒付预警  卡组织监控计划的前置告警
-- ----------------------------
CREATE TABLE `chargeback_alert` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `alert_no` varchar(40) NOT NULL COMMENT '预警号',
  `merchant_no` varchar(40) NOT NULL COMMENT '商户号',
  `alert_type` varchar(24) NOT NULL COMMENT '类型：VDMP 拒付率/VAMP 欺诈/REFUND 退款率',
  `alert_value` int NOT NULL COMMENT '当前值（万分比）',
  `threshold` int NOT NULL COMMENT '阈值（万分比）',
  `status` varchar(16) NOT NULL COMMENT '状态：OPEN/ACK/CLOSED',
  `alerted_at` datetime(6) NOT NULL COMMENT '触发时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_chargeback_alert_alert_no` (`alert_no`),
  KEY `idx_chargeback_alert_merchant_no` (`merchant_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='拒付预警';
