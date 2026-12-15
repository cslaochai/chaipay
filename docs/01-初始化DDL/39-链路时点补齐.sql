-- 链路时点补齐：支付单上补记风控决策时刻
-- 库：chaipay    说明：老环境执行一次即可，空库直接用 01-支付核心.sql（已含该列）。
-- 为什么加：链路时间轴原来拿 created_at 给风控段定位，整条链路都挤在同一秒；
-- 补了 risk_at 之后，受理 → 风控 → 锁汇 → 授权 → 入账 才各有各的时刻。
-- 老单该列为空，时间轴退回 created_at，不会报错，也不会编时点。

USE `chaipay`;

ALTER TABLE `payment_intent`
  ADD COLUMN `risk_at` datetime(6) DEFAULT NULL COMMENT '风控决策时间，链路时间轴用' AFTER `risk_reason`;
