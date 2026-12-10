-- 铺底基础数据：持牌主体、跨境走廊、走廊规则
-- 库：chaipay    说明：走廊 = 买家国 → 商户国。每个商户国一条主走廊，规则按通道成本排优先级。
-- 主体只登记不实现牌照；走廊规则供 RouterService 后续按走廊选路，目前路由仍走币种+国家过滤。
-- 主键固定写死小号，与雪花号不冲突。

USE `chaipay`;

-- ----------------------------
-- 持牌主体 12 个：跨境收单必须在当地有主体
-- ----------------------------
INSERT INTO `licensed_entity` (`id`, `entity_no`, `entity_name`, `country`, `license_type`, `license_no`, `base_currency`, `settle_account_no`, `status`, `created_at`) VALUES
(1, 'ENT_CN', '潮付（上海）支付科技有限公司', 'CN', 'ACQUIRING', 'Z2016031000011', 'CNY', 'SACC-CN-001', 'ACTIVE', '2026-12-10 10:00:00'),
(2, 'ENT_HK', 'ChaiPay Hong Kong Limited', 'HK', 'ACQUIRING', 'HK-MSO-190021', 'HKD', 'SACC-HK-001', 'ACTIVE', '2026-12-10 10:00:00'),
(3, 'ENT_SG', 'ChaiPay Singapore Pte. Ltd.', 'SG', 'ACQUIRING', 'SG-MAS-MCPS-2021008', 'SGD', 'SACC-SG-001', 'ACTIVE', '2026-12-10 10:00:00'),
(4, 'ENT_US', 'ChaiPay US Inc.', 'US', 'ACQUIRING', 'US-MTL-3100001234567', 'USD', 'SACC-US-001', 'ACTIVE', '2026-12-10 10:00:00'),
(5, 'ENT_GB', 'ChaiPay UK Ltd.', 'GB', 'ACQUIRING', 'GB-FCA-EMI-774521', 'GBP', 'SACC-GB-001', 'ACTIVE', '2026-12-10 10:00:00'),
(6, 'ENT_EU', 'ChaiPay Europe B.V.', 'NL', 'EMI', 'NL-DNB-EMI-2020047', 'EUR', 'SACC-NL-001', 'ACTIVE', '2026-12-10 10:00:00'),
(7, 'ENT_JP', 'ChaiPay Japan K.K.', 'JP', 'ACQUIRING', 'JP-FSA-0001234567', 'JPY', 'SACC-JP-001', 'ACTIVE', '2026-12-10 10:00:00'),
(8, 'ENT_KR', 'ChaiPay Korea Ltd.', 'KR', 'ACQUIRING', 'KR-FSC-2021-0087', 'KRW', 'SACC-KR-001', 'ACTIVE', '2026-12-10 10:00:00'),
(9, 'ENT_AE', 'ChaiPay Middle East FZ-LLC', 'AE', 'ACQUIRING', 'AE-CBUAE-RPS-90213', 'AED', 'SACC-AE-001', 'ACTIVE', '2026-12-10 10:00:00'),
(10, 'ENT_BR', 'ChaiPay Brasil Ltda.', 'BR', 'ACQUIRING', 'BR-BCB-IP-2020455', 'BRL', 'SACC-BR-001', 'ACTIVE', '2026-12-10 10:00:00'),
(11, 'ENT_AU', 'ChaiPay Australia Pty Ltd.', 'AU', 'ACQUIRING', 'AU-ASIC-AFSL-445821', 'AUD', 'SACC-AU-001', 'ACTIVE', '2026-12-10 10:00:00'),
(12, 'ENT_TH', 'ChaiPay Thailand Co., Ltd.', 'TH', 'REMITTANCE', 'TH-BOT-SVF-00821', 'THB', 'SACC-TH-001', 'ACTIVE', '2026-12-10 10:00:00');

-- ----------------------------
-- 跨境走廊 38 条：买家国 → 商户国，币种取双方本位币
-- ----------------------------
INSERT INTO `corridor` (`id`, `corridor_code`, `from_country`, `to_country`, `from_currency`, `to_currency`, `status`, `created_at`) VALUES
(1, 'CA_US', 'CA', 'US', 'CAD', 'USD', 'ACTIVE', '2026-12-10 10:00:00'),
(2, 'JP_CN', 'JP', 'CN', 'JPY', 'CNY', 'ACTIVE', '2026-12-10 10:00:00'),
(3, 'JP_SG', 'JP', 'SG', 'JPY', 'SGD', 'ACTIVE', '2026-12-10 10:00:00'),
(4, 'DE_GB', 'DE', 'GB', 'EUR', 'GBP', 'ACTIVE', '2026-12-10 10:00:00'),
(5, 'KR_JP', 'KR', 'JP', 'KRW', 'JPY', 'ACTIVE', '2026-12-10 10:00:00'),
(6, 'GB_DE', 'GB', 'DE', 'GBP', 'EUR', 'ACTIVE', '2026-12-10 10:00:00'),
(7, 'JP_HK', 'JP', 'HK', 'JPY', 'HKD', 'ACTIVE', '2026-12-10 10:00:00'),
(8, 'GB_FR', 'GB', 'FR', 'GBP', 'EUR', 'ACTIVE', '2026-12-10 10:00:00'),
(9, 'JP_KR', 'JP', 'KR', 'JPY', 'KRW', 'ACTIVE', '2026-12-10 10:00:00'),
(10, 'JP_AU', 'JP', 'AU', 'JPY', 'AUD', 'ACTIVE', '2026-12-10 10:00:00'),
(11, 'US_BR', 'US', 'BR', 'USD', 'BRL', 'ACTIVE', '2026-12-10 10:00:00'),
(12, 'US_CA', 'US', 'CA', 'USD', 'CAD', 'ACTIVE', '2026-12-10 10:00:00'),
(13, 'GB_NL', 'GB', 'NL', 'GBP', 'EUR', 'ACTIVE', '2026-12-10 10:00:00'),
(14, 'JP_MY', 'JP', 'MY', 'JPY', 'MYR', 'ACTIVE', '2026-12-10 10:00:00'),
(15, 'JP_TH', 'JP', 'TH', 'JPY', 'THB', 'ACTIVE', '2026-12-10 10:00:00'),
(16, 'JP_ID', 'JP', 'ID', 'JPY', 'IDR', 'ACTIVE', '2026-12-10 10:00:00'),
(17, 'JP_IN', 'JP', 'IN', 'JPY', 'INR', 'ACTIVE', '2026-12-10 10:00:00'),
(18, 'GB_ES', 'GB', 'ES', 'GBP', 'EUR', 'ACTIVE', '2026-12-10 10:00:00'),
(19, 'JP_IT', 'JP', 'IT', 'JPY', 'EUR', 'ACTIVE', '2026-12-10 10:00:00'),
(20, 'JP_PH', 'JP', 'PH', 'JPY', 'PHP', 'ACTIVE', '2026-12-10 10:00:00'),
(21, 'JP_VN', 'JP', 'VN', 'JPY', 'VND', 'ACTIVE', '2026-12-10 10:00:00'),
(22, 'GB_AE', 'GB', 'AE', 'GBP', 'AED', 'ACTIVE', '2026-12-10 10:00:00'),
(23, 'US_MX', 'US', 'MX', 'USD', 'MXN', 'ACTIVE', '2026-12-10 10:00:00'),
(24, 'JP_TW', 'JP', 'TW', 'JPY', 'TWD', 'ACTIVE', '2026-12-10 10:00:00'),
(25, 'GB_SA', 'GB', 'SA', 'GBP', 'SAR', 'ACTIVE', '2026-12-10 10:00:00'),
(26, 'JP_IE', 'JP', 'IE', 'JPY', 'EUR', 'ACTIVE', '2026-12-10 10:00:00'),
(27, 'JP_BE', 'JP', 'BE', 'JPY', 'EUR', 'ACTIVE', '2026-12-10 10:00:00'),
(28, 'JP_PT', 'JP', 'PT', 'JPY', 'EUR', 'ACTIVE', '2026-12-10 10:00:00'),
(29, 'GB_PL', 'GB', 'PL', 'GBP', 'PLN', 'ACTIVE', '2026-12-10 10:00:00'),
(30, 'GB_SE', 'GB', 'SE', 'GBP', 'SEK', 'ACTIVE', '2026-12-10 10:00:00'),
(31, 'GB_ZA', 'GB', 'ZA', 'GBP', 'ZAR', 'ACTIVE', '2026-12-10 10:00:00'),
(32, 'GB_TR', 'GB', 'TR', 'GBP', 'TRY', 'ACTIVE', '2026-12-10 10:00:00'),
(33, 'JP_AT', 'JP', 'AT', 'JPY', 'EUR', 'ACTIVE', '2026-12-10 10:00:00'),
(34, 'JP_FI', 'JP', 'FI', 'JPY', 'EUR', 'ACTIVE', '2026-12-10 10:00:00'),
(35, 'JP_CH', 'JP', 'CH', 'JPY', 'CHF', 'ACTIVE', '2026-12-10 10:00:00'),
(36, 'JP_NO', 'JP', 'NO', 'JPY', 'NOK', 'ACTIVE', '2026-12-10 10:00:00'),
(37, 'JP_GR', 'JP', 'GR', 'JPY', 'EUR', 'ACTIVE', '2026-12-10 10:00:00'),
(38, 'JP_DK', 'JP', 'DK', 'JPY', 'DKK', 'ACTIVE', '2026-12-10 10:00:00');

-- ----------------------------
-- 走廊规则 49 条：每条走廊配主备两条通道，按成本排优先级
-- 清算路径 CARD/LOCAL/WALLET 对应卡组织、本地清算、钱包双边三种走法
-- ----------------------------
INSERT INTO `corridor_rule` (`id`, `rule_no`, `corridor_code`, `channel_code`, `priority`, `min_amount_minor`, `max_amount_minor`, `entity_no`, `clearing_path`, `settle_cycle`, `daily_limit_minor`, `requires_doc`, `payer_type`, `status`, `created_at`) VALUES
(1, 'RCAUS_01', 'CA_US', 'CH_AMER_CARD', 1, 1, 20000000, 'ENT_US', 'CARD', 'T+1', 100000000, 0, 'C', 'ENABLED', '2026-12-10 10:00:00'),
(2, 'RJPCN_01', 'JP_CN', 'CH_JP_CARD', 1, 1, 20000000, 'ENT_CN', 'CARD', 'T+1', 100000000, 0, 'C', 'ENABLED', '2026-12-10 10:00:00'),
(3, 'RJPSG_01', 'JP_SG', 'CH_JP_CARD', 1, 1, 20000000, 'ENT_SG', 'CARD', 'T+1', 100000000, 0, 'C', 'ENABLED', '2026-12-10 10:00:00'),
(4, 'RDEGB_01', 'DE_GB', 'CH_SEPA_RAIL', 1, 1, 50000000, 'ENT_GB', 'LOCAL', 'T+3', 250000000, 1, 'B', 'ENABLED', '2026-12-10 10:00:00'),
(5, 'RDEGB_02', 'DE_GB', 'CH_EU_CARD', 2, 1, 20000000, 'ENT_GB', 'CARD', 'T+1', 100000000, 0, 'C', 'ENABLED', '2026-12-10 10:00:00'),
(6, 'RKRJP_01', 'KR_JP', 'CH_KR_CARD', 1, 1, 20000000, 'ENT_JP', 'CARD', 'T+1', 100000000, 0, 'C', 'ENABLED', '2026-12-10 10:00:00'),
(7, 'RGBDE_01', 'GB_DE', 'CH_UK_FASTER', 1, 1, 50000000, 'ENT_EU', 'LOCAL', 'T+1', 250000000, 1, 'B', 'ENABLED', '2026-12-10 10:00:00'),
(8, 'RGBDE_02', 'GB_DE', 'CH_US_CARD', 2, 1, 20000000, 'ENT_EU', 'CARD', 'T+1', 100000000, 0, 'C', 'ENABLED', '2026-12-10 10:00:00'),
(9, 'RJPHK_01', 'JP_HK', 'CH_JP_CARD', 1, 1, 20000000, 'ENT_HK', 'CARD', 'T+1', 100000000, 0, 'C', 'ENABLED', '2026-12-10 10:00:00'),
(10, 'RGBFR_01', 'GB_FR', 'CH_UK_FASTER', 1, 1, 50000000, 'ENT_EU', 'LOCAL', 'T+1', 250000000, 1, 'B', 'ENABLED', '2026-12-10 10:00:00'),
(11, 'RGBFR_02', 'GB_FR', 'CH_US_CARD', 2, 1, 20000000, 'ENT_EU', 'CARD', 'T+1', 100000000, 0, 'C', 'ENABLED', '2026-12-10 10:00:00'),
(12, 'RJPKR_01', 'JP_KR', 'CH_JP_CARD', 1, 1, 20000000, 'ENT_KR', 'CARD', 'T+1', 100000000, 0, 'C', 'ENABLED', '2026-12-10 10:00:00'),
(13, 'RJPAU_01', 'JP_AU', 'CH_JP_CARD', 1, 1, 20000000, 'ENT_AU', 'CARD', 'T+1', 100000000, 0, 'C', 'ENABLED', '2026-12-10 10:00:00'),
(14, 'RUSBR_01', 'US_BR', 'CH_US_CARD', 1, 1, 20000000, 'ENT_BR', 'CARD', 'T+1', 100000000, 0, 'C', 'ENABLED', '2026-12-10 10:00:00'),
(15, 'RUSCA_01', 'US_CA', 'CH_US_CARD', 1, 1, 20000000, 'ENT_US', 'CARD', 'T+1', 100000000, 0, 'C', 'ENABLED', '2026-12-10 10:00:00'),
(16, 'RGBNL_01', 'GB_NL', 'CH_UK_FASTER', 1, 1, 50000000, 'ENT_EU', 'LOCAL', 'T+1', 250000000, 1, 'B', 'ENABLED', '2026-12-10 10:00:00'),
(17, 'RGBNL_02', 'GB_NL', 'CH_US_CARD', 2, 1, 20000000, 'ENT_EU', 'CARD', 'T+1', 100000000, 0, 'C', 'ENABLED', '2026-12-10 10:00:00'),
(18, 'RJPMY_01', 'JP_MY', 'CH_JP_CARD', 1, 1, 20000000, 'ENT_SG', 'CARD', 'T+1', 100000000, 0, 'C', 'ENABLED', '2026-12-10 10:00:00'),
(19, 'RJPTH_01', 'JP_TH', 'CH_JP_CARD', 1, 1, 20000000, 'ENT_TH', 'CARD', 'T+1', 100000000, 0, 'C', 'ENABLED', '2026-12-10 10:00:00'),
(20, 'RJPID_01', 'JP_ID', 'CH_JP_CARD', 1, 1, 20000000, 'ENT_SG', 'CARD', 'T+1', 100000000, 0, 'C', 'ENABLED', '2026-12-10 10:00:00'),
(21, 'RJPIN_01', 'JP_IN', 'CH_JP_CARD', 1, 1, 20000000, 'ENT_SG', 'CARD', 'T+1', 100000000, 0, 'C', 'ENABLED', '2026-12-10 10:00:00'),
(22, 'RGBES_01', 'GB_ES', 'CH_UK_FASTER', 1, 1, 50000000, 'ENT_EU', 'LOCAL', 'T+1', 250000000, 1, 'B', 'ENABLED', '2026-12-10 10:00:00'),
(23, 'RGBES_02', 'GB_ES', 'CH_US_CARD', 2, 1, 20000000, 'ENT_EU', 'CARD', 'T+1', 100000000, 0, 'C', 'ENABLED', '2026-12-10 10:00:00'),
(24, 'RJPIT_01', 'JP_IT', 'CH_JP_CARD', 1, 1, 20000000, 'ENT_US', 'CARD', 'T+1', 100000000, 0, 'C', 'ENABLED', '2026-12-10 10:00:00'),
(25, 'RJPPH_01', 'JP_PH', 'CH_JP_CARD', 1, 1, 20000000, 'ENT_SG', 'CARD', 'T+1', 100000000, 0, 'C', 'ENABLED', '2026-12-10 10:00:00'),
(26, 'RJPVN_01', 'JP_VN', 'CH_JP_CARD', 1, 1, 20000000, 'ENT_SG', 'CARD', 'T+1', 100000000, 0, 'C', 'ENABLED', '2026-12-10 10:00:00'),
(27, 'RGBAE_01', 'GB_AE', 'CH_UK_FASTER', 1, 1, 50000000, 'ENT_AE', 'LOCAL', 'T+1', 250000000, 1, 'B', 'ENABLED', '2026-12-10 10:00:00'),
(28, 'RGBAE_02', 'GB_AE', 'CH_US_CARD', 2, 1, 20000000, 'ENT_AE', 'CARD', 'T+1', 100000000, 0, 'C', 'ENABLED', '2026-12-10 10:00:00'),
(29, 'RUSMX_01', 'US_MX', 'CH_US_CARD', 1, 1, 20000000, 'ENT_US', 'CARD', 'T+1', 100000000, 0, 'C', 'ENABLED', '2026-12-10 10:00:00'),
(30, 'RJPTW_01', 'JP_TW', 'CH_JP_CARD', 1, 1, 20000000, 'ENT_US', 'CARD', 'T+1', 100000000, 0, 'C', 'ENABLED', '2026-12-10 10:00:00'),
(31, 'RGBSA_01', 'GB_SA', 'CH_UK_FASTER', 1, 1, 50000000, 'ENT_EU', 'LOCAL', 'T+1', 250000000, 1, 'B', 'ENABLED', '2026-12-10 10:00:00'),
(32, 'RGBSA_02', 'GB_SA', 'CH_US_CARD', 2, 1, 20000000, 'ENT_EU', 'CARD', 'T+1', 100000000, 0, 'C', 'ENABLED', '2026-12-10 10:00:00'),
(33, 'RJPIE_01', 'JP_IE', 'CH_JP_CARD', 1, 1, 20000000, 'ENT_US', 'CARD', 'T+1', 100000000, 0, 'C', 'ENABLED', '2026-12-10 10:00:00'),
(34, 'RJPBE_01', 'JP_BE', 'CH_JP_CARD', 1, 1, 20000000, 'ENT_US', 'CARD', 'T+1', 100000000, 0, 'C', 'ENABLED', '2026-12-10 10:00:00'),
(35, 'RJPPT_01', 'JP_PT', 'CH_JP_CARD', 1, 1, 20000000, 'ENT_US', 'CARD', 'T+1', 100000000, 0, 'C', 'ENABLED', '2026-12-10 10:00:00'),
(36, 'RGBPL_01', 'GB_PL', 'CH_UK_FASTER', 1, 1, 50000000, 'ENT_EU', 'LOCAL', 'T+1', 250000000, 1, 'B', 'ENABLED', '2026-12-10 10:00:00'),
(37, 'RGBPL_02', 'GB_PL', 'CH_US_CARD', 2, 1, 20000000, 'ENT_EU', 'CARD', 'T+1', 100000000, 0, 'C', 'ENABLED', '2026-12-10 10:00:00'),
(38, 'RGBSE_01', 'GB_SE', 'CH_UK_FASTER', 1, 1, 50000000, 'ENT_EU', 'LOCAL', 'T+1', 250000000, 1, 'B', 'ENABLED', '2026-12-10 10:00:00'),
(39, 'RGBSE_02', 'GB_SE', 'CH_US_CARD', 2, 1, 20000000, 'ENT_EU', 'CARD', 'T+1', 100000000, 0, 'C', 'ENABLED', '2026-12-10 10:00:00'),
(40, 'RGBZA_01', 'GB_ZA', 'CH_UK_FASTER', 1, 1, 50000000, 'ENT_EU', 'LOCAL', 'T+1', 250000000, 1, 'B', 'ENABLED', '2026-12-10 10:00:00'),
(41, 'RGBZA_02', 'GB_ZA', 'CH_US_CARD', 2, 1, 20000000, 'ENT_EU', 'CARD', 'T+1', 100000000, 0, 'C', 'ENABLED', '2026-12-10 10:00:00'),
(42, 'RGBTR_01', 'GB_TR', 'CH_UK_FASTER', 1, 1, 50000000, 'ENT_EU', 'LOCAL', 'T+1', 250000000, 1, 'B', 'ENABLED', '2026-12-10 10:00:00'),
(43, 'RGBTR_02', 'GB_TR', 'CH_US_CARD', 2, 1, 20000000, 'ENT_EU', 'CARD', 'T+1', 100000000, 0, 'C', 'ENABLED', '2026-12-10 10:00:00'),
(44, 'RJPAT_01', 'JP_AT', 'CH_JP_CARD', 1, 1, 20000000, 'ENT_US', 'CARD', 'T+1', 100000000, 0, 'C', 'ENABLED', '2026-12-10 10:00:00'),
(45, 'RJPFI_01', 'JP_FI', 'CH_JP_CARD', 1, 1, 20000000, 'ENT_US', 'CARD', 'T+1', 100000000, 0, 'C', 'ENABLED', '2026-12-10 10:00:00'),
(46, 'RJPCH_01', 'JP_CH', 'CH_JP_CARD', 1, 1, 20000000, 'ENT_US', 'CARD', 'T+1', 100000000, 0, 'C', 'ENABLED', '2026-12-10 10:00:00'),
(47, 'RJPNO_01', 'JP_NO', 'CH_JP_CARD', 1, 1, 20000000, 'ENT_US', 'CARD', 'T+1', 100000000, 0, 'C', 'ENABLED', '2026-12-10 10:00:00'),
(48, 'RJPGR_01', 'JP_GR', 'CH_JP_CARD', 1, 1, 20000000, 'ENT_US', 'CARD', 'T+1', 100000000, 0, 'C', 'ENABLED', '2026-12-10 10:00:00'),
(49, 'RJPDK_01', 'JP_DK', 'CH_JP_CARD', 1, 1, 20000000, 'ENT_US', 'CARD', 'T+1', 100000000, 0, 'C', 'ENABLED', '2026-12-10 10:00:00');
