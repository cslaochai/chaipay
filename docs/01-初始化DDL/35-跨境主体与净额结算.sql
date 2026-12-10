-- 跨境主体与净额结算
-- 库：chaipay
-- 说明：跨境业务的三块骨架 —— 落地持牌主体、日终净额轧差、以及"钱到底以谁的名义收"。
-- 牌照本身不做实现，只在 licensed_entity 里登记；净额批由 SettlementService 按日生成，不手工插数。

USE `chaipay`;

-- ----------------------------
-- licensed_entity  持牌主体  跨境收单必须在当地有主体和牌照
-- ----------------------------
CREATE TABLE `licensed_entity` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `entity_no` varchar(40) NOT NULL COMMENT '主体号',
  `entity_name` varchar(120) NOT NULL COMMENT '主体名称',
  `country` varchar(2) NOT NULL COMMENT '注册地',
  `license_type` varchar(16) NOT NULL COMMENT '牌照类型：ACQUIRING/REMITTANCE/WALLET/EMI',
  `license_no` varchar(64) DEFAULT NULL COMMENT '牌照号（学习用占位）',
  `base_currency` varchar(3) NOT NULL COMMENT '本位币',
  `settle_account_no` varchar(64) DEFAULT NULL COMMENT '该主体在本地银行的备付金账户',
  `status` varchar(16) NOT NULL COMMENT '状态：ACTIVE/DISABLED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_licensed_entity_entity_no` (`entity_no`),
  KEY `idx_licensed_entity_country` (`country`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='持牌主体';

-- ----------------------------
-- netting_batch  日终净额轧差  同一主体同一币种，应收应付相抵，只对净额购汇或调拨
-- ----------------------------
CREATE TABLE `netting_batch` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `batch_no` varchar(40) NOT NULL COMMENT '轧差批号',
  `entity_no` varchar(40) NOT NULL COMMENT '持牌主体号',
  `netting_date` date NOT NULL COMMENT '轧差日期',
  `currency` varchar(3) NOT NULL COMMENT '币种',
  `receivable_minor` bigint NOT NULL COMMENT '应收合计（最小单位）',
  `payable_minor` bigint NOT NULL COMMENT '应付合计（最小单位）',
  `net_minor` bigint NOT NULL COMMENT '净额，正为收、负为付',
  `direction` varchar(8) NOT NULL COMMENT '方向：RECEIVE/PAY',
  `status` varchar(16) NOT NULL COMMENT '状态：PENDING/SETTLED/FAILED',
  `settled_at` datetime(6) DEFAULT NULL COMMENT '实际购汇或调拨时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_netting_batch_batch_no` (`batch_no`),
  KEY `idx_netting_batch_entity_date` (`entity_no`, `netting_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='日终净额轧差批';

-- ----------------------------
-- netting_item  轧差明细  每一笔应收/应付的来源
-- ----------------------------
CREATE TABLE `netting_item` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `batch_no` varchar(40) NOT NULL COMMENT '轧差批号',
  `source_type` varchar(24) NOT NULL COMMENT '来源：ACQUIRING/PAYOUT/REFUND/FEE/AGENT_COMMISSION',
  `source_no` varchar(64) NOT NULL COMMENT '来源单号',
  `currency` varchar(3) NOT NULL COMMENT '币种',
  `amount_minor` bigint NOT NULL COMMENT '金额（最小单位）',
  `direction` varchar(8) NOT NULL COMMENT '方向：RECEIVE/PAY',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_netting_item_batch_no` (`batch_no`),
  KEY `idx_netting_item_source_no` (`source_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='轧差明细';
