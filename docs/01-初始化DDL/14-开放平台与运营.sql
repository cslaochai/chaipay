-- 领域：14-开放平台与运营支撑（应用·应用密钥·接口日志·账单文件·参数·审计）
-- 库：chaipay    表数：6
-- 说明：开放平台不只是「一个 appId + 一把私钥」。应用与密钥要分开、要能轮换；接口要有调用日志，
--       否则商户说「我没收到回调」时无从查证；账单要以文件形式交付；运营动作必须留审计。

-- ----------------------------
-- open_app  开放平台应用  一个商户可以有多个应用，每个应用单独授权产品与回调地址
-- ----------------------------
CREATE TABLE `open_app` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `app_id` varchar(40) NOT NULL COMMENT '应用ID（对外）',
  `merchant_no` varchar(40) NOT NULL COMMENT '所属商户号',
  `app_name` varchar(80) NOT NULL COMMENT '应用名称',
  `app_type` varchar(16) NOT NULL COMMENT '应用类型：MERCHANT 商户自建/PLATFORM 平台型/ISV 服务商代开发',
  `products` varchar(300) DEFAULT NULL COMMENT '开通的产品编码（逗号分隔）',
  `notify_url` varchar(300) DEFAULT NULL COMMENT '异步通知地址',
  `return_url` varchar(300) DEFAULT NULL COMMENT '同步跳转地址',
  `ip_whitelist` varchar(300) DEFAULT NULL COMMENT 'IP 白名单（逗号分隔）',
  `status` varchar(12) NOT NULL COMMENT '状态：ACTIVE/DISABLED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_open_app_id` (`app_id`),
  KEY `idx_open_app_merchant` (`merchant_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='开放平台应用';

-- ----------------------------
-- open_app_key  应用密钥  应用维度多套密钥并存，支持灰度轮换与吊销
-- ----------------------------
CREATE TABLE `open_app_key` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `app_id` varchar(40) NOT NULL COMMENT '应用ID',
  `key_type` varchar(24) NOT NULL COMMENT '密钥类型：RSA2_PUBLIC 商户公钥/PLATFORM_CERT 平台证书/SIGN_SECRET 签名密钥',
  `key_alias` varchar(64) NOT NULL COMMENT '密钥别名',
  `key_value` text DEFAULT NULL COMMENT '公钥或证书内容',
  `cert_serial` varchar(80) DEFAULT NULL COMMENT '证书序列号',
  `cert_expire_at` datetime(6) DEFAULT NULL COMMENT '到期时间',
  `status` varchar(12) NOT NULL COMMENT '状态：ACTIVE/ROTATING/REVOKED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  `revoked_at` datetime(6) DEFAULT NULL COMMENT '吊销时间',
  PRIMARY KEY (`id`),
  KEY `idx_app_key` (`app_id`, `key_type`, `status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='应用密钥与证书';

-- ----------------------------
-- api_call_log  接口调用日志  请求号串起整条链路，排障先看这张表
-- ----------------------------
CREATE TABLE `api_call_log` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `log_no` varchar(40) NOT NULL COMMENT '日志号',
  `app_id` varchar(40) DEFAULT NULL COMMENT '应用ID',
  `merchant_no` varchar(40) DEFAULT NULL COMMENT '商户号',
  `api_name` varchar(80) NOT NULL COMMENT '接口名，如 /openapi/chaipay/trade/precreate',
  `request_id` varchar(64) DEFAULT NULL COMMENT '请求号（幂等键或链路ID）',
  `http_status` int DEFAULT NULL COMMENT 'HTTP 状态码',
  `biz_code` varchar(24) DEFAULT NULL COMMENT '业务返回码',
  `cost_ms` int DEFAULT NULL COMMENT '耗时（毫秒）',
  `request_digest` varchar(500) DEFAULT NULL COMMENT '请求摘要（脱敏，不存原文）',
  `response_digest` varchar(500) DEFAULT NULL COMMENT '响应摘要',
  `client_ip` varchar(64) DEFAULT NULL COMMENT '客户端 IP',
  `called_at` datetime(6) NOT NULL COMMENT '调用时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_api_log_no` (`log_no`),
  KEY `idx_api_log_app` (`app_id`, `called_at`),
  KEY `idx_api_log_req` (`request_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='接口调用日志';

-- ----------------------------
-- bill_file  账单文件  交易账单/资金账单/结算账单/费用账单都以文件交付，过期清理
-- ----------------------------
CREATE TABLE `bill_file` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `file_no` varchar(40) NOT NULL COMMENT '文件号',
  `merchant_no` varchar(40) NOT NULL COMMENT '商户号',
  `bill_type` varchar(20) NOT NULL COMMENT '账单类型：TRADE 交易/FUND_FLOW 资金流/SETTLEMENT 结算/FEE 费用',
  `biz_date` date NOT NULL COMMENT '账单日期',
  `file_name` varchar(200) NOT NULL COMMENT '文件名',
  `file_url` varchar(400) DEFAULT NULL COMMENT '下载地址',
  `file_md5` varchar(64) DEFAULT NULL COMMENT '校验和',
  `record_count` int NOT NULL DEFAULT 0 COMMENT '记录条数',
  `status` varchar(12) NOT NULL COMMENT '状态：GENERATING/READY/FAILED',
  `expire_at` datetime(6) DEFAULT NULL COMMENT '下载地址过期时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_bill_file_no` (`file_no`),
  KEY `idx_bill_file_merchant` (`merchant_no`, `bill_type`, `biz_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='账单文件';

-- ----------------------------
-- sys_param  参数配置  费率开关、限额阈值、熔断阈值这类可热改的值，改完留痕
-- ----------------------------
CREATE TABLE `sys_param` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `param_key` varchar(80) NOT NULL COMMENT '参数键',
  `param_value` varchar(500) NOT NULL COMMENT '参数值',
  `value_type` varchar(12) NOT NULL COMMENT '值类型：STRING/NUMBER/BOOLEAN/JSON',
  `param_group` varchar(40) NOT NULL COMMENT '分组：RISK/CHANNEL/SETTLE/FX/OPEN',
  `description` varchar(200) DEFAULT NULL COMMENT '说明',
  `updated_by` varchar(40) DEFAULT NULL COMMENT '最近修改人',
  `updated_at` datetime(6) NOT NULL COMMENT '最近修改时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_param_key` (`param_key`),
  KEY `idx_param_group` (`param_group`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='系统参数';

-- ----------------------------
-- audit_log  操作审计  谁在什么时候改了费率、改了结算户、批了调账，全在这一张
-- ----------------------------
CREATE TABLE `audit_log` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `log_no` varchar(40) NOT NULL COMMENT '日志号',
  `operator` varchar(40) NOT NULL COMMENT '操作人',
  `operator_role` varchar(40) DEFAULT NULL COMMENT '角色',
  `module` varchar(40) NOT NULL COMMENT '模块：MERCHANT/RATE/PAYOUT/ADJUST/DISPUTE/RISK',
  `action` varchar(40) NOT NULL COMMENT '动作：CREATE/UPDATE/APPROVE/REJECT/DISABLE',
  `target_type` varchar(40) NOT NULL COMMENT '对象类型',
  `target_no` varchar(64) NOT NULL COMMENT '对象编号',
  `before_digest` varchar(500) DEFAULT NULL COMMENT '变更前摘要',
  `after_digest` varchar(500) DEFAULT NULL COMMENT '变更后摘要',
  `client_ip` varchar(64) DEFAULT NULL COMMENT '操作 IP',
  `result` varchar(12) NOT NULL COMMENT '结果：SUCCESS/FAILED',
  `created_at` datetime(6) NOT NULL COMMENT '操作时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_audit_log_no` (`log_no`),
  KEY `idx_audit_target` (`target_type`, `target_no`),
  KEY `idx_audit_time` (`created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='操作审计日志';