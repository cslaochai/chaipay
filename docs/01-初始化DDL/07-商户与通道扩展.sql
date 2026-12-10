-- 领域：07-商户与通道扩展（进件·资质·结算户·费率·产品·通道账户·通道凭证）
-- 库：chaipay    表数：8
-- 说明：原来的 merchant 只有一行快照，回答不了「这个商户是怎么被批进来的、按什么价收费、在通道侧叫什么名字」。
--       本文件把商户拆成主体（申请/资质）、商务（费率方案/产品）、资金（结算户）、接入（通道账户/凭证）四段。

-- ----------------------------
-- merchant_apply  商户进件申请单  一次进件一条申请，可复审、可补件，通过后才生成 merchant 行
-- ----------------------------
CREATE TABLE `merchant_apply` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `apply_no` varchar(40) NOT NULL COMMENT '进件申请号',
  `merchant_no` varchar(40) DEFAULT NULL COMMENT '商户号，审批通过后回填',
  `apply_type` varchar(16) NOT NULL COMMENT '申请类型：NEW 新进件 / UPGRADE 升级 / CHANGE 变更 / RE_KYC 复审',
  `subject_type` varchar(16) NOT NULL COMMENT '主体类型：ENTERPRISE 企业 / INDIVIDUAL 个体工商户 / PERSON 个人',
  `company_name` varchar(120) NOT NULL COMMENT '企业名称',
  `license_no` varchar(40) DEFAULT NULL COMMENT '统一社会信用代码',
  `legal_name` varchar(60) DEFAULT NULL COMMENT '法定代表人姓名',
  `legal_id_no` varchar(64) DEFAULT NULL COMMENT '法人证件号（密文）',
  `business_scope` varchar(500) DEFAULT NULL COMMENT '经营范围，外汇真实性审核要看',
  `contact_name` varchar(40) NOT NULL COMMENT '联系人',
  `contact_mobile` varchar(32) NOT NULL COMMENT '联系电话',
  `contact_email` varchar(80) DEFAULT NULL COMMENT '联系邮箱',
  `country_code` varchar(2) NOT NULL DEFAULT 'CN' COMMENT '注册国家/地区',
  `mcc` varchar(8) DEFAULT NULL COMMENT '行业类别码，卡组织定价与风控都用',
  `channel_code` varchar(40) DEFAULT NULL COMMENT '进件通道，走通道代进件时填',
  `channel_apply_no` varchar(64) DEFAULT NULL COMMENT '通道侧进件流水号',
  `status` varchar(24) NOT NULL COMMENT '状态：DRAFT/SUBMITTED/REVIEWING/SUPPLEMENT/CHANNEL_PENDING/APPROVED/REJECTED',
  `reject_reason` varchar(300) DEFAULT NULL COMMENT '驳回原因',
  `reviewer` varchar(40) DEFAULT NULL COMMENT '审核人',
  `submitted_at` datetime(6) DEFAULT NULL COMMENT '提交时间',
  `approved_at` datetime(6) DEFAULT NULL COMMENT '审批通过时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  `updated_at` datetime(6) NOT NULL COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_apply_no` (`apply_no`),
  KEY `idx_apply_status` (`status`),
  KEY `idx_apply_merchant` (`merchant_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='商户进件申请单';

-- ----------------------------
-- merchant_document  商户资质证照  一个商户多份材料，每份有有效期，过期即停业务
-- ----------------------------
CREATE TABLE `merchant_document` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `merchant_no` varchar(40) NOT NULL COMMENT '商户号',
  `doc_type` varchar(32) NOT NULL COMMENT '证照类型：LICENSE 营业执照/LEGAL_ID 法人证件/ACCOUNT_PERMIT 开户许可/INDUSTRY_LICENSE 行业许可/AGREEMENT 协议/UBO_PROOF 受益人证明/WEBSITE_SCREEN 网站截图',
  `doc_no` varchar(64) DEFAULT NULL COMMENT '证照编号',
  `file_url` varchar(400) NOT NULL COMMENT '文件地址',
  `issue_date` date DEFAULT NULL COMMENT '签发日期',
  `expire_date` date DEFAULT NULL COMMENT '到期日期，空表示长期',
  `verify_status` varchar(16) NOT NULL COMMENT '核验状态：PENDING/PASSED/REJECTED/EXPIRED',
  `verify_remark` varchar(300) DEFAULT NULL COMMENT '核验说明',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_doc_merchant` (`merchant_no`, `doc_type`),
  KEY `idx_doc_expire` (`expire_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='商户资质证照';

-- ----------------------------
-- merchant_settle_account  商户结算账户  钱最终打到这里，打款前必须验证过
-- ----------------------------
CREATE TABLE `merchant_settle_account` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `merchant_no` varchar(40) NOT NULL COMMENT '商户号',
  `account_seq` int NOT NULL COMMENT '账户序号，同商户下从 1 开始',
  `account_type` varchar(24) NOT NULL COMMENT '账户类型：CORPORATE 对公/BANK_CARD 对私卡/FOREIGN_BANK 境外账户/WALLET 第三方钱包',
  `account_name` varchar(120) NOT NULL COMMENT '户名',
  `bank_name` varchar(120) DEFAULT NULL COMMENT '开户行',
  `bank_branch` varchar(120) DEFAULT NULL COMMENT '支行',
  `bank_country` varchar(2) NOT NULL COMMENT '开户国家',
  `account_no_masked` varchar(40) NOT NULL COMMENT '账号（脱敏存储，只留前后四位）',
  `currency` varchar(3) NOT NULL COMMENT '账户币种',
  `is_default` tinyint NOT NULL DEFAULT 0 COMMENT '是否默认结算户：1 是',
  `verify_status` varchar(16) NOT NULL COMMENT '验证状态：PENDING/VERIFIED/FAILED',
  `verify_amount_minor` bigint DEFAULT NULL COMMENT '打款验证金额（分）',
  `verified_at` datetime(6) DEFAULT NULL COMMENT '验证通过时间',
  `status` varchar(16) NOT NULL COMMENT '状态：ACTIVE/FROZEN/DISABLED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_settle_merchant` (`merchant_no`, `is_default`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='商户结算账户';

-- ----------------------------
-- merchant_rate_plan  商户费率方案  一行一个版本，改价是新增版本而不是改旧值
-- ----------------------------
CREATE TABLE `merchant_rate_plan` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `plan_no` varchar(40) NOT NULL COMMENT '方案号',
  `merchant_no` varchar(40) NOT NULL COMMENT '商户号',
  `product_code` varchar(24) NOT NULL COMMENT '产品编码：ACQUIRING 收单/PAYOUT 代付/FX 换汇/RECHARGE 充值',
  `version` int NOT NULL COMMENT '版本号，自 1 递增',
  `currency` varchar(3) NOT NULL COMMENT '计价币种',
  `effective_from` datetime(6) NOT NULL COMMENT '生效时间',
  `effective_to` datetime(6) DEFAULT NULL COMMENT '失效时间，空表示当前生效',
  `status` varchar(12) NOT NULL COMMENT '状态：DRAFT/ACTIVE/EXPIRED',
  `approved_by` varchar(40) DEFAULT NULL COMMENT '审批人，改价必须留痕',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_rate_plan_no` (`plan_no`),
  KEY `idx_plan_merchant` (`merchant_no`, `product_code`, `status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='商户费率方案（版本化）';

-- ----------------------------
-- merchant_rate_item  费率明细  方案下按卡组织/卡种/区域拆价，支持阶梯与封顶
-- ----------------------------
CREATE TABLE `merchant_rate_item` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `plan_no` varchar(40) NOT NULL COMMENT '方案号',
  `scheme` varchar(16) NOT NULL COMMENT '卡组织：VISA/MASTERCARD/UNIONPAY/AMEX/JCB/LOCAL/ALL',
  `card_type` varchar(12) NOT NULL DEFAULT 'ALL' COMMENT '卡种：CREDIT/DEBIT/PREPAID/ALL',
  `region` varchar(32) NOT NULL DEFAULT 'ALL' COMMENT '区域：ALL/DOMESTIC/CROSS_BORDER 或具体国家码',
  `calc_mode` varchar(12) NOT NULL COMMENT '计费方式：PERCENT 比例/FIXED 固定/TIER 阶梯',
  `rate_bps` int DEFAULT NULL COMMENT '费率（万分比），38 表示 0.38%',
  `fixed_fee_minor` bigint DEFAULT NULL COMMENT '固定费（分）',
  `min_fee_minor` bigint DEFAULT NULL COMMENT '单笔最低收费（分）',
  `max_fee_minor` bigint DEFAULT NULL COMMENT '单笔封顶（分）',
  `tier_from_minor` bigint DEFAULT NULL COMMENT '阶梯起始金额（分）',
  `tier_to_minor` bigint DEFAULT NULL COMMENT '阶梯结束金额（分）',
  `cost_rate_bps` int DEFAULT NULL COMMENT '我方成本费率（万分比），与对客价分开记',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_rate_item_plan` (`plan_no`, `scheme`, `card_type`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='商户费率明细';

-- ----------------------------
-- merchant_product  商户产品开通  产品是能力开关，额度是监管与风控的硬约束
-- ----------------------------
CREATE TABLE `merchant_product` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `merchant_no` varchar(40) NOT NULL COMMENT '商户号',
  `product_code` varchar(24) NOT NULL COMMENT '产品编码：ACQUIRING/REFUND/PROFIT_SHARING 分账/PAYOUT 代付/FX 换汇/WITHDRAW 提现',
  `status` varchar(12) NOT NULL COMMENT '状态：ENABLED/SUSPENDED/CLOSED',
  `currency` varchar(3) NOT NULL COMMENT '额度币种',
  `single_limit_minor` bigint DEFAULT NULL COMMENT '单笔限额（分）',
  `daily_limit_minor` bigint DEFAULT NULL COMMENT '日累计限额（分）',
  `monthly_limit_minor` bigint DEFAULT NULL COMMENT '月累计限额（分）',
  `effective_from` datetime(6) NOT NULL COMMENT '生效时间',
  `effective_to` datetime(6) DEFAULT NULL COMMENT '失效时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_product_merchant` (`merchant_no`, `product_code`),
  KEY `idx_product_status` (`product_code`, `status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='商户产品开通与限额';

-- ----------------------------
-- channel_account  通道账户  商户在通道/收单行侧的映射，进件结果落这里
-- ----------------------------
CREATE TABLE `channel_account` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `channel_code` varchar(40) NOT NULL COMMENT '通道编码',
  `merchant_no` varchar(40) NOT NULL COMMENT '平台商户号',
  `channel_merchant_no` varchar(64) NOT NULL COMMENT '通道侧商户号',
  `channel_sub_merchant_no` varchar(64) DEFAULT NULL COMMENT '通道侧子商户号（服务商模式）',
  `channel_store_no` varchar(64) DEFAULT NULL COMMENT '通道侧门店号',
  `settle_currency` varchar(3) NOT NULL COMMENT '通道约定的结算币种',
  `settle_cycle` varchar(16) NOT NULL DEFAULT 'T1' COMMENT '通道给我们的结算周期：T1/T3/WEEKLY',
  `cost_rate_bps` int DEFAULT NULL COMMENT '通道成本费率（万分比）',
  `fixed_fee_minor` bigint DEFAULT NULL COMMENT '通道固定费（分）',
  `status` varchar(16) NOT NULL COMMENT '状态：PENDING_ONBOARD/ACTIVE/SUSPENDED/DISABLED',
  `onboard_at` datetime(6) DEFAULT NULL COMMENT '进件成功时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_channel_merchant` (`channel_code`, `merchant_no`),
  KEY `idx_channel_sub` (`channel_sub_merchant_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='通道侧商户映射';

-- ----------------------------
-- channel_credential  通道凭证  我们调通道用的密钥与证书，轮换要留旧记录
-- ----------------------------
CREATE TABLE `channel_credential` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `channel_code` varchar(40) NOT NULL COMMENT '通道编码',
  `cred_type` varchar(24) NOT NULL COMMENT '凭证类型：APP_KEY 应用密钥/RSA2_PRIVATE 商户私钥/PLATFORM_CERT 平台证书/API_SECRET 接口密钥',
  `key_alias` varchar(64) NOT NULL COMMENT '凭证别名，同通道可并存多套',
  `key_value` text DEFAULT NULL COMMENT '密钥内容（演示环境明文，生产走 KMS）',
  `cert_serial` varchar(80) DEFAULT NULL COMMENT '证书序列号',
  `cert_expire_at` datetime(6) DEFAULT NULL COMMENT '证书到期时间',
  `status` varchar(12) NOT NULL COMMENT '状态：ACTIVE/ROTATING/REVOKED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  `revoked_at` datetime(6) DEFAULT NULL COMMENT '吊销时间',
  PRIMARY KEY (`id`),
  KEY `idx_cred_channel` (`channel_code`, `cred_type`, `status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='通道密钥与证书';