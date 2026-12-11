-- 领域：23-商户与进件（商户与进件）
-- 库：chaipay    表数：28
-- 说明：一个商户是一组事实的集合：主体、联系人、地址、类目、股东、合同、费率、限额、门店、终端、状态变更。任何一项单独存都会在变更时丢历史。

-- ----------------------------
-- merchant_ext  商户扩展信息  工商与经营规模信息
-- ----------------------------
CREATE TABLE `merchant_ext` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `merchant_no` varchar(40) NOT NULL COMMENT '商户号',
  `legal_person` varchar(60) DEFAULT NULL COMMENT '法人姓名',
  `reg_capital_minor` bigint DEFAULT NULL COMMENT '注册资本（分）',
  `established_date` date DEFAULT NULL COMMENT '成立日期',
  `employee_count` int DEFAULT NULL COMMENT '员工人数',
  `website` varchar(200) DEFAULT NULL COMMENT '网站',
  `annual_volume_minor` bigint DEFAULT NULL COMMENT '年交易规模（分）',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_merchant_ext_merchant_no` (`merchant_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='商户扩展信息';

-- ----------------------------
-- merchant_contact  商户联系人  运营、财务、技术多角色联系人
-- ----------------------------
CREATE TABLE `merchant_contact` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `merchant_no` varchar(40) NOT NULL COMMENT '商户号',
  `contact_type` varchar(16) NOT NULL COMMENT '类型：OPERATION/FINANCE/TECH/LEGAL',
  `name` varchar(60) NOT NULL COMMENT '姓名',
  `mobile` varchar(32) NOT NULL COMMENT '手机号',
  `email` varchar(80) DEFAULT NULL COMMENT '邮箱',
  `is_default` tinyint NOT NULL COMMENT '是否默认联系人：1 是',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_merchant_contact_merchant_no` (`merchant_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='商户联系人';

-- ----------------------------
-- merchant_address  商户地址  注册地、经营地、收件地
-- ----------------------------
CREATE TABLE `merchant_address` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `merchant_no` varchar(40) NOT NULL COMMENT '商户号',
  `address_type` varchar(16) NOT NULL COMMENT '类型：REGISTERED/BUSINESS/MAILING',
  `country_code` varchar(2) NOT NULL COMMENT '国家',
  `province` varchar(60) DEFAULT NULL COMMENT '省/州',
  `city` varchar(60) DEFAULT NULL COMMENT '城市',
  `detail` varchar(200) NOT NULL COMMENT '详细地址',
  `postcode` varchar(16) DEFAULT NULL COMMENT '邮编',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_merchant_address_merchant_no` (`merchant_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='商户地址';

-- ----------------------------
-- merchant_business  商户经营类目  类目决定 interchange 档位与可售商品
-- ----------------------------
CREATE TABLE `merchant_business` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `merchant_no` varchar(40) NOT NULL COMMENT '商户号',
  `category_code` varchar(16) NOT NULL COMMENT '类目编码',
  `category_name` varchar(60) NOT NULL COMMENT '类目名称',
  `is_main` tinyint NOT NULL COMMENT '是否主营：1 是',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_merchant_business_merchant_no` (`merchant_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='商户经营类目';

-- ----------------------------
-- merchant_shareholder  商户股东  股权结构，与受益所有人互为校验
-- ----------------------------
CREATE TABLE `merchant_shareholder` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `merchant_no` varchar(40) NOT NULL COMMENT '商户号',
  `name` varchar(60) NOT NULL COMMENT '股东姓名',
  `id_no_masked` varchar(40) DEFAULT NULL COMMENT '证件号（脱敏）',
  `ownership_bps` int NOT NULL COMMENT '持股比例（万分比）',
  `is_controller` tinyint NOT NULL COMMENT '是否实际控制人：1 是',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_merchant_shareholder_merchant_no` (`merchant_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='商户股东';

-- ----------------------------
-- merchant_bank_verify  结算户打款验证  小额打款验证账户真实性
-- ----------------------------
CREATE TABLE `merchant_bank_verify` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `merchant_no` varchar(40) NOT NULL COMMENT '商户号',
  `settle_account_no` varchar(40) NOT NULL COMMENT '结算账户号',
  `verify_amount_minor` bigint NOT NULL COMMENT '验证金额（分）',
  `verify_status` varchar(16) NOT NULL COMMENT '状态：PENDING/SENT/VERIFIED/FAILED',
  `verified_at` datetime(6) DEFAULT NULL COMMENT '验证时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_merchant_bank_verify_merchant_no` (`merchant_no`),
  KEY `idx_merchant_bank_verify_settle_account_no` (`settle_account_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='结算户打款验证';

-- ----------------------------
-- merchant_apply_step  进件步骤  分步保存进件进度，中断可续
-- ----------------------------
CREATE TABLE `merchant_apply_step` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `apply_no` varchar(40) NOT NULL COMMENT '申请号',
  `step_no` int NOT NULL COMMENT '步骤序号',
  `step_name` varchar(60) NOT NULL COMMENT '步骤名称',
  `status` varchar(16) NOT NULL COMMENT '状态：PENDING/DONE/SKIPPED',
  `finished_at` datetime(6) DEFAULT NULL COMMENT '完成时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_merchant_apply_step_apply_no` (`apply_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='进件步骤';

-- ----------------------------
-- merchant_apply_supplement  进件补件记录  缺什么、要了几次、交没交
-- ----------------------------
CREATE TABLE `merchant_apply_supplement` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `apply_no` varchar(40) NOT NULL COMMENT '申请号',
  `item_name` varchar(60) NOT NULL COMMENT '补件项',
  `requirement` varchar(300) NOT NULL COMMENT '补件要求',
  `submitted_at` datetime(6) DEFAULT NULL COMMENT '提交时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_merchant_apply_supplement_apply_no` (`apply_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='进件补件记录';

-- ----------------------------
-- merchant_apply_audit  进件审核记录  初审复审各自的结论
-- ----------------------------
CREATE TABLE `merchant_apply_audit` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `apply_no` varchar(40) NOT NULL COMMENT '申请号',
  `auditor` varchar(40) NOT NULL COMMENT '审核人',
  `audit_level` varchar(16) NOT NULL COMMENT '层级：FIRST/SECOND/RISK',
  `result` varchar(16) NOT NULL COMMENT '结论：PASS/REJECT/RETURN',
  `remark` varchar(300) DEFAULT NULL COMMENT '意见',
  `audited_at` datetime(6) NOT NULL COMMENT '审核时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_merchant_apply_audit_apply_no` (`apply_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='进件审核记录';

-- ----------------------------
-- merchant_document_ocr  证照识别结果  营业执照等 OCR 字段与置信度
-- ----------------------------
CREATE TABLE `merchant_document_ocr` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `doc_no` varchar(40) NOT NULL COMMENT '材料号',
  `ocr_field` varchar(40) NOT NULL COMMENT '字段名',
  `ocr_value` varchar(200) NOT NULL COMMENT '识别值',
  `confidence_bps` int DEFAULT NULL COMMENT '置信度（万分比）',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_merchant_document_ocr_doc_no` (`doc_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='证照识别结果';

-- ----------------------------
-- merchant_document_verify  证照核验记录  工商、公安、银行各渠道核验
-- ----------------------------
CREATE TABLE `merchant_document_verify` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `doc_no` varchar(40) NOT NULL COMMENT '材料号',
  `verify_channel` varchar(24) NOT NULL COMMENT '核验渠道：SAIC/POLICE/BANK/MANUAL',
  `result` varchar(16) NOT NULL COMMENT '结果：PASS/FAIL/UNKNOWN',
  `response` varchar(500) DEFAULT NULL COMMENT '渠道返回摘要',
  `verified_at` datetime(6) NOT NULL COMMENT '核验时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_merchant_document_verify_doc_no` (`doc_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='证照核验记录';

-- ----------------------------
-- merchant_contract  商户合同  费率、结算周期、违约条款都以合同为准
-- ----------------------------
CREATE TABLE `merchant_contract` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `contract_no` varchar(40) NOT NULL COMMENT '合同号',
  `merchant_no` varchar(40) NOT NULL COMMENT '商户号',
  `contract_type` varchar(24) NOT NULL COMMENT '类型：ACQUIRING/PAYOUT/FX/FRAMEWORK',
  `start_date` date NOT NULL COMMENT '生效日期',
  `end_date` date DEFAULT NULL COMMENT '到期日期',
  `signed_at` datetime(6) DEFAULT NULL COMMENT '签署时间',
  `status` varchar(16) NOT NULL COMMENT '状态：DRAFT/ACTIVE/EXPIRED/TERMINATED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_merchant_contract_contract_no` (`contract_no`),
  KEY `idx_merchant_contract_merchant_no` (`merchant_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='商户合同';

-- ----------------------------
-- merchant_contract_annex  合同附件  补充协议与报价单
-- ----------------------------
CREATE TABLE `merchant_contract_annex` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `contract_no` varchar(40) NOT NULL COMMENT '合同号',
  `annex_name` varchar(120) NOT NULL COMMENT '附件名',
  `file_url` varchar(400) NOT NULL COMMENT '文件地址',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_merchant_contract_annex_contract_no` (`contract_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='合同附件';

-- ----------------------------
-- merchant_rate_change  费率变更记录  改价留痕，谁批的、什么时候生效
-- ----------------------------
CREATE TABLE `merchant_rate_change` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `change_no` varchar(40) NOT NULL COMMENT '变更单号',
  `merchant_no` varchar(40) NOT NULL COMMENT '商户号',
  `before_rate_bps` int NOT NULL COMMENT '调整前费率（万分比）',
  `after_rate_bps` int NOT NULL COMMENT '调整后费率（万分比）',
  `before_fixed_fee_minor` bigint NOT NULL COMMENT '调整前固定手续费（最小单位）',
  `after_fixed_fee_minor` bigint NOT NULL COMMENT '调整后固定手续费（最小单位）',
  `reason` varchar(300) NOT NULL COMMENT '变更原因',
  `status` varchar(16) NOT NULL COMMENT '状态：PENDING/APPROVED/REJECTED',
  `requested_by` varchar(40) NOT NULL COMMENT '申请人',
  `requested_at` datetime(6) NOT NULL COMMENT '申请时间',
  `reviewed_by` varchar(40) DEFAULT NULL COMMENT '审核人',
  `reviewed_at` datetime(6) DEFAULT NULL COMMENT '审核时间',
  `review_remark` varchar(300) DEFAULT NULL COMMENT '审核意见',
  `effective_at` datetime(6) NOT NULL COMMENT '生效时间，审核通过时回写',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_merchant_rate_change_change_no` (`change_no`),
  KEY `idx_merchant_rate_change_merchant_no` (`merchant_no`),
  KEY `idx_merchant_rate_change_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='商户费率变更申请';

-- ----------------------------
-- merchant_rate_quote  费率报价单  销售给商户的报价，签约前有效
-- ----------------------------
CREATE TABLE `merchant_rate_quote` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `quote_no` varchar(40) NOT NULL COMMENT '报价号',
  `merchant_no` varchar(40) NOT NULL COMMENT '商户号',
  `product_code` varchar(24) NOT NULL COMMENT '产品',
  `currency` varchar(3) NOT NULL COMMENT '币种',
  `quoted_rate_bps` int NOT NULL COMMENT '报价费率（万分比）',
  `quoted_at` datetime(6) NOT NULL COMMENT '报价时间',
  `expire_at` datetime(6) NOT NULL COMMENT '失效时间',
  `status` varchar(16) NOT NULL COMMENT '状态：OPEN/ACCEPTED/EXPIRED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_merchant_rate_quote_quote_no` (`quote_no`),
  KEY `idx_merchant_rate_quote_merchant_no` (`merchant_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='费率报价单';

-- ----------------------------
-- merchant_product_limit  产品限额明细  产品维度按限额类型分别设值
-- ----------------------------
CREATE TABLE `merchant_product_limit` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `merchant_no` varchar(40) NOT NULL COMMENT '商户号',
  `product_code` varchar(24) NOT NULL COMMENT '产品',
  `limit_type` varchar(24) NOT NULL COMMENT '类型：SINGLE/DAILY/MONTHLY/COUNT',
  `currency` varchar(3) NOT NULL COMMENT '币种',
  `limit_minor` bigint NOT NULL COMMENT '限额值（分）',
  `used_minor` bigint NOT NULL COMMENT '已用（分）',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_merchant_product_limit_merchant_no` (`merchant_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='产品限额明细';

-- ----------------------------
-- merchant_limit_usage  限额使用流水  按日累计，超限直接拒绝
-- ----------------------------
CREATE TABLE `merchant_limit_usage` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `merchant_no` varchar(40) NOT NULL COMMENT '商户号',
  `product_code` varchar(24) NOT NULL COMMENT '产品',
  `limit_type` varchar(24) NOT NULL COMMENT '限额类型',
  `biz_date` date NOT NULL COMMENT '业务日期',
  `used_minor` bigint NOT NULL COMMENT '已用（分）',
  `biz_count` int NOT NULL COMMENT '笔数',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_merchant_limit_usage_merchant_no` (`merchant_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='限额使用流水';

-- ----------------------------
-- merchant_store  商户门店  线下收单按门店结算与对账
-- ----------------------------
CREATE TABLE `merchant_store` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `store_no` varchar(40) NOT NULL COMMENT '门店号',
  `merchant_no` varchar(40) NOT NULL COMMENT '商户号',
  `store_name` varchar(80) NOT NULL COMMENT '门店名称',
  `country_code` varchar(2) NOT NULL COMMENT '国家',
  `city` varchar(60) DEFAULT NULL COMMENT '城市',
  `address` varchar(200) DEFAULT NULL COMMENT '地址',
  `status` varchar(16) NOT NULL COMMENT '状态：ACTIVE/CLOSED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_merchant_store_store_no` (`store_no`),
  KEY `idx_merchant_store_merchant_no` (`merchant_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='商户门店';

-- ----------------------------
-- merchant_terminal  商户终端  POS、码牌、APP、Web
-- ----------------------------
CREATE TABLE `merchant_terminal` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `terminal_no` varchar(40) NOT NULL COMMENT '终端号',
  `store_no` varchar(40) NOT NULL COMMENT '门店号',
  `terminal_type` varchar(16) NOT NULL COMMENT '类型：POS/QR/APP/WEB',
  `device_no` varchar(64) DEFAULT NULL COMMENT '设备编号',
  `status` varchar(16) NOT NULL COMMENT '状态：ACTIVE/OFFLINE/DISABLED',
  `bind_at` datetime(6) DEFAULT NULL COMMENT '绑定时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_merchant_terminal_terminal_no` (`terminal_no`),
  KEY `idx_merchant_terminal_store_no` (`store_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='商户终端';

-- ----------------------------
-- merchant_terminal_bind  终端绑定记录  换店、换商户、解绑都要留痕
-- ----------------------------
CREATE TABLE `merchant_terminal_bind` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `terminal_no` varchar(40) NOT NULL COMMENT '终端号',
  `merchant_no` varchar(40) NOT NULL COMMENT '商户号',
  `store_no` varchar(40) DEFAULT NULL COMMENT '门店号',
  `action` varchar(16) NOT NULL COMMENT '动作：BIND/UNBIND',
  `operated_at` datetime(6) NOT NULL COMMENT '操作时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_merchant_terminal_bind_terminal_no` (`terminal_no`),
  KEY `idx_merchant_terminal_bind_merchant_no` (`merchant_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='终端绑定记录';

-- ----------------------------
-- merchant_tag  商户标签  标签用于分组运营与风控
-- ----------------------------
CREATE TABLE `merchant_tag` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `tag_code` varchar(32) NOT NULL COMMENT '标签编码',
  `tag_name` varchar(40) NOT NULL COMMENT '标签名称',
  `tag_type` varchar(16) NOT NULL COMMENT '类型：RISK/INDUSTRY/VIP',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_merchant_tag_tag_code` (`tag_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='商户标签';

-- ----------------------------
-- merchant_tag_rel  商户标签关联  商户与标签多对多
-- ----------------------------
CREATE TABLE `merchant_tag_rel` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `merchant_no` varchar(40) NOT NULL COMMENT '商户号',
  `tag_code` varchar(32) NOT NULL COMMENT '标签编码',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_merchant_tag_rel_merchant_no` (`merchant_no`),
  KEY `idx_merchant_tag_rel_tag_code` (`tag_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='商户标签关联';

-- ----------------------------
-- merchant_group  商户分组  按渠道、行业或BD分组
-- ----------------------------
CREATE TABLE `merchant_group` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `group_code` varchar(40) NOT NULL COMMENT '分组编码',
  `group_name` varchar(60) NOT NULL COMMENT '分组名称',
  `group_type` varchar(16) NOT NULL COMMENT '类型：CHANNEL/INDUSTRY/BD',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_merchant_group_group_code` (`group_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='商户分组';

-- ----------------------------
-- merchant_group_rel  商户分组关联  商户与分组多对多
-- ----------------------------
CREATE TABLE `merchant_group_rel` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `group_code` varchar(40) NOT NULL COMMENT '分组编码',
  `merchant_no` varchar(40) NOT NULL COMMENT '商户号',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_merchant_group_rel_group_code` (`group_code`),
  KEY `idx_merchant_group_rel_merchant_no` (`merchant_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='商户分组关联';

-- ----------------------------
-- merchant_status_log  商户状态变更  正常、冻结、关闭的每次迁移
-- ----------------------------
CREATE TABLE `merchant_status_log` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `merchant_no` varchar(40) NOT NULL COMMENT '商户号',
  `from_status` varchar(16) NOT NULL COMMENT '原状态',
  `to_status` varchar(16) NOT NULL COMMENT '新状态',
  `reason` varchar(300) DEFAULT NULL COMMENT '原因',
  `operator` varchar(40) NOT NULL COMMENT '操作人',
  `changed_at` datetime(6) NOT NULL COMMENT '变更时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_merchant_status_log_merchant_no` (`merchant_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='商户状态变更';

-- ----------------------------
-- merchant_freeze  商户冻结  风控或合规冻结资金与交易
-- ----------------------------
CREATE TABLE `merchant_freeze` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `freeze_no` varchar(40) NOT NULL COMMENT '冻结号',
  `merchant_no` varchar(40) NOT NULL COMMENT '商户号',
  `freeze_type` varchar(24) NOT NULL COMMENT '类型：TRADE 交易/FUND 资金/FULL 全停',
  `amount_minor` bigint DEFAULT NULL COMMENT '冻结金额（分）',
  `reason` varchar(300) NOT NULL COMMENT '冻结原因',
  `status` varchar(16) NOT NULL COMMENT '状态：FROZEN/RELEASED',
  `frozen_at` datetime(6) DEFAULT NULL COMMENT '冻结时间',
  `released_at` datetime(6) DEFAULT NULL COMMENT '解冻时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_merchant_freeze_freeze_no` (`freeze_no`),
  KEY `idx_merchant_freeze_merchant_no` (`merchant_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='商户冻结';

-- ----------------------------
-- merchant_settle_plan  商户结算方案  结算周期与起打金额的商户级配置
-- ----------------------------
CREATE TABLE `merchant_settle_plan` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `plan_no` varchar(40) NOT NULL COMMENT '方案号',
  `merchant_no` varchar(40) NOT NULL COMMENT '商户号',
  `cycle_type` varchar(16) NOT NULL COMMENT '周期：T0/T1/T3/WEEKLY/MONTHLY',
  `cutoff_time` varchar(8) NOT NULL COMMENT '日切时点',
  `min_amount_minor` bigint NOT NULL COMMENT '起打金额（分）',
  `currency` varchar(3) NOT NULL COMMENT '币种',
  `status` varchar(16) NOT NULL COMMENT '状态：ACTIVE/DISABLED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_merchant_settle_plan_plan_no` (`plan_no`),
  KEY `idx_merchant_settle_plan_merchant_no` (`merchant_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='商户结算方案';

-- ----------------------------
-- merchant_risk_profile  商户风险画像  拒付率、退款率、客单价、评分
-- ----------------------------
CREATE TABLE `merchant_risk_profile` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `merchant_no` varchar(40) NOT NULL COMMENT '商户号',
  `risk_level` varchar(8) NOT NULL COMMENT '风险等级：HIGH/MID/LOW',
  `chargeback_rate_bps` int DEFAULT NULL COMMENT '拒付率（万分比）',
  `refund_rate_bps` int DEFAULT NULL COMMENT '退款率（万分比）',
  `avg_ticket_minor` bigint DEFAULT NULL COMMENT '平均客单价（分）',
  `risk_score` int DEFAULT NULL COMMENT '风险评分',
  `updated_at` datetime(6) NOT NULL COMMENT '更新时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_merchant_risk_profile_merchant_no` (`merchant_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='商户风险画像';
