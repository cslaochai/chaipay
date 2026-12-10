-- 领域：32-开放平台（开放平台）
-- 库：chaipay    表数：12
-- 说明：回调要能重投、能查轨迹；应用要能配权限与配额；OAuth 与沙箱是接入方的第一道门。

-- ----------------------------
-- open_webhook_endpoint  回调地址  商户配置的接收地址与密钥
-- ----------------------------
CREATE TABLE `open_webhook_endpoint` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `endpoint_no` varchar(40) NOT NULL COMMENT '地址号',
  `app_id` varchar(40) NOT NULL COMMENT '应用号',
  `event_type` varchar(40) NOT NULL COMMENT '事件类型',
  `url` varchar(400) NOT NULL COMMENT '回调地址',
  `secret` varchar(80) NOT NULL COMMENT '签名密钥',
  `status` varchar(16) NOT NULL COMMENT '状态：ACTIVE/DISABLED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_open_webhook_endpoint_endpoint_no` (`endpoint_no`),
  KEY `idx_open_webhook_endpoint_app_id` (`app_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='回调地址';

-- ----------------------------
-- open_webhook_delivery  回调投递  每次投递的请求与响应
-- ----------------------------
CREATE TABLE `open_webhook_delivery` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `delivery_no` varchar(40) NOT NULL COMMENT '投递号',
  `endpoint_no` varchar(40) NOT NULL COMMENT '地址号',
  `event_id` varchar(60) NOT NULL COMMENT '事件号',
  `attempt_no` int NOT NULL COMMENT '第几次投递',
  `http_status` int DEFAULT NULL COMMENT 'HTTP 状态',
  `response_body` text DEFAULT NULL COMMENT '响应内容',
  `status` varchar(16) NOT NULL COMMENT '状态：SUCCESS/FAILED/RETRYING',
  `delivered_at` datetime(6) NOT NULL COMMENT '投递时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_open_webhook_delivery_delivery_no` (`delivery_no`),
  KEY `idx_open_webhook_delivery_endpoint_no` (`endpoint_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='回调投递';

-- ----------------------------
-- open_api_scope  接口权限点  一个接口一项权限
-- ----------------------------
CREATE TABLE `open_api_scope` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `scope_code` varchar(64) NOT NULL COMMENT '权限编码',
  `scope_name` varchar(80) NOT NULL COMMENT '权限名称',
  `api_path` varchar(200) NOT NULL COMMENT '接口路径',
  `http_method` varchar(8) NOT NULL COMMENT '方法',
  `risk_level` varchar(8) NOT NULL COMMENT '风险级别：HIGH/MID/LOW',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_open_api_scope_scope_code` (`scope_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='接口权限点';

-- ----------------------------
-- open_app_scope  应用权限  应用申请到的权限点
-- ----------------------------
CREATE TABLE `open_app_scope` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `app_id` varchar(40) NOT NULL COMMENT '应用号',
  `scope_code` varchar(64) NOT NULL COMMENT '权限编码',
  `granted_at` datetime(6) NOT NULL COMMENT '授予时间',
  `status` varchar(16) NOT NULL COMMENT '状态：GRANTED/REVOKED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_open_app_scope_app_id` (`app_id`),
  KEY `idx_open_app_scope_scope_code` (`scope_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='应用权限';

-- ----------------------------
-- open_api_quota  接口配额  每秒、每日调用上限
-- ----------------------------
CREATE TABLE `open_api_quota` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `quota_no` varchar(40) NOT NULL COMMENT '配额号',
  `app_id` varchar(40) NOT NULL COMMENT '应用号',
  `qps_limit` int NOT NULL COMMENT '每秒上限',
  `daily_limit` int NOT NULL COMMENT '每日上限',
  `status` varchar(16) NOT NULL COMMENT '状态：ENABLED/DISABLED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_open_api_quota_quota_no` (`quota_no`),
  KEY `idx_open_api_quota_app_id` (`app_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='接口配额';

-- ----------------------------
-- open_api_quota_usage  配额用量  按小时累计的调用量
-- ----------------------------
CREATE TABLE `open_api_quota_usage` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `usage_no` varchar(40) NOT NULL COMMENT '用量号',
  `app_id` varchar(40) NOT NULL COMMENT '应用号',
  `stat_hour` varchar(16) NOT NULL COMMENT '统计小时',
  `call_count` int NOT NULL COMMENT '调用次数',
  `blocked_count` int NOT NULL COMMENT '被限流次数',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_open_api_quota_usage_usage_no` (`usage_no`),
  KEY `idx_open_api_quota_usage_app_id` (`app_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='配额用量';

-- ----------------------------
-- open_oauth_client  OAuth 客户端  第三方代商户调用的授权方
-- ----------------------------
CREATE TABLE `open_oauth_client` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `client_no` varchar(40) NOT NULL COMMENT '客户端号',
  `client_name` varchar(80) NOT NULL COMMENT '客户端名称',
  `redirect_uri` varchar(400) NOT NULL COMMENT '回调地址',
  `scope` varchar(300) NOT NULL COMMENT '授权范围',
  `status` varchar(16) NOT NULL COMMENT '状态：ACTIVE/DISABLED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_open_oauth_client_client_no` (`client_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='OAuth 客户端';

-- ----------------------------
-- open_oauth_token  OAuth 令牌  授权码换来的访问令牌
-- ----------------------------
CREATE TABLE `open_oauth_token` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `token_no` varchar(40) NOT NULL COMMENT '令牌号',
  `client_no` varchar(40) NOT NULL COMMENT '客户端号',
  `merchant_no` varchar(40) NOT NULL COMMENT '商户号',
  `token_type` varchar(16) NOT NULL COMMENT '类型：ACCESS/REFRESH',
  `expire_at` datetime(6) NOT NULL COMMENT '过期时间',
  `status` varchar(16) NOT NULL COMMENT '状态：ACTIVE/REVOKED/EXPIRED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_open_oauth_token_token_no` (`token_no`),
  KEY `idx_open_oauth_token_client_no` (`client_no`),
  KEY `idx_open_oauth_token_merchant_no` (`merchant_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='OAuth 令牌';

-- ----------------------------
-- open_api_error_code  接口错误码  对外公布的错误码字典
-- ----------------------------
CREATE TABLE `open_api_error_code` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `code` varchar(32) NOT NULL COMMENT '错误码',
  `message` varchar(200) NOT NULL COMMENT '错误信息',
  `http_status` int NOT NULL COMMENT 'HTTP 状态',
  `solution` varchar(500) DEFAULT NULL COMMENT '建议处理',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_open_api_error_code_code` (`code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='接口错误码';

-- ----------------------------
-- open_sdk_version  SDK 版本  各语言 SDK 的发布记录
-- ----------------------------
CREATE TABLE `open_sdk_version` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `version_no` varchar(40) NOT NULL COMMENT '版本号',
  `language` varchar(16) NOT NULL COMMENT '语言：JAVA/PHP/NODE/PYTHON/GO',
  `version` varchar(16) NOT NULL COMMENT '版本',
  `download_url` varchar(400) DEFAULT NULL COMMENT '下载地址',
  `released_at` datetime(6) NOT NULL COMMENT '发布时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_open_sdk_version_version_no` (`version_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='SDK 版本';

-- ----------------------------
-- open_doc_version  文档版本  接口文档的变更记录
-- ----------------------------
CREATE TABLE `open_doc_version` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `doc_no` varchar(40) NOT NULL COMMENT '文档号',
  `doc_title` varchar(120) NOT NULL COMMENT '标题',
  `version` varchar(16) NOT NULL COMMENT '版本',
  `change_note` varchar(500) DEFAULT NULL COMMENT '变更说明',
  `published_at` datetime(6) DEFAULT NULL COMMENT '发布时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_open_doc_version_doc_no` (`doc_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='文档版本';

-- ----------------------------
-- open_sandbox_record  沙箱记录  接入方在沙箱里的调试留痕
-- ----------------------------
CREATE TABLE `open_sandbox_record` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `record_no` varchar(40) NOT NULL COMMENT '记录号',
  `app_id` varchar(40) NOT NULL COMMENT '应用号',
  `api_path` varchar(200) NOT NULL COMMENT '接口路径',
  `request_body` text DEFAULT NULL COMMENT '请求内容',
  `result` varchar(16) NOT NULL COMMENT '结果：OK/FAIL',
  `called_at` datetime(6) NOT NULL COMMENT '调用时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_open_sandbox_record_record_no` (`record_no`),
  KEY `idx_open_sandbox_record_app_id` (`app_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='沙箱记录';
