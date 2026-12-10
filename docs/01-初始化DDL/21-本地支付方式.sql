-- 领域：21-本地支付方式（本地支付方式）
-- 库：chaipay    表数：17
-- 说明：一个市场一套玩法。Pix、SEPA、ACH、Boleto、Konbini、UPI 各自有独立单据与退回机制，硬塞进卡收单模型会对不上账。

-- ----------------------------
-- apm_provider  本地支付渠道商  本地收单机构或钱包运营方
-- ----------------------------
CREATE TABLE `apm_provider` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `provider_code` varchar(32) NOT NULL COMMENT '渠道商编码',
  `provider_name` varchar(80) NOT NULL COMMENT '名称',
  `country_code` varchar(2) NOT NULL COMMENT '国家',
  `provider_type` varchar(16) NOT NULL COMMENT '类型：BANK/WALLET/PSP/SCHEME',
  `status` varchar(16) NOT NULL COMMENT '状态：ACTIVE/DISABLED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_apm_provider_provider_code` (`provider_code`),
  KEY `idx_apm_provider_country_code` (`country_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='本地支付渠道商';

-- ----------------------------
-- apm_method  本地支付方式字典  按渠道商维护可用方式与币种
-- ----------------------------
CREATE TABLE `apm_method` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `method_code` varchar(32) NOT NULL COMMENT '方式编码',
  `provider_code` varchar(32) NOT NULL COMMENT '渠道商',
  `method_name` varchar(60) NOT NULL COMMENT '方式名称',
  `method_type` varchar(24) NOT NULL COMMENT '类型：WALLET/A2A/DIRECT_DEBIT/CASH/BNPL',
  `currency` varchar(3) NOT NULL COMMENT '币种',
  `status` varchar(16) NOT NULL COMMENT '状态：ACTIVE/DISABLED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_apm_method_method_code` (`method_code`),
  KEY `idx_apm_method_provider_code` (`provider_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='本地支付方式字典';

-- ----------------------------
-- apm_country_rule  市场适用规则  同一国家多种方式并存时的优先顺序
-- ----------------------------
CREATE TABLE `apm_country_rule` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `country_code` varchar(2) NOT NULL COMMENT '国家',
  `method_code` varchar(32) NOT NULL COMMENT '方式编码',
  `priority` int NOT NULL COMMENT '优先级',
  `enabled` tinyint NOT NULL COMMENT '是否启用：1 是',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_apm_country_rule_country_code` (`country_code`),
  KEY `idx_apm_country_rule_method_code` (`method_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='市场适用规则';

-- ----------------------------
-- apm_redirect  跳转支付会话  跳银行 APP 或钱包授权的一次会话
-- ----------------------------
CREATE TABLE `apm_redirect` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `session_no` varchar(40) NOT NULL COMMENT '会话号',
  `attempt_no` varchar(40) NOT NULL COMMENT '支付尝试号',
  `method_code` varchar(32) NOT NULL COMMENT '支付方式',
  `redirect_url` varchar(400) DEFAULT NULL COMMENT '跳转地址',
  `expire_at` datetime(6) NOT NULL COMMENT '过期时间',
  `status` varchar(16) NOT NULL COMMENT '状态：CREATED/REDIRECTED/RETURNED/EXPIRED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_apm_redirect_session_no` (`session_no`),
  KEY `idx_apm_redirect_attempt_no` (`attempt_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='跳转支付会话';

-- ----------------------------
-- pix_charge  Pix 收款单  巴西即时转账，二维码与 txid 是核心
-- ----------------------------
CREATE TABLE `pix_charge` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `charge_no` varchar(40) NOT NULL COMMENT '收款单号',
  `attempt_no` varchar(40) NOT NULL COMMENT '支付尝试号',
  `txid` varchar(64) NOT NULL COMMENT 'Pix 交易标识',
  `qr_code` text DEFAULT NULL COMMENT '二维码内容',
  `amount_minor` bigint NOT NULL COMMENT '金额（分）',
  `expire_at` datetime(6) NOT NULL COMMENT '过期时间',
  `status` varchar(16) NOT NULL COMMENT '状态：ACTIVE/PAID/EXPIRED/REFUNDED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_pix_charge_charge_no` (`charge_no`),
  KEY `idx_pix_charge_attempt_no` (`attempt_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='Pix 收款单';

-- ----------------------------
-- pix_return  Pix 退回  付款人申诉或系统退回
-- ----------------------------
CREATE TABLE `pix_return` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `return_no` varchar(40) NOT NULL COMMENT '退回号',
  `charge_no` varchar(40) NOT NULL COMMENT '收款单号',
  `end_to_end_id` varchar(64) NOT NULL COMMENT '端到端标识',
  `amount_minor` bigint NOT NULL COMMENT '金额（分）',
  `reason` varchar(120) DEFAULT NULL COMMENT '退回原因',
  `returned_at` datetime(6) DEFAULT NULL COMMENT '退回时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_pix_return_return_no` (`return_no`),
  KEY `idx_pix_return_charge_no` (`charge_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='Pix 退回';

-- ----------------------------
-- sepa_mandate  SEPA 授权  欧元区直扣的授权书
-- ----------------------------
CREATE TABLE `sepa_mandate` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `mandate_no` varchar(40) NOT NULL COMMENT '授权号',
  `merchant_no` varchar(40) NOT NULL COMMENT '商户号',
  `debtor_iban_masked` varchar(40) NOT NULL COMMENT '付款人 IBAN（脱敏）',
  `umr` varchar(64) NOT NULL COMMENT '债权人标识',
  `signed_at` date NOT NULL COMMENT '签署日期',
  `status` varchar(16) NOT NULL COMMENT '状态：ACTIVE/CANCELLED/EXPIRED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_sepa_mandate_mandate_no` (`mandate_no`),
  KEY `idx_sepa_mandate_merchant_no` (`merchant_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='SEPA 授权';

-- ----------------------------
-- sepa_collection  SEPA 代收  按授权发起的批量代收
-- ----------------------------
CREATE TABLE `sepa_collection` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `collection_no` varchar(40) NOT NULL COMMENT '代收号',
  `mandate_no` varchar(40) NOT NULL COMMENT '授权号',
  `amount_minor` bigint NOT NULL COMMENT '金额（分）',
  `due_date` date NOT NULL COMMENT '到期日',
  `status` varchar(16) NOT NULL COMMENT '状态：PENDING/COLLECTED/RETURNED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_sepa_collection_collection_no` (`collection_no`),
  KEY `idx_sepa_collection_mandate_no` (`mandate_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='SEPA 代收';

-- ----------------------------
-- sepa_return  SEPA 退票  余额不足、授权撤销等退回
-- ----------------------------
CREATE TABLE `sepa_return` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `return_no` varchar(40) NOT NULL COMMENT '退票号',
  `collection_no` varchar(40) NOT NULL COMMENT '代收号',
  `return_code` varchar(16) NOT NULL COMMENT '退回码',
  `amount_minor` bigint NOT NULL COMMENT '金额（分）',
  `returned_at` datetime(6) DEFAULT NULL COMMENT '退回时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_sepa_return_return_no` (`return_no`),
  KEY `idx_sepa_return_collection_no` (`collection_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='SEPA 退票';

-- ----------------------------
-- ach_mandate  ACH 授权  美国直扣授权
-- ----------------------------
CREATE TABLE `ach_mandate` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `mandate_no` varchar(40) NOT NULL COMMENT '授权号',
  `merchant_no` varchar(40) NOT NULL COMMENT '商户号',
  `account_masked` varchar(40) NOT NULL COMMENT '账户（脱敏）',
  `routing_no` varchar(16) NOT NULL COMMENT '路由号',
  `status` varchar(16) NOT NULL COMMENT '状态：ACTIVE/CANCELLED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_ach_mandate_mandate_no` (`mandate_no`),
  KEY `idx_ach_mandate_merchant_no` (`merchant_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='ACH 授权';

-- ----------------------------
-- ach_batch  ACH 批次  按生效日打包提交的批次
-- ----------------------------
CREATE TABLE `ach_batch` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `batch_no` varchar(40) NOT NULL COMMENT '批次号',
  `company_id` varchar(32) NOT NULL COMMENT '公司标识',
  `effective_date` date NOT NULL COMMENT '生效日',
  `entry_count` int NOT NULL COMMENT '明细笔数',
  `total_minor` bigint NOT NULL COMMENT '合计（分）',
  `status` varchar(16) NOT NULL COMMENT '状态：CREATED/SUBMITTED/SETTLED/RETURNED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_ach_batch_batch_no` (`batch_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='ACH 批次';

-- ----------------------------
-- ach_entry  ACH 明细  批次内每一笔借贷
-- ----------------------------
CREATE TABLE `ach_entry` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `batch_no` varchar(40) NOT NULL COMMENT '批次号',
  `entry_no` varchar(32) NOT NULL COMMENT '明细序号',
  `amount_minor` bigint NOT NULL COMMENT '金额（分）',
  `direction` varchar(8) NOT NULL COMMENT '方向：CREDIT/DEBIT',
  `return_code` varchar(8) DEFAULT NULL COMMENT '退回码',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_ach_entry_batch_no` (`batch_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='ACH 明细';

-- ----------------------------
-- boleto_charge  Boleto 凭证  巴西现金凭证，条码线下付款
-- ----------------------------
CREATE TABLE `boleto_charge` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `charge_no` varchar(40) NOT NULL COMMENT '凭证号',
  `attempt_no` varchar(40) NOT NULL COMMENT '支付尝试号',
  `barcode` varchar(80) NOT NULL COMMENT '条码',
  `amount_minor` bigint NOT NULL COMMENT '金额（分）',
  `due_date` date NOT NULL COMMENT '到期日',
  `status` varchar(16) NOT NULL COMMENT '状态：ISSUED/PAID/EXPIRED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_boleto_charge_charge_no` (`charge_no`),
  KEY `idx_boleto_charge_attempt_no` (`attempt_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='Boleto 凭证';

-- ----------------------------
-- konbini_charge  Konbini 凭证  日本便利店付款码
-- ----------------------------
CREATE TABLE `konbini_charge` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `charge_no` varchar(40) NOT NULL COMMENT '凭证号',
  `attempt_no` varchar(40) NOT NULL COMMENT '支付尝试号',
  `payment_code` varchar(32) NOT NULL COMMENT '付款码',
  `amount_minor` bigint NOT NULL COMMENT '金额（分）',
  `expire_at` datetime(6) NOT NULL COMMENT '过期时间',
  `status` varchar(16) NOT NULL COMMENT '状态：ISSUED/PAID/EXPIRED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_konbini_charge_charge_no` (`charge_no`),
  KEY `idx_konbini_charge_attempt_no` (`attempt_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='Konbini 凭证';

-- ----------------------------
-- upi_collect  UPI 收款  印度 VPA 收款请求
-- ----------------------------
CREATE TABLE `upi_collect` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `collect_no` varchar(40) NOT NULL COMMENT '收款号',
  `attempt_no` varchar(40) NOT NULL COMMENT '支付尝试号',
  `vpa` varchar(80) NOT NULL COMMENT '付款人 VPA',
  `amount_minor` bigint NOT NULL COMMENT '金额（分）',
  `expire_at` datetime(6) NOT NULL COMMENT '过期时间',
  `status` varchar(16) NOT NULL COMMENT '状态：PENDING/SUCCESS/FAILED/EXPIRED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_upi_collect_collect_no` (`collect_no`),
  KEY `idx_upi_collect_attempt_no` (`attempt_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='UPI 收款';

-- ----------------------------
-- wallet_payment  钱包支付单  Alipay+/GrabPay 等钱包侧支付
-- ----------------------------
CREATE TABLE `wallet_payment` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `payment_no` varchar(40) NOT NULL COMMENT '支付单号',
  `attempt_no` varchar(40) NOT NULL COMMENT '支付尝试号',
  `wallet_code` varchar(32) NOT NULL COMMENT '钱包编码',
  `payer_id` varchar(64) NOT NULL COMMENT '钱包用户标识（脱敏）',
  `amount_minor` bigint NOT NULL COMMENT '金额（分）',
  `status` varchar(16) NOT NULL COMMENT '状态：INIT/AUTHORIZED/SUCCESS/FAILED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_wallet_payment_payment_no` (`payment_no`),
  KEY `idx_wallet_payment_attempt_no` (`attempt_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='钱包支付单';

-- ----------------------------
-- wallet_binding  钱包绑定  商户与钱包用户的一次绑定关系
-- ----------------------------
CREATE TABLE `wallet_binding` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `binding_no` varchar(40) NOT NULL COMMENT '绑定号',
  `merchant_no` varchar(40) NOT NULL COMMENT '商户号',
  `wallet_code` varchar(32) NOT NULL COMMENT '钱包编码',
  `payer_id` varchar(64) NOT NULL COMMENT '钱包用户标识',
  `status` varchar(16) NOT NULL COMMENT '状态：BOUND/UNBOUND',
  `bound_at` datetime(6) NOT NULL COMMENT '绑定时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_wallet_binding_binding_no` (`binding_no`),
  KEY `idx_wallet_binding_merchant_no` (`merchant_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='钱包绑定';
