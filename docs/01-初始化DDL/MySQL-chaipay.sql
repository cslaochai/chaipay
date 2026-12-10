-- chaipay 运行库（MySQL 8）建表基线
-- 表名/列名一律小写，与 JPA 实体一致：MySQL on Linux 默认 lower_case_table_names=0，
-- 大写表名会与 Hibernate 生成的表并存，应用只认小写那张，DDL 就白建了。
-- 由线上库 SHOW CREATE TABLE 反向导出，改表结构请同步改这里。

CREATE DATABASE IF NOT EXISTS `chaipay` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
USE `chaipay`;

CREATE TABLE `chaipay_notify_task` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `attempt` int NOT NULL,
  `created_at` datetime(6) NOT NULL,
  `last_response` varchar(500) DEFAULT NULL,
  `next_retry_at` datetime(6) NOT NULL,
  `payload` longtext NOT NULL,
  `state` varchar(12) NOT NULL,
  `trade_no` varchar(64) NOT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_cp_task_state` (`state`,`next_retry_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `chaipay_trade` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `amount_minor` bigint NOT NULL,
  `app_id` varchar(32) NOT NULL,
  `applied` bit(1) DEFAULT NULL,
  `buyer_id` varchar(64) DEFAULT NULL,
  `created_at` datetime(6) NOT NULL,
  `currency` varchar(3) NOT NULL,
  `merchant_no` varchar(40) NOT NULL,
  `notify_url` varchar(300) DEFAULT NULL,
  `out_trade_no` varchar(64) NOT NULL,
  `paid_at` datetime(6) DEFAULT NULL,
  `qr_code` varchar(300) DEFAULT NULL,
  `refunded_amount_minor` bigint NOT NULL,
  `status` varchar(20) NOT NULL,
  `subject` varchar(128) NOT NULL,
  `trade_no` varchar(64) NOT NULL,
  `updated_at` datetime(6) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_cp_out_trade_no` (`out_trade_no`),
  UNIQUE KEY `uk_cp_trade_no` (`trade_no`),
  KEY `idx_cp_paid_at` (`paid_at`)
) ENGINE=InnoDB AUTO_INCREMENT=9 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `channel` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `auth_rate` double NOT NULL,
  `circuit_open` bit(1) NOT NULL,
  `code` varchar(40) NOT NULL,
  `cost_bps` int NOT NULL,
  `created_at` datetime(6) NOT NULL,
  `name` varchar(80) NOT NULL,
  `priority` int NOT NULL,
  `routable` bit(1) DEFAULT NULL,
  `status` varchar(12) NOT NULL,
  `supported_countries` varchar(200) NOT NULL,
  `supported_currencies` varchar(200) NOT NULL,
  `type` enum('BANK_RAIL','CARD_ACQUIRER','LOCAL_WALLET') NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UKnr3d9a9jwu4mrmdj9cl3accis` (`code`)
) ENGINE=InnoDB AUTO_INCREMENT=7 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `dispute` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `amount_minor` bigint NOT NULL,
  `currency` varchar(3) NOT NULL,
  `dispute_no` varchar(40) NOT NULL,
  `evidence_deadline` datetime(6) NOT NULL,
  `intent_no` varchar(40) NOT NULL,
  `merchant_no` varchar(40) NOT NULL,
  `note` varchar(300) DEFAULT NULL,
  `opened_at` datetime(6) NOT NULL,
  `reason_code` varchar(10) NOT NULL,
  `resolved_at` datetime(6) DEFAULT NULL,
  `status` enum('ACCEPTED','CHARGEBACK_OPENED','EVIDENCE_SUBMITTED','LOST','WARNING','WON') NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_dispute_no` (`dispute_no`),
  KEY `idx_dispute_intent` (`intent_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `fx_quote` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `base_currency` varchar(3) NOT NULL,
  `client_rate` decimal(18,6) NOT NULL,
  `created_at` datetime(6) NOT NULL,
  `expires_at` datetime(6) NOT NULL,
  `merchant_no` varchar(40) NOT NULL,
  `mid_rate` decimal(18,6) NOT NULL,
  `quote_currency` varchar(3) NOT NULL,
  `quote_no` varchar(40) NOT NULL,
  `spread_bps` int NOT NULL,
  `status` varchar(10) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK75jlafmr6cmgwt9le0wdytmdr` (`quote_no`),
  KEY `idx_fx_merchant` (`merchant_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `idempotency_record` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `created_at` datetime(6) NOT NULL,
  `expires_at` datetime(6) NOT NULL,
  `idem_key` varchar(80) NOT NULL,
  `merchant_no` varchar(40) NOT NULL,
  `request_hash` varchar(64) NOT NULL,
  `response_ref` varchar(80) DEFAULT NULL,
  `status` varchar(15) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_idem` (`merchant_no`,`idem_key`),
  KEY `idx_idem_expire` (`expires_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `ledger_account` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `account_no` varchar(120) NOT NULL,
  `created_at` datetime(6) NOT NULL,
  `currency` varchar(3) NOT NULL,
  `name` varchar(120) NOT NULL,
  `owner_ref` varchar(60) DEFAULT NULL,
  `type` enum('ASSET','EXPENSE','LIABILITY','REVENUE') NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_account_no` (`account_no`)
) ENGINE=InnoDB AUTO_INCREMENT=4 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `ledger_entry` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `account_no` varchar(120) NOT NULL,
  `amount_minor` bigint NOT NULL,
  `biz_type` enum('ACCOUNT_PAY','ACCOUNT_RECHARGE','ACCOUNT_WITHDRAW','CAPTURE','CHANNEL_SETTLEMENT','DISPUTE','FX_CONVERSION','MERCHANT_PAYOUT','REFUND') NOT NULL,
  `created_at` datetime(6) NOT NULL,
  `currency` varchar(3) NOT NULL,
  `direction` enum('CREDIT','DEBIT') NOT NULL,
  `entry_no` varchar(40) NOT NULL,
  `ref_no` varchar(60) NOT NULL,
  `txn_id` varchar(40) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_entry_no` (`entry_no`),
  KEY `idx_entry_txn` (`txn_id`),
  KEY `idx_entry_account` (`account_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `merchant` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `country` varchar(2) NOT NULL,
  `created_at` datetime(6) NOT NULL,
  `fee_rate_bps` int NOT NULL,
  `fixed_fee_minor` bigint NOT NULL,
  `mcc` varchar(4) DEFAULT NULL,
  `merchant_no` varchar(40) NOT NULL,
  `name` varchar(80) NOT NULL,
  `risk_level` varchar(10) NOT NULL,
  `settlement_currency` varchar(3) NOT NULL,
  `status` varchar(12) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UKi9mmraihlxpj3vk7agm5ya1ad` (`merchant_no`)
) ENGINE=InnoDB AUTO_INCREMENT=4 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `outbox_event` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `created_at` datetime(6) NOT NULL,
  `event_id` varchar(40) NOT NULL,
  `event_type` varchar(60) NOT NULL,
  `payload` tinytext NOT NULL,
  `ref_no` varchar(40) NOT NULL,
  `retry_count` int NOT NULL,
  `sent_at` datetime(6) DEFAULT NULL,
  `status` varchar(12) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_event_id` (`event_id`),
  KEY `idx_outbox_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `pay_account` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `account_no` varchar(40) NOT NULL,
  `available_minor` bigint NOT NULL,
  `created_at` datetime(6) NOT NULL,
  `currency` varchar(3) NOT NULL,
  `daily_limit_minor` bigint NOT NULL,
  `frozen_minor` bigint NOT NULL,
  `owner_id` varchar(64) NOT NULL,
  `owner_name` varchar(64) NOT NULL,
  `owner_type` varchar(16) NOT NULL,
  `single_limit_minor` bigint NOT NULL,
  `status` varchar(16) NOT NULL,
  `updated_at` datetime(6) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_pay_account_no` (`account_no`),
  KEY `idx_pay_account_owner` (`owner_type`,`owner_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `pay_account_txn` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `account_no` varchar(40) NOT NULL,
  `amount_minor` bigint NOT NULL,
  `available_after_minor` bigint NOT NULL,
  `biz_no` varchar(64) NOT NULL,
  `biz_type` varchar(24) NOT NULL,
  `created_at` datetime(6) NOT NULL,
  `direction` varchar(8) NOT NULL,
  `frozen_after_minor` bigint NOT NULL,
  `remark` varchar(120) DEFAULT NULL,
  `txn_no` varchar(40) NOT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_pay_txn_account` (`account_no`,`id`),
  KEY `idx_pay_txn_biz` (`biz_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `pay_recharge_order` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `account_no` varchar(40) NOT NULL,
  `amount_minor` bigint NOT NULL,
  `channel` varchar(16) NOT NULL,
  `channel_txn_no` varchar(64) DEFAULT NULL,
  `close_reason` varchar(120) DEFAULT NULL,
  `created_at` datetime(6) NOT NULL,
  `currency` varchar(3) NOT NULL,
  `expire_at` datetime(6) NOT NULL,
  `paid_at` datetime(6) DEFAULT NULL,
  `recharge_no` varchar(40) NOT NULL,
  `status` varchar(16) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_recharge_no` (`recharge_no`),
  KEY `idx_recharge_account` (`account_no`,`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `pay_withdraw_order` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `account_no` varchar(40) NOT NULL,
  `amount_minor` bigint NOT NULL,
  `arrive_date` date NOT NULL,
  `channel_txn_no` varchar(64) DEFAULT NULL,
  `created_at` datetime(6) NOT NULL,
  `currency` varchar(3) NOT NULL,
  `fail_reason` varchar(120) DEFAULT NULL,
  `fee_minor` bigint NOT NULL,
  `finished_at` datetime(6) DEFAULT NULL,
  `status` varchar(16) NOT NULL,
  `withdraw_no` varchar(40) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_withdraw_no` (`withdraw_no`),
  KEY `idx_withdraw_account` (`account_no`,`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `payment_attempt` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `amount_minor` bigint NOT NULL,
  `attempt_no` varchar(40) NOT NULL,
  `channel_code` varchar(40) NOT NULL,
  `channel_cost_minor` bigint NOT NULL,
  `channel_name` varchar(80) NOT NULL,
  `channel_ref` varchar(64) DEFAULT NULL,
  `created_at` datetime(6) NOT NULL,
  `currency` varchar(3) NOT NULL,
  `decline_code` varchar(40) DEFAULT NULL,
  `fee_minor` bigint NOT NULL,
  `finished_at` datetime(6) DEFAULT NULL,
  `intent_no` varchar(40) NOT NULL,
  `latency_ms` int NOT NULL,
  `message` varchar(200) DEFAULT NULL,
  `platform_fee_minor` bigint NOT NULL,
  `route_reason` varchar(500) DEFAULT NULL,
  `route_score` double NOT NULL,
  `settle_amount_minor` bigint NOT NULL,
  `settled` bit(1) NOT NULL,
  `settlement_batch_no` varchar(40) DEFAULT NULL,
  `status` enum('DECLINED','ERROR','PENDING_3DS','PENDING_PAY','SUCCEEDED','TIMEOUT_UNKNOWN') NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_attempt_no` (`attempt_no`),
  KEY `idx_attempt_intent` (`intent_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `payment_intent` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `amount_minor` bigint NOT NULL,
  `capture_mode` varchar(10) NOT NULL,
  `captured_at` datetime(6) DEFAULT NULL,
  `card_bin` varchar(8) DEFAULT NULL,
  `channel_code` varchar(40) DEFAULT NULL,
  `channel_cost_minor` bigint NOT NULL,
  `country` varchar(2) DEFAULT NULL,
  `created_at` datetime(6) NOT NULL,
  `currency` varchar(3) NOT NULL,
  `fail_reason` varchar(200) DEFAULT NULL,
  `fee_minor` bigint NOT NULL,
  `fx_quote_no` varchar(40) DEFAULT NULL,
  `fx_rate` decimal(18,6) DEFAULT NULL,
  `intent_no` varchar(40) NOT NULL,
  `merchant_name` varchar(80) NOT NULL,
  `merchant_no` varchar(40) NOT NULL,
  `order_no` varchar(80) NOT NULL,
  `payment_method` varchar(20) DEFAULT NULL,
  `platform_fee_minor` bigint NOT NULL,
  `refunded_amount_minor` bigint NOT NULL,
  `risk_decision` enum('PASS','REJECT','STEP_UP') DEFAULT NULL,
  `risk_reason` varchar(200) DEFAULT NULL,
  `settle_amount_minor` bigint NOT NULL,
  `settle_currency` varchar(3) NOT NULL,
  `status` enum('AUTHORIZED','AUTHORIZING','CANCELED','CAPTURED','CREATED','FAILED','PARTIALLY_REFUNDED','REFUNDED') NOT NULL,
  `updated_at` datetime(6) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_intent_no` (`intent_no`),
  KEY `idx_intent_merchant` (`merchant_no`),
  KEY `idx_intent_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `recon_record` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `attempt_no` varchar(40) DEFAULT NULL,
  `channel_amount_minor` bigint NOT NULL,
  `channel_code` varchar(40) NOT NULL,
  `channel_fee_minor` bigint NOT NULL,
  `channel_ref` varchar(64) DEFAULT NULL,
  `created_at` datetime(6) NOT NULL,
  `currency` varchar(3) NOT NULL,
  `diff_minor` bigint NOT NULL,
  `intent_no` varchar(40) DEFAULT NULL,
  `internal_amount_minor` bigint NOT NULL,
  `internal_fee_minor` bigint NOT NULL,
  `recon_date` date NOT NULL,
  `recon_id` varchar(50) NOT NULL,
  `remark` varchar(200) DEFAULT NULL,
  `resolved_at` datetime(6) DEFAULT NULL,
  `status` enum('AMOUNT_MISMATCH','FEE_MISMATCH','MATCHED','MISSING_INTERNAL','MISSING_IN_CHANNEL','RESOLVED') NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_recon_id` (`recon_id`),
  KEY `idx_recon_date` (`recon_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `refund` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `amount_minor` bigint NOT NULL,
  `channel_ref` varchar(64) DEFAULT NULL,
  `created_at` datetime(6) NOT NULL,
  `currency` varchar(3) NOT NULL,
  `fee_minor` bigint NOT NULL,
  `intent_no` varchar(40) NOT NULL,
  `merchant_no` varchar(40) NOT NULL,
  `reason` varchar(200) DEFAULT NULL,
  `refund_no` varchar(40) NOT NULL,
  `settle_amount_minor` bigint NOT NULL,
  `status` enum('CREATED','FAILED','SUCCEEDED') NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_refund_no` (`refund_no`),
  KEY `idx_refund_intent` (`intent_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `risk_event` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `created_at` datetime(6) NOT NULL,
  `decision` enum('PASS','REJECT','STEP_UP') NOT NULL,
  `intent_no` varchar(40) DEFAULT NULL,
  `merchant_no` varchar(40) NOT NULL,
  `reason` varchar(200) NOT NULL,
  `score` int NOT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `settlement_batch` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `batch_no` varchar(50) NOT NULL,
  `channel_code` varchar(40) NOT NULL,
  `channel_cost_minor` bigint NOT NULL,
  `channel_name` varchar(80) NOT NULL,
  `created_at` datetime(6) NOT NULL,
  `currency` varchar(3) NOT NULL,
  `gross_minor` bigint NOT NULL,
  `item_count` int NOT NULL,
  `net_minor` bigint NOT NULL,
  `settle_date` date NOT NULL,
  `status` enum('CREATED','FAILED','PAID') NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_batch_no` (`batch_no`),
  KEY `idx_batch_date` (`settle_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `settlement_item` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `attempt_no` varchar(40) NOT NULL,
  `batch_no` varchar(50) NOT NULL,
  `channel_cost_minor` bigint NOT NULL,
  `gross_minor` bigint NOT NULL,
  `intent_no` varchar(40) NOT NULL,
  `net_minor` bigint NOT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_item_batch` (`batch_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

