-- 领域：24-代理商与服务商（代理商与服务商）
-- 库：chaipay    表数：14
-- 说明：服务商代进件、代理商拿分佣，是聚合支付能规模化的原因。分佣要能算到每一笔、能结算、能提现。

-- ----------------------------
-- agent  代理商  自然人代理或公司代理
-- ----------------------------
CREATE TABLE `agent` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `agent_no` varchar(40) NOT NULL COMMENT '代理号',
  `agent_name` varchar(80) NOT NULL COMMENT '名称',
  `agent_type` varchar(16) NOT NULL COMMENT '类型：INDIVIDUAL/COMPANY',
  `parent_no` varchar(40) DEFAULT NULL COMMENT '上级代理',
  `level_no` int NOT NULL COMMENT '层级',
  `status` varchar(16) NOT NULL COMMENT '状态：ACTIVE/FROZEN/CLOSED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_agent_agent_no` (`agent_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='代理商';

-- ----------------------------
-- agent_level  代理层级  每层的分佣比例
-- ----------------------------
CREATE TABLE `agent_level` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `level_no` int NOT NULL COMMENT '层级号',
  `level_name` varchar(40) NOT NULL COMMENT '层级名称',
  `commission_bps` int NOT NULL COMMENT '分佣比例（万分比）',
  `status` varchar(16) NOT NULL COMMENT '状态：ENABLED/DISABLED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_agent_level_level_no` (`level_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='代理层级';

-- ----------------------------
-- agent_rel  代理关系  树形结构，存路径便于查下级
-- ----------------------------
CREATE TABLE `agent_rel` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `agent_no` varchar(40) NOT NULL COMMENT '代理号',
  `parent_no` varchar(40) NOT NULL COMMENT '上级代理',
  `path` varchar(200) DEFAULT NULL COMMENT '层级路径',
  `depth` int NOT NULL COMMENT '深度',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_agent_rel_agent_no` (`agent_no`),
  KEY `idx_agent_rel_parent_no` (`parent_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='代理关系';

-- ----------------------------
-- agent_merchant_rel  代理商户关系  哪个代理发展的哪个商户
-- ----------------------------
CREATE TABLE `agent_merchant_rel` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `agent_no` varchar(40) NOT NULL COMMENT '代理号',
  `merchant_no` varchar(40) NOT NULL COMMENT '商户号',
  `bind_at` datetime(6) NOT NULL COMMENT '绑定时间',
  `status` varchar(16) NOT NULL COMMENT '状态：ACTIVE/RELEASED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_agent_merchant_rel_agent_no` (`agent_no`),
  KEY `idx_agent_merchant_rel_merchant_no` (`merchant_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='代理商户关系';

-- ----------------------------
-- agent_commission_rule  分佣规则  按产品、按比例、按结算周期
-- ----------------------------
CREATE TABLE `agent_commission_rule` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `rule_no` varchar(40) NOT NULL COMMENT '规则号',
  `agent_no` varchar(40) NOT NULL COMMENT '代理号',
  `product_code` varchar(24) NOT NULL COMMENT '产品',
  `commission_bps` int NOT NULL COMMENT '分佣比例（万分比）',
  `settle_cycle` varchar(16) NOT NULL COMMENT '结算周期：T1/WEEKLY/MONTHLY',
  `status` varchar(16) NOT NULL COMMENT '状态：ENABLED/DISABLED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_agent_commission_rule_rule_no` (`rule_no`),
  KEY `idx_agent_commission_rule_agent_no` (`agent_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='分佣规则';

-- ----------------------------
-- agent_commission  分佣流水  一笔交易产生一条分佣
-- ----------------------------
CREATE TABLE `agent_commission` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `commission_no` varchar(40) NOT NULL COMMENT '分佣号',
  `agent_no` varchar(40) NOT NULL COMMENT '代理号',
  `merchant_no` varchar(40) NOT NULL COMMENT '商户号',
  `biz_date` date NOT NULL COMMENT '业务日期',
  `base_minor` bigint NOT NULL COMMENT '计佣基数（分）',
  `commission_minor` bigint NOT NULL COMMENT '分佣金额（分）',
  `currency` varchar(3) NOT NULL COMMENT '币种',
  `status` varchar(16) NOT NULL COMMENT '状态：PENDING/SETTLED/CANCELLED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_agent_commission_commission_no` (`commission_no`),
  KEY `idx_agent_commission_agent_no` (`agent_no`),
  KEY `idx_agent_commission_merchant_no` (`merchant_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='分佣流水';

-- ----------------------------
-- agent_wallet  代理钱包  分佣先进钱包，再提现
-- ----------------------------
CREATE TABLE `agent_wallet` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `agent_no` varchar(40) NOT NULL COMMENT '代理号',
  `balance_minor` bigint NOT NULL COMMENT '余额（分）',
  `frozen_minor` bigint NOT NULL COMMENT '冻结（分）',
  `available_minor` bigint NOT NULL COMMENT '可用（分）',
  `updated_at` datetime(6) NOT NULL COMMENT '更新时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_agent_wallet_agent_no` (`agent_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='代理钱包';

-- ----------------------------
-- agent_wallet_txn  代理钱包流水  每笔变动带余额快照
-- ----------------------------
CREATE TABLE `agent_wallet_txn` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `txn_no` varchar(40) NOT NULL COMMENT '流水号',
  `agent_no` varchar(40) NOT NULL COMMENT '代理号',
  `biz_type` varchar(24) NOT NULL COMMENT '类型：COMMISSION/WITHDRAW/ADJUST',
  `amount_minor` bigint NOT NULL COMMENT '金额（分）',
  `balance_minor` bigint NOT NULL COMMENT '变动后余额（分）',
  `ref_no` varchar(60) DEFAULT NULL COMMENT '关联单号',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_agent_wallet_txn_txn_no` (`txn_no`),
  KEY `idx_agent_wallet_txn_agent_no` (`agent_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='代理钱包流水';

-- ----------------------------
-- agent_settle  代理结算单  按期把分佣结算给代理
-- ----------------------------
CREATE TABLE `agent_settle` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `settle_no` varchar(40) NOT NULL COMMENT '结算号',
  `agent_no` varchar(40) NOT NULL COMMENT '代理号',
  `period_start` date NOT NULL COMMENT '周期起',
  `period_end` date NOT NULL COMMENT '周期止',
  `amount_minor` bigint NOT NULL COMMENT '金额（分）',
  `status` varchar(16) NOT NULL COMMENT '状态：CALCULATED/PAID/FAILED',
  `paid_at` datetime(6) DEFAULT NULL COMMENT '支付时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_agent_settle_settle_no` (`settle_no`),
  KEY `idx_agent_settle_agent_no` (`agent_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='代理结算单';

-- ----------------------------
-- isv_app  服务商应用  服务商代开发的应用
-- ----------------------------
CREATE TABLE `isv_app` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `isv_app_id` varchar(40) NOT NULL COMMENT '服务商应用号',
  `isv_no` varchar(40) NOT NULL COMMENT '服务商号',
  `app_name` varchar(80) NOT NULL COMMENT '应用名称',
  `auth_mode` varchar(16) NOT NULL COMMENT '授权模式：FULL 全权/PER_ITEM 逐项',
  `status` varchar(16) NOT NULL COMMENT '状态：ACTIVE/DISABLED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_isv_app_isv_app_id` (`isv_app_id`),
  KEY `idx_isv_app_isv_no` (`isv_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='服务商应用';

-- ----------------------------
-- isv_auth  服务商授权  商户把哪些产品授权给服务商
-- ----------------------------
CREATE TABLE `isv_auth` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `auth_no` varchar(40) NOT NULL COMMENT '授权号',
  `isv_no` varchar(40) NOT NULL COMMENT '服务商号',
  `merchant_no` varchar(40) NOT NULL COMMENT '商户号',
  `scope` varchar(200) DEFAULT NULL COMMENT '授权范围',
  `status` varchar(16) NOT NULL COMMENT '状态：AUTHORIZED/REVOKED/EXPIRED',
  `expires_at` datetime(6) DEFAULT NULL COMMENT '到期时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_isv_auth_auth_no` (`auth_no`),
  KEY `idx_isv_auth_isv_no` (`isv_no`),
  KEY `idx_isv_auth_merchant_no` (`merchant_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='服务商授权';

-- ----------------------------
-- isv_merchant_rel  服务商商户关系  服务商名下商户
-- ----------------------------
CREATE TABLE `isv_merchant_rel` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `isv_no` varchar(40) NOT NULL COMMENT '服务商号',
  `merchant_no` varchar(40) NOT NULL COMMENT '商户号',
  `bind_at` datetime(6) NOT NULL COMMENT '绑定时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_isv_merchant_rel_isv_no` (`isv_no`),
  KEY `idx_isv_merchant_rel_merchant_no` (`merchant_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='服务商商户关系';

-- ----------------------------
-- isv_commission  服务商分佣  服务商协作费，按交易或按月结
-- ----------------------------
CREATE TABLE `isv_commission` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `commission_no` varchar(40) NOT NULL COMMENT '分佣号',
  `isv_no` varchar(40) NOT NULL COMMENT '服务商号',
  `merchant_no` varchar(40) NOT NULL COMMENT '商户号',
  `biz_date` date NOT NULL COMMENT '业务日期',
  `amount_minor` bigint NOT NULL COMMENT '金额（分）',
  `currency` varchar(3) NOT NULL COMMENT '币种',
  `status` varchar(16) NOT NULL COMMENT '状态：PENDING/SETTLED/CANCELLED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_isv_commission_commission_no` (`commission_no`),
  KEY `idx_isv_commission_isv_no` (`isv_no`),
  KEY `idx_isv_commission_merchant_no` (`merchant_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='服务商分佣';

-- ----------------------------
-- agent_apply  代理申请  代理入驻审核
-- ----------------------------
CREATE TABLE `agent_apply` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `apply_no` varchar(40) NOT NULL COMMENT '申请号',
  `agent_name` varchar(80) NOT NULL COMMENT '申请名称',
  `contact_name` varchar(40) NOT NULL COMMENT '联系人',
  `contact_mobile` varchar(32) NOT NULL COMMENT '联系电话',
  `status` varchar(16) NOT NULL COMMENT '状态：SUBMITTED/REVIEWING/APPROVED/REJECTED',
  `submitted_at` datetime(6) NOT NULL COMMENT '提交时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_agent_apply_apply_no` (`apply_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='代理申请';
