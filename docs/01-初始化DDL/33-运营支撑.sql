-- 领域：33-运营支撑（运营支撑）
-- 库：chaipay    表数：22
-- 说明：权限、菜单、字典、任务、工单、公告与变更记录，运营台能跑起来的前提。

-- ----------------------------
-- sys_dict  字典  枚举的统一出处
-- ----------------------------
CREATE TABLE `sys_dict` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `dict_code` varchar(40) NOT NULL COMMENT '字典编码',
  `dict_name` varchar(80) NOT NULL COMMENT '字典名称',
  `status` varchar(16) NOT NULL COMMENT '状态：ENABLED/DISABLED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_sys_dict_dict_code` (`dict_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='字典';

-- ----------------------------
-- sys_dict_item  字典项  字典下的具体码值
-- ----------------------------
CREATE TABLE `sys_dict_item` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `dict_code` varchar(40) NOT NULL COMMENT '字典编码',
  `item_value` varchar(40) NOT NULL COMMENT '码值',
  `item_label` varchar(80) NOT NULL COMMENT '显示名',
  `sort_no` int NOT NULL COMMENT '排序',
  `status` varchar(16) NOT NULL COMMENT '状态：ENABLED/DISABLED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_sys_dict_item_dict_code` (`dict_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='字典项';

-- ----------------------------
-- sys_user  运营用户  后台账号
-- ----------------------------
CREATE TABLE `sys_user` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `username` varchar(40) NOT NULL COMMENT '登录名',
  `real_name` varchar(40) NOT NULL COMMENT '姓名',
  `password_hash` varchar(100) DEFAULT NULL COMMENT '口令散列（BCrypt）',
  `mobile` varchar(20) DEFAULT NULL COMMENT '手机号',
  `dept` varchar(60) DEFAULT NULL COMMENT '所属部门',
  `subject_type` varchar(16) NOT NULL DEFAULT 'PLATFORM' COMMENT '账号归属：PLATFORM 平台/MERCHANT 商户/AGENT 代理与服务商',
  `subject_no` varchar(40) DEFAULT NULL COMMENT '归属主体号：商户号 merchant_no / 代理号 agent_no，平台账号为空',
  `status` varchar(16) NOT NULL COMMENT '状态：ACTIVE/LOCKED/DISABLED',
  `last_login_at` datetime(6) DEFAULT NULL COMMENT '最近登录',
  `last_login_ip` varchar(64) DEFAULT NULL COMMENT '最近登录 IP',
  `login_count` int NOT NULL COMMENT '登录次数',
  `password_updated_at` datetime(6) DEFAULT NULL COMMENT '口令更新时间',
  `updated_at` datetime(6) DEFAULT NULL COMMENT '更新时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_sys_user_username` (`username`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='运营用户';

-- ----------------------------
-- sys_role  角色  岗位到权限的桥梁
-- ----------------------------
CREATE TABLE `sys_role` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `role_code` varchar(40) NOT NULL COMMENT '角色编码',
  `role_name` varchar(60) NOT NULL COMMENT '角色名称',
  `role_type` varchar(16) NOT NULL COMMENT '类型：PLATFORM/MERCHANT/AGENT',
  `status` varchar(16) NOT NULL COMMENT '状态：ENABLED/DISABLED',
  `remark` varchar(200) DEFAULT NULL COMMENT '备注',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_sys_role_role_code` (`role_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='角色';

-- ----------------------------
-- sys_user_role  用户角色  多对多
-- ----------------------------
CREATE TABLE `sys_user_role` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `user_id` bigint NOT NULL COMMENT '用户 ID',
  `role_code` varchar(40) NOT NULL COMMENT '角色编码',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_sys_user_role_user_id` (`user_id`),
  KEY `idx_sys_user_role_role_code` (`role_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='用户角色';

-- ----------------------------
-- sys_permission  权限点  功能按钮与接口
-- ----------------------------
CREATE TABLE `sys_permission` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `perm_code` varchar(64) NOT NULL COMMENT '权限编码',
  `perm_name` varchar(80) NOT NULL COMMENT '权限名称',
  `perm_type` varchar(16) NOT NULL COMMENT '类型：MENU/BUTTON/API',
  `parent_code` varchar(64) DEFAULT NULL COMMENT '上级权限',
  `sort_no` int NOT NULL COMMENT '排序',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_sys_permission_perm_code` (`perm_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='权限点';

-- ----------------------------
-- sys_role_permission  角色权限  角色授予的权限点
-- ----------------------------
CREATE TABLE `sys_role_permission` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `role_code` varchar(40) NOT NULL COMMENT '角色编码',
  `perm_code` varchar(64) NOT NULL COMMENT '权限编码',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_sys_role_permission_role_code` (`role_code`),
  KEY `idx_sys_role_permission_perm_code` (`perm_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='角色权限';

-- ----------------------------
-- sys_menu  菜单  前端路由与图标
-- ----------------------------
CREATE TABLE `sys_menu` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `menu_code` varchar(40) NOT NULL COMMENT '菜单编码',
  `menu_name` varchar(60) NOT NULL COMMENT '菜单名称',
  `path` varchar(200) NOT NULL COMMENT '路由路径',
  `parent_code` varchar(40) DEFAULT NULL COMMENT '上级菜单',
  `icon` varchar(40) DEFAULT NULL COMMENT '图标',
  `perm_code` varchar(64) DEFAULT NULL COMMENT '权限编码',
  `sort_no` int NOT NULL COMMENT '排序',
  `visible` tinyint NOT NULL COMMENT '是否显示：1 显示',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_sys_menu_menu_code` (`menu_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='菜单';

-- ----------------------------
-- sys_login_log  登录日志  谁在什么时候从哪里登录
-- ----------------------------
CREATE TABLE `sys_login_log` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `log_no` varchar(40) NOT NULL COMMENT '日志号',
  `username` varchar(40) NOT NULL COMMENT '登录名',
  `ip` varchar(64) DEFAULT NULL COMMENT 'IP',
  `user_agent` varchar(200) DEFAULT NULL COMMENT '浏览器 UA',
  `result` varchar(16) NOT NULL COMMENT '结果：SUCCESS/FAIL',
  `message` varchar(200) DEFAULT NULL COMMENT '结果说明',
  `logged_at` datetime(6) NOT NULL COMMENT '登录时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_sys_login_log_log_no` (`log_no`),
  KEY `idx_sys_login_log_username` (`username`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='登录日志';

-- ----------------------------
-- sys_operation_log  操作日志  关键写操作的变更前后
-- ----------------------------
CREATE TABLE `sys_operation_log` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `log_no` varchar(40) NOT NULL COMMENT '日志号',
  `username` varchar(40) NOT NULL COMMENT '操作人',
  `module` varchar(40) NOT NULL COMMENT '模块',
  `action` varchar(24) NOT NULL COMMENT '动作：CREATE/UPDATE/DELETE/EXPORT',
  `target_no` varchar(60) DEFAULT NULL COMMENT '对象单号',
  `before_json` text DEFAULT NULL COMMENT '变更前',
  `after_json` text DEFAULT NULL COMMENT '变更后',
  `operated_at` datetime(6) NOT NULL COMMENT '操作时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_sys_operation_log_log_no` (`log_no`),
  KEY `idx_sys_operation_log_username` (`username`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='操作日志';

-- ----------------------------
-- sys_notice  站内通知  发给运营或商户的消息
-- ----------------------------
CREATE TABLE `sys_notice` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `notice_no` varchar(40) NOT NULL COMMENT '通知号',
  `title` varchar(120) NOT NULL COMMENT '标题',
  `content` varchar(1000) NOT NULL COMMENT '内容',
  `receiver` varchar(40) DEFAULT NULL COMMENT '接收人',
  `read_flag` tinyint NOT NULL COMMENT '是否已读：1 已读',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_sys_notice_notice_no` (`notice_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='站内通知';

-- ----------------------------
-- sys_attachment  附件  各类单据上的上传文件
-- ----------------------------
CREATE TABLE `sys_attachment` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `attach_no` varchar(40) NOT NULL COMMENT '附件号',
  `biz_type` varchar(24) NOT NULL COMMENT '业务类型',
  `biz_no` varchar(60) NOT NULL COMMENT '业务单号',
  `file_name` varchar(200) NOT NULL COMMENT '文件名',
  `file_url` varchar(400) NOT NULL COMMENT '文件地址',
  `file_size` bigint NOT NULL COMMENT '文件大小（字节）',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_sys_attachment_attach_no` (`attach_no`),
  KEY `idx_sys_attachment_biz_type` (`biz_type`),
  KEY `idx_sys_attachment_biz_no` (`biz_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='附件';

-- ----------------------------
-- sys_job  定时任务  跑批任务的注册表
-- ----------------------------
CREATE TABLE `sys_job` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `job_code` varchar(40) NOT NULL COMMENT '任务编码',
  `job_name` varchar(80) NOT NULL COMMENT '任务名称',
  `cron_expr` varchar(60) NOT NULL COMMENT '调度表达式',
  `handler` varchar(120) NOT NULL COMMENT '执行类',
  `status` varchar(16) NOT NULL COMMENT '状态：RUNNING/PAUSED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_sys_job_job_code` (`job_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='定时任务';

-- ----------------------------
-- sys_job_log  任务执行日志  每次触发的耗时与结果
-- ----------------------------
CREATE TABLE `sys_job_log` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `log_no` varchar(40) NOT NULL COMMENT '日志号',
  `job_code` varchar(40) NOT NULL COMMENT '任务编码',
  `start_at` datetime(6) NOT NULL COMMENT '开始时间',
  `end_at` datetime(6) DEFAULT NULL COMMENT '结束时间',
  `result` varchar(16) NOT NULL COMMENT '结果：OK/FAIL',
  `message` varchar(500) DEFAULT NULL COMMENT '信息',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_sys_job_log_log_no` (`log_no`),
  KEY `idx_sys_job_log_job_code` (`job_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='任务执行日志';

-- ----------------------------
-- sys_sequence  号段  按业务生成连续单号
-- ----------------------------
CREATE TABLE `sys_sequence` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `seq_code` varchar(40) NOT NULL COMMENT '号段编码',
  `prefix` varchar(16) NOT NULL COMMENT '前缀',
  `current_value` bigint NOT NULL COMMENT '当前值',
  `step_value` int NOT NULL COMMENT '步长',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_sys_sequence_seq_code` (`seq_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='号段';

-- ----------------------------
-- ops_alert  运维告警  通道成功率、超时、堆积
-- ----------------------------
CREATE TABLE `ops_alert` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `alert_no` varchar(40) NOT NULL COMMENT '告警号',
  `alert_type` varchar(24) NOT NULL COMMENT '类型：CHANNEL/SYSTEM/QUEUE/BIZ',
  `level` varchar(8) NOT NULL COMMENT '级别：P1/P2/P3',
  `content` varchar(500) NOT NULL COMMENT '内容',
  `status` varchar(16) NOT NULL COMMENT '状态：OPEN/ACK/CLOSED',
  `alerted_at` datetime(6) NOT NULL COMMENT '触发时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_ops_alert_alert_no` (`alert_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='运维告警';

-- ----------------------------
-- ops_alert_ack  告警处置  认领与关闭的过程
-- ----------------------------
CREATE TABLE `ops_alert_ack` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `ack_no` varchar(40) NOT NULL COMMENT '处置号',
  `alert_no` varchar(40) NOT NULL COMMENT '告警号',
  `operator` varchar(40) NOT NULL COMMENT '处理人',
  `action` varchar(24) NOT NULL COMMENT '动作：ACK/TRANSFER/CLOSE',
  `remark` varchar(300) DEFAULT NULL COMMENT '备注',
  `acted_at` datetime(6) NOT NULL COMMENT '处理时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_ops_alert_ack_ack_no` (`ack_no`),
  KEY `idx_ops_alert_ack_alert_no` (`alert_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='告警处置';

-- ----------------------------
-- ops_change_record  变更记录  上线、配置、脚本的执行档案
-- ----------------------------
CREATE TABLE `ops_change_record` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `change_no` varchar(40) NOT NULL COMMENT '变更号',
  `change_type` varchar(24) NOT NULL COMMENT '类型：RELEASE/CONFIG/DDL/DATA_FIX',
  `title` varchar(120) NOT NULL COMMENT '标题',
  `content` varchar(1000) DEFAULT NULL COMMENT '内容',
  `status` varchar(16) NOT NULL COMMENT '状态：PLANNED/DONE/ROLLED_BACK',
  `executed_at` datetime(6) DEFAULT NULL COMMENT '执行时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_ops_change_record_change_no` (`change_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='变更记录';

-- ----------------------------
-- support_ticket  工单  商户或运营提的问题单
-- ----------------------------
CREATE TABLE `support_ticket` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `ticket_no` varchar(40) NOT NULL COMMENT '工单号',
  `merchant_no` varchar(40) DEFAULT NULL COMMENT '商户号',
  `category` varchar(24) NOT NULL COMMENT '分类：SETTLE/TRADE/TECH/COMPLIANCE',
  `title` varchar(120) NOT NULL COMMENT '标题',
  `priority` varchar(8) NOT NULL COMMENT '优先级：P1/P2/P3',
  `status` varchar(16) NOT NULL COMMENT '状态：OPEN/PROCESSING/RESOLVED/CLOSED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_support_ticket_ticket_no` (`ticket_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='工单';

-- ----------------------------
-- ticket_message  工单消息  工单内的往复沟通
-- ----------------------------
CREATE TABLE `ticket_message` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `message_no` varchar(40) NOT NULL COMMENT '消息号',
  `ticket_no` varchar(40) NOT NULL COMMENT '工单号',
  `sender` varchar(40) NOT NULL COMMENT '发送人',
  `content` varchar(1000) NOT NULL COMMENT '内容',
  `sent_at` datetime(6) NOT NULL COMMENT '发送时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_ticket_message_message_no` (`message_no`),
  KEY `idx_ticket_message_ticket_no` (`ticket_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='工单消息';

-- ----------------------------
-- ticket_sla  工单时效  不同优先级的响应与解决时限
-- ----------------------------
CREATE TABLE `ticket_sla` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `sla_no` varchar(40) NOT NULL COMMENT '时效号',
  `priority` varchar(8) NOT NULL COMMENT '优先级',
  `response_min` int NOT NULL COMMENT '响应时限（分钟）',
  `resolve_min` int NOT NULL COMMENT '解决时限（分钟）',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_ticket_sla_sla_no` (`sla_no`),
  KEY `idx_ticket_sla_priority` (`priority`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='工单时效';

-- ----------------------------
-- platform_announcement  平台公告  对商户的统一公告
-- ----------------------------
CREATE TABLE `platform_announcement` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `announce_no` varchar(40) NOT NULL COMMENT '公告号',
  `title` varchar(120) NOT NULL COMMENT '标题',
  `content` longtext NOT NULL COMMENT '正文',
  `scope` varchar(16) NOT NULL COMMENT '范围：ALL/MERCHANT/AGENT',
  `status` varchar(16) NOT NULL COMMENT '状态：DRAFT/PUBLISHED/EXPIRED',
  `published_at` datetime(6) DEFAULT NULL COMMENT '发布时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_platform_announcement_announce_no` (`announce_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='平台公告';
