# chaipay 汇道

跨境支付编排与清算平台。单机可跑，渠道为模拟实现，主线是资金一致性：一笔支付从收单到清算、对账、退款、拒付，每一步的状态、账务和单据都能相互验证。

工程里同时包含一套自建的开放平台 `chaipay`（appId、RSA2 签名、异步通知、对账单、收银台、余额账户），并以商户身份接入旁边的 HIS 项目收费台，作为第四个扫码支付渠道。

| 项 | 值 |
|---|---|
| 后端 | Java 21 / Spring Boot 3.3.6 / Spring Data JPA / H2 文件库 |
| 前端 | Vue 3 / Vite 5 / Element Plus，端口 5176 |
| 后端端口 | 8099（`/api/*` 产品接口，`/openapi/chaipay/*` 开放平台网关） |
| 数据库表 | 21 张，建表基线见 `docs/01-初始化DDL`，铺底数据见 `docs/02-铺底基础数据` |
| 金额口径 | 一律 `long` 最小单位（分），协议层的「元」只在 `ChaipaySign.toMajor/toMinor` 转换 |

---

## 一、架构与模块

支付的核心矛盾是状态一致，不是服务拆分，所以是单应用分模块：模块之间只暴露接口，事务边界落在同一个进程里，跨模块调用不引入分布式事务。

```
corridor-web ─┬─ corridor-ms-payment ─┬─ corridor-ms-merchant
              │                       ├─ corridor-ms-fx
              │                       ├─ corridor-ms-channel
              │                       ├─ corridor-ms-ledger
              │                       └─ corridor-core-spi
              ├─ corridor-ms-chaipay ──┬─ corridor-core-common
              ├─ corridor-ms-settlement│
              ├─ corridor-ms-dispute   │
              └─ corridor-ms-platform ─┘
```

| 模块 | 职责 |
|---|---|
| `corridor-core-common` | `ApiResult`、`BizException`、全局异常、枚举、金额工具、outbox 事件表与转发 |
| `corridor-core-spi` | `PaymentProductPort`，产品模块调支付核心的唯一入口 |
| `corridor-ms-merchant` | 商户主数据、费率（bps） |
| `corridor-ms-fx` | 币种小数位、汇率报价、锁汇有效期、点差 |
| `corridor-ms-channel` | 通道模型、`ChannelAdapter` 适配层、三个模拟实现 + Stripe 骨架 |
| `corridor-ms-ledger` | 双分录账本：科目、分录、试算平衡 |
| `corridor-ms-payment` | intent / attempt / refund 状态机、幂等、路由、风控 |
| `corridor-ms-chaipay` | 开放平台网关、商户侧客户端、产品编排、支付账户 |
| `corridor-ms-settlement` | 清算批次、补批、三方差错 |
| `corridor-ms-dispute` | 拒付生命周期：举证、裁决、账务反向 |
| `corridor-ms-platform` | 运营指标、模拟流量、种子数据 |
| `corridor-web` | 启动模块、配置、H2 数据目录 |

依赖方向单向：业务模块都只依赖 `core-common`；`payment` 额外依赖 `merchant + fx + channel + ledger + spi`；`chaipay` 依赖 `core-common + core-spi`，**不依赖 `payment`**；`web` 汇总所有模块并负责启动。

```
chaipay/
├── source/
│   ├── back_end/            Maven 聚合根，12 个模块
│   └── front/               Vue 3 运营台
│       └── src/{api,lib,router,views}
└── docs/
    ├── 00-开发文档/         账务说明、设计问答
    ├── 01-初始化DDL/        21 张表的建表基线（6 个文件）
    └── 02-铺底基础数据/     商户与通道的铺底 SQL
```

---

## 二、一条支付的生命周期

`intent` 是「这笔订单付多少钱」，`attempt` 是「这一次向渠道发起的扣款」。两者分开是整套设计的地基：重试只新增 attempt，`intentNo` 对外始终不变。

```mermaid
stateDiagram-v2
    [*] --> CREATED
    CREATED --> AUTHORIZING: 发起授权
    AUTHORIZING --> AUTHORIZED: 渠道成功
    AUTHORIZING --> PENDING_3DS: 需要 3DS
    AUTHORIZING --> TIMEOUT_UNKNOWN: 渠道超时
    AUTHORIZING --> FAILED: 明确拒绝
    PENDING_3DS --> AUTHORIZED: 验证通过
    PENDING_3DS --> FAILED: 验证失败
    TIMEOUT_UNKNOWN --> AUTHORIZED: 查证成功
    TIMEOUT_UNKNOWN --> FAILED: 查证失败
    AUTHORIZED --> CAPTURED: 请款
    AUTHORIZED --> VOIDED: 撤销
    CAPTURED --> PARTIALLY_REFUNDED: 部分退款
    CAPTURED --> REFUNDED: 全额退款
    PARTIALLY_REFUNDED --> REFUNDED: 退完
```

- `TIMEOUT_UNKNOWN` 是独立状态，不代表失败。intent 停在 `AUTHORIZING` 等待查证，此时 `retry` 返回 409——上一次扣款可能已经成功。
- `AUTHORIZED` 只冻结额度，`CAPTURED` 才产生应收与账务，两者是两件事。
- `attempt.routeReason` 记录打分与落选原因，能回溯「为什么这笔走了 SEPA 而不是 US Card」。

---

## 三、关键机制

### 1. 幂等

`(merchant_no, idem_key)` 唯一约束 + 请求指纹比对，占位行用独立事务（`REQUIRES_NEW`）先插：

```java
try {
    insert(placeHolder);                  // 唯一索引，并发下只有一个成功
} catch (DataIntegrityViolationException e) {
    record = query(key);
    if (指纹不同)     throw 409;           // 拿旧 key 改金额
    if (记录未完成)   throw 409;           // 仍在处理，让商户稍后重试
    return replay(record.responseRef);    // 已完成，回放上次响应
}
```

- 指纹 = 商户号 + 订单号 + 金额 + 币种 + 结算币种做 hash，改一位金额就会命中。
- 占位行带 24 小时有效期，冲突回查时惰性回收（先删后插在同一独立事务里），避免旧 key 回放过时响应。
- 回放的是上次的响应体，不重跑业务。

### 2. 双分录账本

余额不是可改字段，而是记账的结果。事实只有 `ledger_entry`，一次业务动作生成一个 `txnId`，同一凭证内借贷必平。

一笔捕获（USD 19.99、商户费率 250bps、渠道成本 180bps）记四笔：

```
借  A-RECV:CH_US_CARD:USD      1999    渠道应收（钱还在渠道手里）
贷  L-PAYABLE:MERUS0001:USD    1949    商户待结算（净额）
贷  R-FEE:USD                    14    平台手续费收入
贷  L-CHANNEL-FEE:USD            36    应付渠道费
```

`1999 = 1949 + 14 + 36`。清算时把「渠道应收」换成「平台备付金」，退款、拒付都是同一模型的反向分录。

`LedgerService.post()` 有三道硬校验，任一不满足直接抛 500：同一凭证内币种一致、金额大于 0（方向由 DEBIT/CREDIT 表达）、借贷合计相等。`GET /api/ledger/trial-balance` 按币种汇总，diff 必须为 0。

科目按需建户（`LedgerAccounts.ensure`），平台自有科目在启动时预建，避免并发首次记账撞科目唯一键。

### 3. 清算与对账

清算按「渠道 + 结算币种」分组出批次，批号形如 `STL20261204-CH_US_CARD-USD`，净额 = 交易总额 - 渠道成本。

对账是三方：内部流水、渠道回单、清算批次。模拟渠道按固定规则注入三类差错：

| 差错 | 规则 | 含义 |
|---|---|---|
| `MISSING_IN_CHANNEL` | 每 18 笔抽掉一笔 | 内部有、渠道没有，短款 |
| `AMOUNT_MISMATCH` | 每 22 笔金额 +500 分 | 金额对不上 |
| `MISSING_INTERNAL` | 每 30 笔伪造一笔 `ch_ghost_i` | 渠道有、内部没有，长款 |

差错记录只改状态不改金额，`resolve` 只写备注并置 `RESOLVED`。差额不自动抹平，调平会掩盖真实原因（手续费算错、渠道漏结、重复结算）。

### 4. 路由与风控

路由先过滤硬条件：通道状态、熔断、币种、国家、本次已失败的通道。剩余候选按策略打分：

| 策略 | 成功率权重 | 成本权重 | 优先级权重 |
|---|---|---|---|
| `BALANCED` | 45% | 30% | 25% |
| `COST_FIRST` | 15% | 70% | 15% |
| `SUCCESS_RATE_FIRST` | 70% | 15% | 15% |
| `PRIORITY_FIRST` | 15% | 15% | 70% |

风控是规则：金额阈值、国家黑名单、卡 BIN 频次，命中即拒并落 `risk_event`。

---

## 四、chaipay 开放平台

跨境主线是「接别人的通道」，chaipay 是「被别人接」。`corridor-ms-chaipay` 在同一工程里扮演两个角色：对下游商户是开放平台（用平台私钥签应答、应用公钥验商户），对支付核心是产品模块。

### 与支付核心的边界

`ChannelAdapter.authorize` 是同步的，调一次当场给结果；扫码付给不出结果——预下单只是把码交出去，买家何时付、付不付要等异步通知。所以产品层单独成模块，只通过 `PaymentProductPort` 调核心：

```
商户/收银台 → chaipay 产品层（下单 / 出码 / 关单 / 退款 / 账单）
                    │  PaymentProductPort
                    ↓
              支付核心（createPending / confirmPaid / cancel / refund / view）
```

产品层不 import 支付核心任何类，换一套协议不用改核心。

### 协议面

| 方向 | 接口 | 说明 |
|---|---|---|
| 网关 | `POST /openapi/chaipay/trade/{precreate,query,close,refund}` | form 进、JSON 出，业务错误码 `40004` |
| 网关 | `POST /openapi/chaipay/trade/fastpay` | 模拟买家在收银台确认付款，只校验 `trade_no` |
| 网关 | `GET /openapi/chaipay/bill/download` | 验签后回 CSV，`Content-Disposition` 带文件名 |
| 网关 | `GET /openapi/chaipay/cashier?trade_no=` | HTML 收银台，页内按钮调 fastpay |
| 产品 | `POST /api/chaipay/precreate` | 下单，返回 `intentNo / tradeNo / qrCode / cashierUrl` |
| 产品 | `GET /api/chaipay/{intentNo}/query` | 主动查单，查到已付会补入账 |
| 产品 | `POST /api/chaipay/{intentNo}/{close,refund}` | 关单、退款 |
| 产品 | `POST /api/chaipay/notify` | 网关回调入口，应答裸文本 `success` |

公共参数 `app_id / method / charset / version / timestamp / sign_type=RSA2 / sign`。待签串照支付宝规则：key 升序、去掉 `sign` 与 `sign_type`、空值不参与、`k=v` 用 `&` 连接。

### 通知幂等

网关先把交易置 `TRADE_SUCCESS` 再发通知，所以判重不能用「已支付」。交易单上单独有 `applied` 字段表示「商户侧已入账」，通知处理以 `applied` 为准，重放的通知直接应答成功，避免商户侧入账两次或一次都不入。

网关与商户共用一个库，写入边界是「网关落库、产品侧只读」，避免两边插同一笔交易撞唯一键。

---

## 五、支付账户

扫码付是钱从银行卡直达平台；账户体系是钱先存进来再慢慢花，风险全在内部：余额准不准、并发会不会重复扣、回调重放会不会加两次钱。

表结构：

| 表 | 作用 | 关键约束 |
|---|---|---|
| `pay_account` | 账户余额 | 可用 + 冻结，`long` 分 |
| `pay_account_txn` | 只追加的账户流水 | 每笔带「变动后余额」，可定位到具体一笔 |
| `pay_recharge_order` | 充值单 | `PENDING → SUCCESS/CLOSED`，30 分钟过期自动关单 |
| `pay_withdraw_order` | 提现单 | 受理时本金进冻结 + 手续费确认收入，T+1 到账，失败全额退回 |

四条口径：

1. 余额是缓存，流水才是账。每次改余额必须同时插流水；对账以流水净额为准，差额只能反向流水纠正，不许直接 update 余额。
2. 扣钱用带条件的 UPDATE：`update ... set available = available - ? where available >= ?`，返回 0 即余额不足，行锁保证并发下不透支。
3. 回调幂等靠状态 CAS：`update ... set status='SUCCESS' where status='PENDING' and expire_at > now`，拿到 1 才加钱，拿到 0 按已处理回成功。
4. 手续费先收后退：提现受理时确认收入，出款失败时反向冲回。

四面核对（`GET /api/chaipay/account-tools/recon`）：

| 面 | 比什么 | 不平意味着 |
|---|---|---|
| 业务账 | 账户余额 = 流水净额 | 绕过流水改了余额，或流水写失败但事务提交了 |
| 会计账 | 账本负债余额 = 账户余额 | 资金动作漏记账或记错方向 |
| 单据 | 充值成功单合计 = 入金流水合计 | 有单没入账，或有入账没单 |
| 渠道 | 提现成功单合计 = 出款流水，且每笔有渠道流水号 | 回执没回来就销账 |

记账走 `corridor-ms-ledger`，新增业务类型 `ACCOUNT_RECHARGE / ACCOUNT_PAY / ACCOUNT_WITHDRAW`。负债与收入科目余额按「借 - 贷」取反后再对外呈现。

---

## 六、接入 HIS 收费台

HIS 侧（`E:\work_source\his_cslk\cslk`）新增码值 `PayChannelEnum.CHAIPAY=4`、`PaymentMethodEnum.CHAIPAY=8`，实现 `ChaipayChannelService`，与既有扫码渠道同契约。`QrPayServiceImpl.cashierChannel()` 在开关打开时优先返回 CHAIPAY：出码走预下单，到账与回调走 `settleFromChannel` 与 `confirmByChaipayNotify`。

回调四道闸：

1. 验签 + `app_id` 匹配
2. `trade_status = TRADE_SUCCESS`
3. 单号归属与渠道正确
4. 金额与建单金额逐分比对 → `confirmPaid` 幂等入账 → 记账出票

任一不过回 `failure`，网关按退避重试。HIS 侧配置在 `his-web/src/main/resources/application.yml` 的 `pay.chaipay` 段：网关地址、appId、两把密钥、回调地址、结算币种（人民币场景固定 `CNY`）。

---

## 七、接口一览

| 域 | 前缀 | 主要能力 |
|---|---|---|
| 支付 | `/api/payments` | 下单、查询、重试、确认、撤销、退款 |
| 账本 | `/api/ledger` | 科目与分录查询、试算平衡 |
| 商户 | `/api/merchants` | 商户维护、费率 |
| 汇率 | `/api/fx` | 报价、换算、锁汇 |
| 通道 | `/api/channels` | 通道列表、状态、适配器元信息 |
| 清算 | `/api/settlements` | 出批次、补批、批次明细 |
| 对账 | `/api/recon` | 跑对账、差错列表、人工核实 |
| 拒付 | `/api/disputes` | 举证、裁决、关闭 |
| 运营 | `/api/dashboard`、`/api/simulation` | 指标汇总、模拟流量 |
| 开放平台 | `/openapi/chaipay/*` | 预下单、查单、关单、退款、收银台、账单下载 |
| 产品侧 | `/api/chaipay` | 下单、查单、关单、退款、通知 |
| 支付账户 | `/api/chaipay/accounts`、`/recharges`、`/withdraws`、`/account-tools` | 开户、流水、充值、提现、冻结、四面核对 |

Swagger：`http://localhost:8099/swagger-ui.html`。

---

## 八、运行

环境：JDK 21、Node 18+。打包用 IDEA 自带的 Maven 3.9.9（Maven 面板 `clean → package`），系统 PATH 上的 Maven 3.2.5 构建不了 Boot 3。

```powershell
# 后端：工作目录必须在 corridor-web，H2 用的是相对路径 ./data/corridor
cd source\back_end\corridor-web
java -jar target\corridor-web-1.0.0.jar

# 前端
cd source\front
npm install
npm run dev
```

- 运营台：http://localhost:5176
- 后端：http://localhost:8099
- H2 控制台：http://localhost:8099/h2-console

打包前先停掉在跑的 java，Windows 会锁住 jar。

数据库是 H2 文件库，落在 `source/back_end/corridor-web/data/`，启动时 `ddl-auto=update` 自动建表补列，空库会由 `SeedData` 灌入商户、通道与基础数据。删掉 `data/` 就是全新环境。

需要显式初始化时：

- 建表：`docs/01-初始化DDL` 下 6 个 SQL，按 01→06 顺序执行（`org.h2.tools.RunScript` 或贴进 h2-console）；
- 铺底：`docs/02-铺底基础数据/01-种子数据（商户·通道）.sql`，导入后按 README 调 `ID` 的 `RESTART WITH`。

注意：H2 的 check 约束不随 `ddl-auto` 扩展。枚举新增取值（如 `LedgerBizType` 加 `ACCOUNT_RECHARGE`）后老库会插不进去，要么删 `data/` 重建，要么按 `LedgerSchemaPatch` 的做法 drop 旧约束。

---

## 九、当前限制

- 渠道为模拟实现，成功率与延迟由 `attemptNo` 确定性散列得出；Stripe 适配器只有骨架，无真实签名与证书。
- 清算是同步触发，批次直接置 `PAID`，没有「已出账待打款」的中间态。
- 未做分账、代付与多商户结算。
- chaipay 只做扫码付，没有 APP 调起、免密代扣；小程序统一下单明确返回不支持。
- 支付账户没有实名与限额分级，备付金账户不计息。
- 网关与商户在同一库，靠写入边界区分角色，真实部署需拆库拆应用。
- 单机单库，未做分库分表与读写分离。

后续方向：清算改为定时任务 + 状态机（`PENDING → GENERATED → PAID`）；支持一笔交易拆分给多个收款方；outbox 投递端从日志换成真实 MQ / webhook。
