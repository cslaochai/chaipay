-- 领域：34-数据与报表（数据与报表）
-- 库：chaipay    表数：10
-- 说明：报表定义与实例、指标字典、日汇总与看板配置。财务和运营看的每个数字都要能追到来源。

-- ----------------------------
-- report_template  报表模板  报表的口径与参数
-- ----------------------------
CREATE TABLE `report_template` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `template_no` varchar(40) NOT NULL COMMENT '模板号',
  `template_name` varchar(80) NOT NULL COMMENT '模板名称',
  `category` varchar(24) NOT NULL COMMENT '分类：TRADE/SETTLE/FEE/RISK/COMPLIANCE',
  `data_source` varchar(120) NOT NULL COMMENT '数据来源',
  `status` varchar(16) NOT NULL COMMENT '状态：ENABLED/DISABLED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_report_template_template_no` (`template_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='报表模板';

-- ----------------------------
-- report_instance  报表实例  按参数生成的一次报表
-- ----------------------------
CREATE TABLE `report_instance` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `instance_no` varchar(40) NOT NULL COMMENT '实例号',
  `template_no` varchar(40) NOT NULL COMMENT '模板号',
  `params` varchar(500) DEFAULT NULL COMMENT '参数',
  `file_url` varchar(400) DEFAULT NULL COMMENT '文件地址',
  `status` varchar(16) NOT NULL COMMENT '状态：GENERATING/READY/FAILED',
  `generated_at` datetime(6) DEFAULT NULL COMMENT '生成时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_report_instance_instance_no` (`instance_no`),
  KEY `idx_report_instance_template_no` (`template_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='报表实例';

-- ----------------------------
-- report_snapshot  报表快照  关键报表的定版留存
-- ----------------------------
CREATE TABLE `report_snapshot` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `snapshot_no` varchar(40) NOT NULL COMMENT '快照号',
  `report_date` date NOT NULL COMMENT '报表日期',
  `report_code` varchar(40) NOT NULL COMMENT '报表编码',
  `content` longtext NOT NULL COMMENT '报表内容',
  `hash_value` varchar(64) NOT NULL COMMENT '内容摘要',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_report_snapshot_snapshot_no` (`snapshot_no`),
  KEY `idx_report_snapshot_report_date` (`report_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='报表快照';

-- ----------------------------
-- metric_def  指标定义  每个指标的唯一口径
-- ----------------------------
CREATE TABLE `metric_def` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `metric_code` varchar(40) NOT NULL COMMENT '指标编码',
  `metric_name` varchar(80) NOT NULL COMMENT '指标名称',
  `formula` varchar(500) NOT NULL COMMENT '计算公式',
  `unit` varchar(16) DEFAULT NULL COMMENT '单位',
  `owner` varchar(40) DEFAULT NULL COMMENT '口径负责人',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_metric_def_metric_code` (`metric_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='指标定义';

-- ----------------------------
-- metric_value  指标值  按日或按月落地的数值
-- ----------------------------
CREATE TABLE `metric_value` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `value_no` varchar(40) NOT NULL COMMENT '值号',
  `metric_code` varchar(40) NOT NULL COMMENT '指标编码',
  `scope` varchar(16) NOT NULL COMMENT '范围：GLOBAL/MERCHANT/CHANNEL',
  `scope_ref` varchar(40) NOT NULL COMMENT '范围取值',
  `biz_date` date NOT NULL COMMENT '日期',
  `value_num` decimal(18,6) NOT NULL COMMENT '数值',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_metric_value_value_no` (`value_no`),
  KEY `idx_metric_value_metric_code` (`metric_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='指标值';

-- ----------------------------
-- stat_trade_daily  交易日报  按日的笔数、金额、成功率
-- ----------------------------
CREATE TABLE `stat_trade_daily` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `stat_no` varchar(40) NOT NULL COMMENT '统计号',
  `biz_date` date NOT NULL COMMENT '日期',
  `currency` varchar(3) NOT NULL COMMENT '币种',
  `order_count` int NOT NULL COMMENT '笔数',
  `amount_minor` bigint NOT NULL COMMENT '金额（分）',
  `success_rate_bps` int NOT NULL COMMENT '成功率（万分比）',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_stat_trade_daily_stat_no` (`stat_no`),
  KEY `idx_stat_trade_daily_biz_date` (`biz_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='交易日报';

-- ----------------------------
-- stat_merchant_daily  商户日报  单商户的日经营数据
-- ----------------------------
CREATE TABLE `stat_merchant_daily` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `stat_no` varchar(40) NOT NULL COMMENT '统计号',
  `biz_date` date NOT NULL COMMENT '日期',
  `merchant_no` varchar(40) NOT NULL COMMENT '商户号',
  `order_count` int NOT NULL COMMENT '笔数',
  `gmv_minor` bigint NOT NULL COMMENT '交易额（分）',
  `fee_minor` bigint NOT NULL COMMENT '手续费（分）',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_stat_merchant_daily_stat_no` (`stat_no`),
  KEY `idx_stat_merchant_daily_biz_date` (`biz_date`),
  KEY `idx_stat_merchant_daily_merchant_no` (`merchant_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='商户日报';

-- ----------------------------
-- stat_channel_daily  通道日报  通道维度的质量与成本
-- ----------------------------
CREATE TABLE `stat_channel_daily` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `stat_no` varchar(40) NOT NULL COMMENT '统计号',
  `biz_date` date NOT NULL COMMENT '日期',
  `channel_code` varchar(40) NOT NULL COMMENT '通道编码',
  `success_rate_bps` int NOT NULL COMMENT '成功率（万分比）',
  `avg_cost_ms` int NOT NULL COMMENT '平均耗时（毫秒）',
  `cost_minor` bigint NOT NULL COMMENT '成本（分）',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_stat_channel_daily_stat_no` (`stat_no`),
  KEY `idx_stat_channel_daily_biz_date` (`biz_date`),
  KEY `idx_stat_channel_daily_channel_code` (`channel_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='通道日报';

-- ----------------------------
-- dashboard  看板  运营台首屏的配置
-- ----------------------------
CREATE TABLE `dashboard` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `dashboard_no` varchar(40) NOT NULL COMMENT '看板号',
  `dashboard_name` varchar(60) NOT NULL COMMENT '看板名称',
  `owner` varchar(40) DEFAULT NULL COMMENT '归属人',
  `scope` varchar(16) NOT NULL COMMENT '范围：GLOBAL/MERCHANT',
  `status` varchar(16) NOT NULL COMMENT '状态：ENABLED/DISABLED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_dashboard_dashboard_no` (`dashboard_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='看板';

-- ----------------------------
-- dashboard_widget  看板组件  看板上的每个卡片
-- ----------------------------
CREATE TABLE `dashboard_widget` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `widget_no` varchar(40) NOT NULL COMMENT '组件号',
  `dashboard_no` varchar(40) NOT NULL COMMENT '看板号',
  `widget_type` varchar(24) NOT NULL COMMENT '类型：NUMBER/LINE/BAR/TABLE',
  `metric_code` varchar(40) NOT NULL COMMENT '指标编码',
  `sort_no` int NOT NULL COMMENT '排序',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_dashboard_widget_widget_no` (`widget_no`),
  KEY `idx_dashboard_widget_dashboard_no` (`dashboard_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='看板组件';
