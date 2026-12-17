-- =====================================================================
-- 40-渠道回调通知
-- 承接银行（ChaiBank）主动推给平台的事件：发卡行拒付、出款退回、清算文件就绪。
-- 平台不再只靠轮询收敛状态，这条表就是「对方来过什么」的原始凭证。
-- =====================================================================

CREATE TABLE IF NOT EXISTS `channel_notify_log` (
  `id`          BIGINT       NOT NULL                COMMENT '主键',
  `event_id`    VARCHAR(64)  NOT NULL                COMMENT '事件号，幂等键，重复推送直接丢弃',
  `event_type`  VARCHAR(64)  NOT NULL                COMMENT '事件类型，如 CHARGEBACK.RAISED',
  `biz_no`      VARCHAR(64)  DEFAULT NULL            COMMENT '业务单号，如拒付单号、出款单号',
  `source`      VARCHAR(32)  NOT NULL DEFAULT 'CHAIBANK' COMMENT '来源机构',
  `payload`     TEXT                                 COMMENT '原始报文，按此重放',
  `status`      VARCHAR(16)  NOT NULL DEFAULT 'RECEIVED' COMMENT 'RECEIVED/HANDLED/IGNORED/FAILED',
  `error_msg`   VARCHAR(500) DEFAULT NULL            COMMENT '失败原因',
  `created_at`  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '收到时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_event_id` (`event_id`),
  KEY `idx_biz_no` (`biz_no`),
  KEY `idx_created_at` (`created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='渠道入站回调流水';
