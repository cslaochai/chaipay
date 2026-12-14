-- ----------------------------
-- ChaiBank 卡收单通道：境内法人 / 境外法人两条
-- 收单方按 BIN 段路由，通道只决定走哪家法人；实际受理行仍由卡 BIN 解析
-- ----------------------------
DELETE FROM `channel` WHERE `code` IN ('CHAIBANK_CN', 'CHAIBANK_OS');

INSERT INTO `channel` (`id`, `code`, `name`, `type`, `supported_countries`, `supported_currencies`,
                       `cost_bps`, `auth_rate`, `priority`, `status`, `routable`, `circuit_open`, `created_at`)
VALUES
 (731000000000000001, 'CHAIBANK_CN', 'ChaiBank 境内卡收单', 'CARD_ACQUIRER', 'CN', 'CNY,USD',
  60, 0.985, 30, 'ACTIVE', b'1', b'0', NOW(6)),
 (731000000000000002, 'CHAIBANK_OS', 'ChaiBank 境外卡收单', 'CARD_ACQUIRER', 'US,GB,DE,FR,HK,JP,SG,AU,CA',
  'USD,EUR,GBP,HKD,JPY,SGD,AUD,CAD',
  165, 0.97, 25, 'ACTIVE', b'1', b'0', NOW(6));