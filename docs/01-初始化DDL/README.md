# 01-初始化DDL（建表基线）

- 运行库是 MySQL 的 `chaipay` 库，建表用同目录 `MySQL-chaipay.sql`。下面 01-06 六份 H2 基线仅作历史存档（旧文件库已废弃删除），不再用于部署。
- 生成方式：对运行库跑 `SCRIPT NODATA` 直导（2026-12-05 快照），导出后去掉 `RESTART WITH`，免得把当时的序列位置带进基线。
- 平时不需要手工执行：`spring.jpa.hibernate.ddl-auto=update` 启动时会自动建表、补列。这份 SQL 用于空库手工初始化，或者核对某个库结构跟基线是否一致。
- 枚举值变更的坑：H2 的 check 约束不跟着 `ddl-auto` 扩展。给枚举加了新取值（比如 `LedgerBizType` 加 `ACCOUNT_RECHARGE`）之后，老库会插不进去，要么删 `data/` 重建，要么照 `LedgerSchemaPatch` 的做法从 `INFORMATION_SCHEMA` 找到约束先 drop。
- 导入方式：`org.h2.tools.RunScript -url jdbc:h2:file:... -script <文件>`，或者整份贴进 h2-console 执行。
- 铺底数据在 `../02-铺底基础数据`，先建表再插数据。
- **MySQL 运行库（当前 dev 指向 `192.168.88.132:3306/chaipay`）** 用同目录 `MySQL-chaipay.sql`：21 张表，主键并入建表语句、枚举列一律 varchar(32)，空库一次执行即可；应用 `ddl-auto=update` 只补列。

| 文件 | 表数 | 表清单 |
|---|---|---|
| 01-支付核心（intent·attempt·退款·幂等·风控）.sql | 5 | PAYMENT_INTENT、PAYMENT_ATTEMPT、REFUND、IDEMPOTENCY_RECORD、RISK_EVENT |
| 02-商户·汇率·通道.sql | 3 | MERCHANT、CHANNEL、FX_QUOTE |
| 03-账本与消息（科目·分录·outbox）.sql | 3 | LEDGER_ACCOUNT、LEDGER_ENTRY、OUTBOX_EVENT |
| 04-chaipay（交易·通知）.sql | 2 | CHAIPAY_TRADE、CHAIPAY_NOTIFY_TASK |
| 05-支付账户（账户·流水·充值·提现）.sql | 4 | PAY_ACCOUNT、PAY_ACCOUNT_TXN、PAY_RECHARGE_ORDER、PAY_WITHDRAW_ORDER |
| 06-清算·结算·对账·拒付.sql | 4 | SETTLEMENT_BATCH、SETTLEMENT_ITEM、RECON_RECORD、DISPUTE |
