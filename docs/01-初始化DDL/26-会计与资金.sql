-- 领域：26-会计与资金（会计与资金）
-- 库：chaipay    表数：20
-- 说明：科目主数据、记账模板、凭证行、试算平衡、期间关账、资金头寸、银行账户与汇兑损益，构成一套能月结的账。

-- ----------------------------
-- account_subject  会计科目主数据  科目树，一二级分明
-- ----------------------------
CREATE TABLE `account_subject` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `subject_code` varchar(20) NOT NULL COMMENT '科目编码',
  `subject_name` varchar(120) NOT NULL COMMENT '科目名称',
  `parent_code` varchar(20) DEFAULT NULL COMMENT '上级科目',
  `subject_type` varchar(16) NOT NULL COMMENT '类型：ASSET/LIABILITY/EQUITY/REVENUE/EXPENSE',
  `level_no` int NOT NULL COMMENT '科目级次',
  `direction` varchar(8) NOT NULL COMMENT '余额方向：DEBIT/CREDIT',
  `status` varchar(16) NOT NULL COMMENT '状态：ENABLED/DISABLED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_account_subject_subject_code` (`subject_code`),
  KEY `idx_account_subject_subject_type` (`subject_type`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='会计科目主数据';

-- ----------------------------
-- subject_mapping  业务科目映射  业务类型到科目的翻译表
-- ----------------------------
CREATE TABLE `subject_mapping` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `mapping_no` varchar(40) NOT NULL COMMENT '映射号',
  `biz_type` varchar(24) NOT NULL COMMENT '业务类型',
  `subject_code` varchar(20) NOT NULL COMMENT '科目编码',
  `direction` varchar(8) NOT NULL COMMENT '方向：DEBIT/CREDIT',
  `priority` int NOT NULL COMMENT '优先级',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_subject_mapping_mapping_no` (`mapping_no`),
  KEY `idx_subject_mapping_biz_type` (`biz_type`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='业务科目映射';

-- ----------------------------
-- journal_template  记账模板  一类业务对应一组成对分录
-- ----------------------------
CREATE TABLE `journal_template` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `template_no` varchar(40) NOT NULL COMMENT '模板号',
  `template_name` varchar(80) NOT NULL COMMENT '模板名称',
  `biz_type` varchar(24) NOT NULL COMMENT '业务类型',
  `status` varchar(16) NOT NULL COMMENT '状态：ENABLED/DISABLED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_journal_template_template_no` (`template_no`),
  KEY `idx_journal_template_biz_type` (`biz_type`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='记账模板';

-- ----------------------------
-- journal_template_line  模板分录行  模板内的借贷行与金额表达式
-- ----------------------------
CREATE TABLE `journal_template_line` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `template_no` varchar(40) NOT NULL COMMENT '模板号',
  `line_no` int NOT NULL COMMENT '行号',
  `subject_code` varchar(20) NOT NULL COMMENT '科目',
  `direction` varchar(8) NOT NULL COMMENT '方向',
  `amount_expr` varchar(120) NOT NULL COMMENT '金额表达式',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_journal_template_line_template_no` (`template_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='模板分录行';

-- ----------------------------
-- voucher_line  凭证分录行  凭证下的明细行，与 ledger_entry 一一对应
-- ----------------------------
CREATE TABLE `voucher_line` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `voucher_no` varchar(40) NOT NULL COMMENT '凭证号',
  `line_no` int NOT NULL COMMENT '行号',
  `account_no` varchar(120) NOT NULL COMMENT '科目账号',
  `direction` varchar(8) NOT NULL COMMENT '方向：DEBIT/CREDIT',
  `amount_minor` bigint NOT NULL COMMENT '金额（分）',
  `currency` varchar(3) NOT NULL COMMENT '币种',
  `summary` varchar(200) DEFAULT NULL COMMENT '摘要',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_voucher_line_voucher_no` (`voucher_no`),
  KEY `idx_voucher_line_account_no` (`account_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='凭证分录行';

-- ----------------------------
-- trial_balance  试算平衡表  期间借贷合计与差额
-- ----------------------------
CREATE TABLE `trial_balance` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `tb_no` varchar(40) NOT NULL COMMENT '试算号',
  `period_code` varchar(10) NOT NULL COMMENT '会计期间',
  `currency` varchar(3) NOT NULL COMMENT '币种',
  `debit_minor` bigint NOT NULL COMMENT '借方合计（分）',
  `credit_minor` bigint NOT NULL COMMENT '贷方合计（分）',
  `diff_minor` bigint NOT NULL COMMENT '差额（分）',
  `status` varchar(16) NOT NULL COMMENT '状态：BALANCED/UNBALANCED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_trial_balance_tb_no` (`tb_no`),
  KEY `idx_trial_balance_period_code` (`period_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='试算平衡表';

-- ----------------------------
-- trial_balance_item  试算平衡明细  按科目的期初发生期末
-- ----------------------------
CREATE TABLE `trial_balance_item` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `tb_no` varchar(40) NOT NULL COMMENT '试算号',
  `subject_code` varchar(20) NOT NULL COMMENT '科目',
  `open_minor` bigint NOT NULL COMMENT '期初（分）',
  `debit_minor` bigint NOT NULL COMMENT '借方发生（分）',
  `credit_minor` bigint NOT NULL COMMENT '贷方发生（分）',
  `close_minor` bigint NOT NULL COMMENT '期末（分）',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_trial_balance_item_tb_no` (`tb_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='试算平衡明细';

-- ----------------------------
-- accounting_close_task  关账任务  月结的每个步骤都要能查
-- ----------------------------
CREATE TABLE `accounting_close_task` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `task_no` varchar(40) NOT NULL COMMENT '任务号',
  `period_code` varchar(10) NOT NULL COMMENT '会计期间',
  `step_name` varchar(60) NOT NULL COMMENT '步骤',
  `status` varchar(16) NOT NULL COMMENT '状态：PENDING/DONE/FAILED',
  `finished_at` datetime(6) DEFAULT NULL COMMENT '完成时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_accounting_close_task_task_no` (`task_no`),
  KEY `idx_accounting_close_task_period_code` (`period_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='关账任务';

-- ----------------------------
-- posting_error_log  记账异常日志  分录不平、科目缺失的现场
-- ----------------------------
CREATE TABLE `posting_error_log` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `log_no` varchar(40) NOT NULL COMMENT '日志号',
  `biz_type` varchar(24) NOT NULL COMMENT '业务类型',
  `ref_no` varchar(60) NOT NULL COMMENT '业务单号',
  `error_type` varchar(32) NOT NULL COMMENT '错误类型：UNBALANCED/NO_SUBJECT/DUPLICATE',
  `detail` varchar(500) DEFAULT NULL COMMENT '详情',
  `logged_at` datetime(6) NOT NULL COMMENT '记录时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_posting_error_log_log_no` (`log_no`),
  KEY `idx_posting_error_log_biz_type` (`biz_type`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='记账异常日志';

-- ----------------------------
-- fund_sub_account  资金子账户  一个银行户下按币种或用途拆子户
-- ----------------------------
CREATE TABLE `fund_sub_account` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `sub_no` varchar(40) NOT NULL COMMENT '子户号',
  `fund_account_no` varchar(40) NOT NULL COMMENT '资金账户号',
  `sub_type` varchar(24) NOT NULL COMMENT '类型：CURRENCY/PURPOSE/CHANNEL',
  `currency` varchar(3) NOT NULL COMMENT '币种',
  `balance_minor` bigint NOT NULL COMMENT '余额（分）',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_fund_sub_account_sub_no` (`sub_no`),
  KEY `idx_fund_sub_account_fund_account_no` (`fund_account_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='资金子账户';

-- ----------------------------
-- fund_position  资金头寸  每日各币种的可用与在途
-- ----------------------------
CREATE TABLE `fund_position` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `position_no` varchar(40) NOT NULL COMMENT '头寸号',
  `fund_account_no` varchar(40) NOT NULL COMMENT '资金账户号',
  `currency` varchar(3) NOT NULL COMMENT '币种',
  `position_date` date NOT NULL COMMENT '头寸日期',
  `book_minor` bigint NOT NULL COMMENT '账面（分）',
  `available_minor` bigint NOT NULL COMMENT '可用（分）',
  `in_transit_minor` bigint NOT NULL COMMENT '在途（分）',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_fund_position_position_no` (`position_no`),
  KEY `idx_fund_position_fund_account_no` (`fund_account_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='资金头寸';

-- ----------------------------
-- position_snapshot  头寸快照  全机构维度的日终头寸
-- ----------------------------
CREATE TABLE `position_snapshot` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `snapshot_no` varchar(40) NOT NULL COMMENT '快照号',
  `currency` varchar(3) NOT NULL COMMENT '币种',
  `position_date` date NOT NULL COMMENT '快照日期',
  `total_minor` bigint NOT NULL COMMENT '总额（分）',
  `available_minor` bigint NOT NULL COMMENT '可用（分）',
  `frozen_minor` bigint NOT NULL COMMENT '冻结（分）',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_position_snapshot_snapshot_no` (`snapshot_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='头寸快照';

-- ----------------------------
-- fund_freeze  资金冻结  银行侧或监管侧的资金冻结
-- ----------------------------
CREATE TABLE `fund_freeze` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `freeze_no` varchar(40) NOT NULL COMMENT '冻结号',
  `fund_account_no` varchar(40) NOT NULL COMMENT '资金账户号',
  `amount_minor` bigint NOT NULL COMMENT '金额（分）',
  `ref_no` varchar(60) NOT NULL COMMENT '关联单号',
  `status` varchar(16) NOT NULL COMMENT '状态：FROZEN/RELEASED',
  `frozen_at` datetime(6) NOT NULL COMMENT '冻结时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_fund_freeze_freeze_no` (`freeze_no`),
  KEY `idx_fund_freeze_fund_account_no` (`fund_account_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='资金冻结';

-- ----------------------------
-- bank  银行主数据  合作银行、SWIFT、国家
-- ----------------------------
CREATE TABLE `bank` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `bank_code` varchar(16) NOT NULL COMMENT '银行编码',
  `bank_name` varchar(120) NOT NULL COMMENT '银行名称',
  `country_code` varchar(2) NOT NULL COMMENT '国家',
  `swift_code` varchar(16) DEFAULT NULL COMMENT 'SWIFT 代码',
  `status` varchar(16) NOT NULL COMMENT '状态：ACTIVE/DISABLED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_bank_bank_code` (`bank_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='银行主数据';

-- ----------------------------
-- bank_branch  银行网点  清算行号与联行号
-- ----------------------------
CREATE TABLE `bank_branch` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `branch_code` varchar(32) NOT NULL COMMENT '网点编码',
  `bank_code` varchar(16) NOT NULL COMMENT '银行编码',
  `branch_name` varchar(120) NOT NULL COMMENT '网点名称',
  `city` varchar(60) DEFAULT NULL COMMENT '城市',
  `clearing_code` varchar(32) DEFAULT NULL COMMENT '联行号',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_bank_branch_branch_code` (`branch_code`),
  KEY `idx_bank_branch_bank_code` (`bank_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='银行网点';

-- ----------------------------
-- bank_account  我方银行账户  备付金户、营运户的对公开户信息
-- ----------------------------
CREATE TABLE `bank_account` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `bank_account_no` varchar(40) NOT NULL COMMENT '账户号',
  `fund_account_no` varchar(40) NOT NULL COMMENT '关联资金账户',
  `bank_code` varchar(16) NOT NULL COMMENT '银行编码',
  `branch_code` varchar(32) DEFAULT NULL COMMENT '网点编码',
  `account_name` varchar(120) NOT NULL COMMENT '户名',
  `currency` varchar(3) NOT NULL COMMENT '币种',
  `status` varchar(16) NOT NULL COMMENT '状态：ACTIVE/FROZEN/CLOSED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_bank_account_bank_account_no` (`bank_account_no`),
  KEY `idx_bank_account_fund_account_no` (`fund_account_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='我方银行账户';

-- ----------------------------
-- bank_recon_diff  银行账差异  账面与银行流水的日终差异
-- ----------------------------
CREATE TABLE `bank_recon_diff` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `diff_no` varchar(40) NOT NULL COMMENT '差异号',
  `bank_account_no` varchar(40) NOT NULL COMMENT '银行账户',
  `biz_date` date NOT NULL COMMENT '日期',
  `book_minor` bigint NOT NULL COMMENT '账面（分）',
  `statement_minor` bigint NOT NULL COMMENT '银行（分）',
  `diff_minor` bigint NOT NULL COMMENT '差异（分）',
  `status` varchar(16) NOT NULL COMMENT '状态：OPEN/RESOLVED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_bank_recon_diff_diff_no` (`diff_no`),
  KEY `idx_bank_recon_diff_bank_account_no` (`bank_account_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='银行账差异';

-- ----------------------------
-- fx_gain_loss  汇兑损益  锁汇与实际成交之间的差额
-- ----------------------------
CREATE TABLE `fx_gain_loss` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `gl_no` varchar(40) NOT NULL COMMENT '损益号',
  `biz_date` date NOT NULL COMMENT '业务日期',
  `currency` varchar(3) NOT NULL COMMENT '币种',
  `gain_minor` bigint NOT NULL COMMENT '收益（分）',
  `loss_minor` bigint NOT NULL COMMENT '损失（分）',
  `net_minor` bigint NOT NULL COMMENT '净额（分，可负）',
  `voucher_no` varchar(40) DEFAULT NULL COMMENT '凭证号',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_fx_gain_loss_gl_no` (`gl_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='汇兑损益';

-- ----------------------------
-- interest_accrual  备付金利息计提  备付金户按日计息
-- ----------------------------
CREATE TABLE `interest_accrual` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `accrual_no` varchar(40) NOT NULL COMMENT '计提号',
  `fund_account_no` varchar(40) NOT NULL COMMENT '资金账户',
  `currency` varchar(3) NOT NULL COMMENT '币种',
  `accrual_date` date NOT NULL COMMENT '计提日期',
  `principal_minor` bigint NOT NULL COMMENT '计息本金（分）',
  `rate_bps` int NOT NULL COMMENT '年利率（万分比）',
  `interest_minor` bigint NOT NULL COMMENT '利息（分）',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_interest_accrual_accrual_no` (`accrual_no`),
  KEY `idx_interest_accrual_fund_account_no` (`fund_account_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='备付金利息计提';

-- ----------------------------
-- cash_flow  资金流水台账  所有进出资金的统一视图
-- ----------------------------
CREATE TABLE `cash_flow` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `flow_no` varchar(40) NOT NULL COMMENT '流水号',
  `biz_date` date NOT NULL COMMENT '业务日期',
  `flow_type` varchar(24) NOT NULL COMMENT '类型：CHANNEL_IN/PAYOUT/FX/TRANSFER/FEE',
  `direction` varchar(8) NOT NULL COMMENT '方向：IN/OUT',
  `amount_minor` bigint NOT NULL COMMENT '金额（分）',
  `currency` varchar(3) NOT NULL COMMENT '币种',
  `ref_no` varchar(60) DEFAULT NULL COMMENT '关联单号',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_cash_flow_flow_no` (`flow_no`),
  KEY `idx_cash_flow_flow_type` (`flow_type`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='资金流水台账';
