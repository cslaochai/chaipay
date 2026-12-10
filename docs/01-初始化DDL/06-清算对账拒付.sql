-- 领域：06-清算对账拒付（清算批次·批次明细·对账差异·拒付）
-- 库：chaipay    表数：4
-- 说明：清算是按渠道与币种出批次，对账是内部流水、渠道回单、清算批次三方比对，差错只标记不抹平。

-- ----------------------------
-- settlement_batch  清算批次  一个渠道一个币种一个日切一个批次，金额为扣除通道成本后的净额
-- ----------------------------
CREATE TABLE `settlement_batch` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `batch_no` varchar(50) NOT NULL COMMENT '批次号',
  `channel_code` varchar(40) NOT NULL COMMENT '通道编码',
  `channel_name` varchar(80) NOT NULL COMMENT '通道名称快照',
  `settle_date` date NOT NULL COMMENT '清算日期',
  `currency` varchar(3) NOT NULL COMMENT '清算币种',
  `item_count` int NOT NULL COMMENT '明细笔数',
  `gross_minor` bigint NOT NULL COMMENT '交易总额（分）',
  `channel_cost_minor` bigint NOT NULL COMMENT '通道成本合计（分）',
  `net_minor` bigint NOT NULL COMMENT '净额（分）',
  `status` varchar(12) NOT NULL COMMENT '状态：CREATED/PAID/FAILED',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_batch_no` (`batch_no`),
  KEY `idx_batch_date` (`settle_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='清算批次';

-- ----------------------------
-- settlement_item  批次明细  一笔成功的支付尝试只进一个批次
-- ----------------------------
CREATE TABLE `settlement_item` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `batch_no` varchar(50) NOT NULL COMMENT '批次号',
  `attempt_no` varchar(40) NOT NULL COMMENT '支付尝试号',
  `intent_no` varchar(40) NOT NULL COMMENT '支付意图号',
  `gross_minor` bigint NOT NULL COMMENT '交易金额（分）',
  `channel_cost_minor` bigint NOT NULL COMMENT '通道成本（分）',
  `net_minor` bigint NOT NULL COMMENT '净额（分）',
  PRIMARY KEY (`id`),
  KEY `idx_item_batch` (`batch_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='清算批次明细';

-- ----------------------------
-- recon_record  对账记录  内部金额、渠道金额、费用三项比对，差异写进 diff_minor 等人工处理
-- ----------------------------
CREATE TABLE `recon_record` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `recon_id` varchar(50) NOT NULL COMMENT '对账记录号',
  `recon_date` date NOT NULL COMMENT '对账日期',
  `channel_code` varchar(40) NOT NULL COMMENT '通道编码',
  `currency` varchar(3) NOT NULL COMMENT '币种',
  `intent_no` varchar(40) DEFAULT NULL COMMENT '支付意图号',
  `attempt_no` varchar(40) DEFAULT NULL COMMENT '支付尝试号',
  `channel_ref` varchar(64) DEFAULT NULL COMMENT '渠道流水号',
  `internal_amount_minor` bigint NOT NULL COMMENT '内部金额（分）',
  `channel_amount_minor` bigint NOT NULL COMMENT '渠道金额（分）',
  `internal_fee_minor` bigint NOT NULL COMMENT '内部费用（分）',
  `channel_fee_minor` bigint NOT NULL COMMENT '渠道费用（分）',
  `diff_minor` bigint NOT NULL COMMENT '金额差异（分）',
  `status` varchar(24) NOT NULL COMMENT '状态：MATCHED/AMOUNT_MISMATCH/FEE_MISMATCH/MISSING_INTERNAL/MISSING_IN_CHANNEL/RESOLVED',
  `remark` varchar(200) DEFAULT NULL COMMENT '差异说明',
  `resolved_at` datetime(6) DEFAULT NULL COMMENT '处理时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_recon_id` (`recon_id`),
  KEY `idx_recon_date` (`recon_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='对账记录';

-- ----------------------------
-- dispute  拒付  持卡人发起争议后走调单、举证、裁决，期限内没举证按败诉处理
-- ----------------------------
CREATE TABLE `dispute` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `dispute_no` varchar(40) NOT NULL COMMENT '拒付单号',
  `intent_no` varchar(40) NOT NULL COMMENT '原支付意图号',
  `merchant_no` varchar(40) NOT NULL COMMENT '商户号',
  `amount_minor` bigint NOT NULL COMMENT '争议金额（分）',
  `currency` varchar(3) NOT NULL COMMENT '币种',
  `reason_code` varchar(10) NOT NULL COMMENT '拒付原因码',
  `status` varchar(24) NOT NULL COMMENT '状态：CHARGEBACK_OPENED/EVIDENCE_SUBMITTED/WON/LOST/WARNING/ACCEPTED',
  `evidence_deadline` datetime(6) NOT NULL COMMENT '举证截止时间',
  `opened_at` datetime(6) NOT NULL COMMENT '发起时间',
  `resolved_at` datetime(6) DEFAULT NULL COMMENT '裁决时间',
  `note` varchar(300) DEFAULT NULL COMMENT '备注',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_dispute_no` (`dispute_no`),
  KEY `idx_dispute_intent` (`intent_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='拒付单';
