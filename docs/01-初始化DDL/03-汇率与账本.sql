-- 领域：03-汇率与账本（报价·锁汇·科目·分录·外盒事件）
-- 库：chaipay    表数：4
-- 说明：账本只追加不改写，余额由分录汇总；事件与业务同事务落 outbox，由轮询器投递。

-- ----------------------------
-- fx_quote  汇率报价  一笔交易的锁汇凭证，过期不再可用
-- ----------------------------
CREATE TABLE `fx_quote` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `quote_no` varchar(40) NOT NULL COMMENT '报价单号',
  `merchant_no` varchar(40) NOT NULL COMMENT '商户号',
  `base_currency` varchar(3) NOT NULL COMMENT '卖出币种',
  `quote_currency` varchar(3) NOT NULL COMMENT '买入币种',
  `mid_rate` decimal(18,6) NOT NULL COMMENT '中间价',
  `client_rate` decimal(18,6) NOT NULL COMMENT '对客价（含点差）',
  `spread_bps` int NOT NULL COMMENT '点差（万分比）',
  `status` varchar(10) NOT NULL COMMENT '状态：ACTIVE/USED/EXPIRED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  `expires_at` datetime(6) NOT NULL COMMENT '过期时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_fx_quote_no` (`quote_no`),
  KEY `idx_fx_merchant` (`merchant_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='汇率报价与锁汇';

-- ----------------------------
-- ledger_account  会计科目  按币种与业务维度建户，账号即业务口径
-- ----------------------------
CREATE TABLE `ledger_account` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `account_no` varchar(120) NOT NULL COMMENT '科目账号（业务唯一）',
  `name` varchar(120) NOT NULL COMMENT '科目名称',
  `type` varchar(16) NOT NULL COMMENT '科目类型：ASSET/LIABILITY/REVENUE/EXPENSE',
  `currency` varchar(3) NOT NULL COMMENT '科目币种',
  `owner_ref` varchar(60) DEFAULT NULL COMMENT '归属对象：商户号、通道编码或账户号',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_account_no` (`account_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='会计科目';

-- ----------------------------
-- ledger_entry  会计分录  双分录只追加，借贷由 direction 表示，同一 txn_id 合计为零
-- ----------------------------
CREATE TABLE `ledger_entry` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `entry_no` varchar(40) NOT NULL COMMENT '分录号',
  `txn_id` varchar(40) NOT NULL COMMENT '记账事务号，同一事务内借贷成对',
  `account_no` varchar(120) NOT NULL COMMENT '科目账号',
  `direction` varchar(8) NOT NULL COMMENT '方向：DEBIT 借 / CREDIT 贷',
  `amount_minor` bigint NOT NULL COMMENT '金额（分，始终为正）',
  `currency` varchar(3) NOT NULL COMMENT '币种',
  `biz_type` varchar(24) NOT NULL COMMENT '业务类型：CAPTURE/REFUND/DISPUTE/FX_CONVERSION/MERCHANT_PAYOUT/CHANNEL_SETTLEMENT/ACCOUNT_RECHARGE/ACCOUNT_WITHDRAW/ACCOUNT_PAY/RESERVE_HOLD/RESERVE_RELEASE',
  `ref_no` varchar(60) NOT NULL COMMENT '业务单号',
  `created_at` datetime(6) NOT NULL COMMENT '记账时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_entry_no` (`entry_no`),
  KEY `idx_entry_txn` (`txn_id`),
  KEY `idx_entry_account` (`account_no`),
  KEY `idx_entry_account_amount` (`account_no`, `direction`, `amount_minor`),
  KEY `idx_entry_currency_dir` (`currency`, `direction`, `amount_minor`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='会计分录';

-- ----------------------------
-- outbox_event  外盒事件  业务改动与事件同一本地事务落库，避免「库改了消息没发」
-- ----------------------------
CREATE TABLE `outbox_event` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `event_id` varchar(40) NOT NULL COMMENT '事件号',
  `event_type` varchar(60) NOT NULL COMMENT '事件类型',
  `ref_no` varchar(40) NOT NULL COMMENT '关联业务单号',
  `payload` longtext NOT NULL COMMENT '事件报文',
  `status` varchar(12) NOT NULL COMMENT '状态：NEW/SENT/FAILED',
  `retry_count` int NOT NULL COMMENT '已重投次数',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  `sent_at` datetime(6) DEFAULT NULL COMMENT '投递成功时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_event_id` (`event_id`),
  KEY `idx_outbox_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='外盒事件';
