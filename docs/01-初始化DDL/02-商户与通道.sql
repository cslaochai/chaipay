-- 领域：02-商户与通道（商户·费率·通道）
-- 库：chaipay    表数：2
-- 说明：商户决定费率与结算币种，通道决定能不能走、走哪条；两侧都是路由的硬条件输入。

-- ----------------------------
-- merchant  商户  费率、结算币种、风险等级的来源
-- ----------------------------
CREATE TABLE `merchant` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `merchant_no` varchar(40) NOT NULL COMMENT '商户号',
  `name` varchar(80) NOT NULL COMMENT '商户名称',
  `country` varchar(2) NOT NULL COMMENT '商户所在国家',
  `settlement_currency` varchar(3) NOT NULL COMMENT '结算币种',
  `fee_rate_bps` int NOT NULL COMMENT '费率（万分比）',
  `fixed_fee_minor` bigint NOT NULL COMMENT '单笔固定费（分）',
  `mcc` varchar(4) DEFAULT NULL COMMENT '行业类别码 MCC',
  `risk_level` varchar(10) NOT NULL COMMENT '风险等级：LOW/NORMAL/HIGH',
  `status` varchar(12) NOT NULL COMMENT '状态：ACTIVE/FROZEN/CLOSED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_merchant_no` (`merchant_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='商户';

-- ----------------------------
-- channel  通道  内置通道与适配层的元数据，含熔断与可路由标记
-- ----------------------------
CREATE TABLE `channel` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `code` varchar(40) NOT NULL COMMENT '通道编码',
  `name` varchar(80) NOT NULL COMMENT '通道名称',
  `type` varchar(24) NOT NULL COMMENT '类型：CARD_ACQUIRER/LOCAL_WALLET/BANK_RAIL',
  `supported_countries` varchar(200) NOT NULL COMMENT '支持国家，逗号分隔，* 为全量',
  `supported_currencies` varchar(200) NOT NULL COMMENT '支持币种，逗号分隔',
  `cost_bps` int NOT NULL COMMENT '通道成本（万分比）',
  `auth_rate` double NOT NULL COMMENT '基准成功率',
  `priority` int NOT NULL COMMENT '路由优先级，数值越大越优先',
  `status` varchar(12) NOT NULL COMMENT '状态：ACTIVE/DOWN/MAINTENANCE',
  `circuit_open` bit(1) NOT NULL COMMENT '熔断标记，true 表示不参与路由',
  `routable` bit(1) DEFAULT NULL COMMENT '是否可路由，空值按 status 判断',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_channel_code` (`code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='支付通道';
