# 02-铺底基础数据

- 只有两张表：`MERCHANT` 3 家（MERUS0001 / MERSG0001 / MERCN0001）、`CHANNEL` 6 条（US/EU 卡收单、SEA 本地钱包、SEPA 银行通道、Stripe 占位、chaipay 钱包）。
- 生成方式：运行库导出（2026-12-05 快照）。语句里带的是显式 ID，导入后如果还要继续自增，先 `ALTER TABLE "PUBLIC"."MERCHANT" ALTER COLUMN "ID" RESTART WITH 4`，否则新插入会撞主键。
- 不铺的东西：
  - `FX_QUOTE` 是运行时按需生成的报价单，不作为铺底；
  - 账本科目（`R-FEE`、`L-CHANNEL-FEE`、`R-DISPUTE`、`A-CASH:PLATFORM`、各渠道的 `A-RECEIVABLE`、各商户的 `L-PAYABLE`）由 `LedgerAccounts.ensure` 按需建户，铺底不预置，免得科目编码跟代码里的生成规则对不上。
- 空库启动时 `SeedData` 会自动铺一份等价数据，这份 SQL 用于已有库对齐、或者在不想走 `SeedData` 时手工初始化。
- 导入顺序：先 `../01-初始化DDL` 建表，再执行本目录的 SQL。
