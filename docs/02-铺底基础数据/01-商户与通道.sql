-- 铺底基础数据：通道 6 条
-- 库：chaipay    说明：商户数据已拆到 02-商户铺底.sql（1500 家，由 seed/merchants.csv 生成），这里只放通道。
-- 汇率报价运行时生成，账本科目由 LedgerAccounts.ensure 按需建户，都不属于铺底。
-- 主键固定写死小号，与雪花号不冲突；空库启动时 SeedData 也会铺一份等价数据，这份脚本用于手工初始化或把旧环境对齐。

USE `chaipay`;

INSERT INTO `channel` (`id`, `code`, `name`, `type`, `supported_countries`, `supported_currencies`, `cost_bps`, `auth_rate`, `priority`, `status`, `circuit_open`, `routable`, `created_at`) VALUES
(1, 'CH_US_CARD',    'US Card Acquiring',         'CARD_ACQUIRER', 'US,GB,DE,FR,HK',        'USD,EUR,GBP,HKD',              180, 0.94, 9,  'ACTIVE', b'0', b'1', '2026-12-04 11:28:38.905079'),
(2, 'CH_EU_CARD',    'EU Card Acquiring',         'CARD_ACQUIRER', 'DE,FR,ES,IT,NL',        'EUR,USD,GBP',                  150, 0.91, 8,  'ACTIVE', b'0', b'1', '2026-12-04 11:28:38.910264'),
(3, 'CH_SEA_WALLET', 'SEA Local Wallet',          'LOCAL_WALLET',  'TH,ID,MY,SG,PH',        'THB,IDR,MYR,SGD,PHP',           90, 0.96, 7,  'ACTIVE', b'0', b'1', '2026-12-04 11:28:38.911350'),
(4, 'CH_SEPA_RAIL',  'SEPA Bank Rail',            'BANK_RAIL',     'DE,FR,NL,ES',           'EUR,GBP',                       60, 0.98, 6,  'ACTIVE', b'0', b'1', '2026-12-04 11:28:38.912862'),
(5, 'CH_STRIPE',     'Stripe (adapter reserved)', 'CARD_ACQUIRER', '*',                     'USD,EUR,GBP',                  200, 0.93, 5,  'DOWN',   b'0', b'1', '2026-12-04 11:28:38.913947'),
(6, 'CH_CHAIPAY',    'chaipay Wallet',            'LOCAL_WALLET',  '*',                     'USD,CNY,EUR,GBP,HKD,SGD,JPY',  100, 0.99, 20, 'ACTIVE', b'0', b'0', '2026-12-04 11:28:38.930153');
