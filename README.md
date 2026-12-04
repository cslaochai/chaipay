# chaipay 汇道

一个跨境支付编排与清算平台。单机可跑，模拟渠道，重点在**资金一致性**这条主线；
另外自带一套 `chaipay` 开放平台（类支付宝：appId、RSA2 签名、异步通知、对账单），
并已接进隔壁 HIS 项目的收费台，当成第四个扫码支付渠道。

写这个项目的目的很明确：面试时聊支付，光说"我做过支付"没用，得能回答清楚——
同一笔请求重发了怎么办、渠道超时了算成功还是失败、钱从商户到平台再到底层渠道分别记在哪个账户、
渠道对账单和内部流水对不上怎么处理。这些问题的答案都在代码里，不在 PPT 里。

---

## 一、先说不做什么

市面上讲支付的开源项目不少，Jeepay、DaxPay、Hyperswitch 都能参考。它们的共同点是"渠道多、功能全"：
收单、退款、分账、转账、代付、会员、运营后台一应俱全。照着做一个，大概率会变成"第二个 Jeepay"，
面试官问一句"你这个和 Jeepay 有什么区别"，就答不上来了。

所以这里主动砍掉三样东西：

- **不做微服务**。支付的核心矛盾是"状态一致"，不是"服务拆分"。单应用分模块，事务边界清楚，
  比十个服务之间靠消息最终一致更容易讲明白。真要拆，怎么拆在文末写了。
- **不接一堆真渠道**。渠道适配器做成 `ChannelAdapter` 接口，三个模拟实现 + 一个 Stripe 骨架。
  重点是适配层的契约长什么样，而不是接了二十家。
- **不做大屏和炫技**。前端是运营台，表格和抽屉，能看清状态流转就行。

留下的是一条完整的、能跑通的链路：

```
收单 → 风控 → 路由 → 授权 → 请款 → 清算 → 对账 → 退款 / 拒付
```

---

## 二、一条支付的生命周期

`intent` 是"这笔订单要付多少钱"，`attempt` 是"这一次向渠道发起的扣款尝试"。两者分开是整套设计的地基。

```mermaid
stateDiagram-v2
    [*] --> CREATED
    CREATED --> AUTHORIZING: 发起授权
    AUTHORIZING --> AUTHORIZED: 渠道返回成功
    AUTHORIZING --> PENDING_3DS: 需要 3DS 验证
    AUTHORIZING --> TIMEOUT_UNKNOWN: 渠道超时
    AUTHORIZING --> FAILED: 渠道明确拒绝
    PENDING_3DS --> AUTHORIZED: 验证通过
    PENDING_3DS --> FAILED: 验证失败
    TIMEOUT_UNKNOWN --> AUTHORIZED: 查证确认成功
    TIMEOUT_UNKNOWN --> FAILED: 查证确认失败
    AUTHORIZED --> CAPTURED: 请款
    AUTHORIZED --> VOIDED: 撤销
    CAPTURED --> PARTIALLY_REFUNDED: 部分退款
    CAPTURED --> REFUNDED: 全额退款
    PARTIALLY_REFUNDED --> REFUNDED: 退完
```

关键点：

- **重试只新增 attempt，不动 intentNo**。对商户和外部系统来说，订单号始终是那一个，
  换了哪条通道、试了几次是平台内部的事。`attempts` 数组就是完整的尝试历史。
- **超时不等于失败**。`TIMEOUT_UNKNOWN` 是一个独立状态，intent 停在 `AUTHORIZING` 等人查证。
  此时调用 `retry` 会被 409 拦住——因为上一次扣款可能已经成功，盲目重试就是重复扣款。
- **AUTHORIZED 和 CAPTURED 是两件事**。授权只是冻结额度，请款才真正产生应收和账务。

---

## 三、四个真正花时间的地方

### 1. 幂等：一个 key 只能扣一次钱

商户网络超时重发请求是常态。做法是 `(merchant_no, idem_key)` 唯一约束 + 请求指纹比对：

```java
// IdempotencyStore 用独立事务(REQUIRES_NEW)先插占位行，冲突就回查
try {
    insert(placeHolder);          // 唯一索引，并发下只有一个能成功
} catch (DataIntegrityViolationException e) {
    record = query(key);
    if (fingerprint 不同) throw 409;      // 拿老 key 改金额，直接拒
    if (记录未完成)        throw 409;      // 还在处理，让商户稍后重试
    return replay(record.responseRef);    // 已完成，原样回放上次结果
}
```

三个分支对应三种真实场景：改金额重发、并发重发、超时重发。
演示脚本第一幕就是跑这个，能亲眼看到第二次是同 `intentNo` 的回放，第三次改金额是 409。

- 指纹 = 商户号 + 订单号 + 金额 + 币种 + 结算币种的 hash
- 占位行带 24h 有效期，过期键在下次冲突回查时惰性回收（先删后插放在同一独立事务里），
  不做这个判断的话，商户一年后拿同一个 key 重发会被回放一笔过时的响应
- 回放的是**上次的响应体**，不是重新走一遍业务

### 2. 账本：双分录、只追加、余额靠汇总

不用"商户余额"这种可变字段。余额是记账的结果，不是事实本身。事实只有一张 `ledger_entry` 表：

| 字段 | 含义 |
|---|---|
| txnId | 一次业务动作生成一个凭证号，同一凭证内必须借贷相等 |
| accountNo | 账户号，如 `A-RECV:CH_US_CARD:USD` |
| direction | DEBIT / CREDIT |
| amountMinor | 最小单位整数，币种见 currency |
| refNo | 关联的业务单据（intentNo / disputeNo） |

一次捕获（USD 19.99，商户费率 250bps，渠道成本 180bps）记四笔：

```
借  A-RECV:CH_US_CARD:USD          1999     渠道应收（钱还在渠道手里）
贷  L-PAYABLE:MERUS0001:USD        1949     商户待结算（净额）
贷  R-FEE:USD                        14     平台手续费收入
贷  L-CHANNEL-FEE:USD                36     应付渠道费
```

`1999 = 1949 + 14 + 36`，借贷必平。清算时再把"渠道应收"换成"平台备付金"，
退款、拒付都是这个模型的反向操作。

三道硬校验写在 `LedgerService.post()` 里，任一不满足直接抛 500：

1. 同一凭证内币种必须一致（不做跨币种混记）
2. 金额必须大于 0（方向由 DEBIT/CREDIT 表达，不靠负数）
3. 借贷合计必须相等

`GET /api/ledger/trial-balance` 按币种汇总借方和贷方，diff 必须为 0。演示脚本每跑完一轮都会验一次。

### 3. 清算与对账：差异只标记，不抹平

清算按"渠道 + 结算币种"分组出批次，批号 `STL20261204-CH_US_CARD-USD`，净额 = 交易总额 - 渠道成本。

对账是三方：内部流水、渠道回单、清算批次。模拟渠道会确定性注入三类差错，方便反复演示：

| 差错 | 触发规则 | 含义 |
|---|---|---|
| MISSING_IN_CHANNEL | 每 18 笔抽掉一笔 | 内部有、渠道没有 → 短款 |
| AMOUNT_MISMATCH | 每 22 笔金额 +500 | 金额对不上 |
| MISSING_INTERNAL | 每 30 笔伪造一笔 `ch_ghost_i` | 渠道有、内部没有 → 长款 |

差错记录**只改状态，不改金额**，`resolve` 接口也只是人工写备注、置为 RESOLVED。
自动调平是财务大忌：账上差 500，正确做法是查清是手续费算错还是渠道漏结，而不是补一笔把差额抹掉。

### 4. 路由：可解释，不是黑盒

硬条件先过滤：通道状态、熔断、币种、国家、本次已失败的通道。
剩下的按策略打分，四种策略权重不同：

| 策略 | 成功率 | 成本 | 优先级 |
|---|---|---|---|
| BALANCED | 45% | 30% | 25% |
| COST_FIRST | 15% | 70% | 15% |
| SUCCESS_RATE_FIRST | 70% | 15% | 15% |
| PRIORITY_FIRST | 15% | 15% | 70% |

打分结果和落选原因都写进 `attempt.routeReason`，事后能回答"为什么当时走了 SEPA 而不是 US Card"。
没上机器学习——没有真实数据训出来的模型，在面试里讲不清特征和冷启动，不如把规则讲透。

---

## 四、chaipay：自己当一次第三方支付

跨境那条主线讲的是「接别人的通道」，chaipay 讲的是「被别人接」——同一个工程里扮演两个角色：
`corridor-ms-chaipay` 既是商户（用应用私钥签请求），又是开放平台（用应用公钥验商户、用平台私钥签应答）。

### 为什么是产品模块，不是又一个适配器

`ChannelAdapter.authorize` 是同步的：调一次，当场给结果。扫码付给不出这个结果——预下单只是把码交出去，
买家什么时候付、付不付，要等网关异步通知。所以这一层单独做成产品：

```
商户/收银台 → chaipay 产品层（下单 / 出码 / 关单 / 退款 / 账单）
                    │  PaymentProductPort（core-spi）
                    ↓
              支付核心 PaymentService（建单、确认收款、撤销）
```

产品层不 import 支付核心任何类，只通过端口调 `createPending / confirmPaid / cancel / refund / view`。
支付核心那边加一个 `PaymentProductAdapter` 实现这个端口，产品换一套协议不用改核心。

### 协议面

| 方向 | 接口 | 说明 |
|---|---|---|
| 网关 | `POST /openapi/chaipay/trade/precreate` 等 | form 进、JSON 出，错误码 `40004` |
| 网关 | `POST /openapi/chaipay/trade/fastpay` | 模拟买家在收银台点「确认付款」，只校验 `trade_no` |
| 网关 | `GET /openapi/chaipay/bill/download` | 验签后回 CSV，`Content-Disposition` 带文件名 |
| 网关 | `GET /openapi/chaipay/cashier?trade_no=` | HTML 收银台，页内按钮就是调 fastpay |
| 产品 | `POST /api/chaipay/precreate` | 商户下单，返回 `intentNo / tradeNo / qrCode / cashierUrl` |
| 产品 | `GET /api/chaipay/{intentNo}/query` | 主动查单，查到已付会补入账 |
| 产品 | `POST /api/chaipay/{intentNo}/close` | 关单 |
| 产品 | `POST /api/chaipay/{intentNo}/refund` | 退款，先退渠道再冲本地账 |
| 产品 | `POST /api/chaipay/notify` | 网关回调入口，应答裸文本 `success` |

公共参数 `app_id / method / charset / version / timestamp / sign_type=RSA2 / sign`；
待签串照支付宝：key 升序、去 `sign` 与 `sign_type`、空值不参与、`k=v` 用 `&` 连。
金额在协议里是「元」字符串，进库统一转最小单位，换算只在 `ChaipaySign.toMajor/toMinor` 一处。

### 三个真正会踩的坑

1. **通知幂等不能用「已支付」判**。网关先把交易置 `TRADE_SUCCESS` 再发通知，
   如果商户拿 `paid` 判重，第一条通知就会被当成重复而丢弃，钱永远不入账。
   所以交易单上单独有 `applied`，表示「商户侧已入账」。
2. **同一库两个角色不能都插交易单**。网关落库是主，产品侧只读。早期两边都插，
   同一个 `out_trade_no` 撞唯一键，预下单直接失败。
3. **GET 下载账单的签名要自己编码**。Base64 里的 `+`、`/`、`=` 交给 RestClient 的 URI 模板
   会被二次编码（`%2B` → `%252B`），网关验签必失败。最后是用 `URLEncoder` 编好再 `URI.create` 直发。

### 接进 HIS 收费台

HIS 那边（`E:\work_source\his_cslk`）新增码值 `PayChannelEnum.CHAIPAY=4`、
`PaymentMethodEnum.CHAIPAY=8`，实现 `ChaipayChannelService`（与 `AlipayChannelService` 同契约）。
`QrPayServiceImpl.cashierChannel()` 在开关打开时优先返回 CHAIPAY，出码走 chaipay 预下单，
`settleFromChannel` 与 `confirmByChaipayNotify` 负责到账与回调。

回调四道闸：验签 + `app_id` 匹配 → `trade_status=TRADE_SUCCESS` → 单号归属与渠道正确 →
金额与建单金额逐分比对 → `confirmPaid` 幂等入账 → 记账出票。任一不过回 `failure`，网关退避重试。

HIS 侧配置在 `his-web/src/main/resources/application.yml` 的 `pay.chaipay` 段：
网关地址、appId、两把密钥、回调地址、结算币种（人民币场景固定 `CNY`）。

## 五、跑起来

环境：JDK 21、Node 18+。项目自带 Maven 3.9.9（系统自带的 3.2.5 构建不了 Boot 3）。

```powershell
# 后端：目录跟 HIS 一样，源码在 source\back_end，前端的在 source\front
cd E:\work_source\his_cslk\chaipay\source\back_end
..\..\.tools\apache-maven-3.9.9\bin\mvn.cmd -DskipTests package
cd corridor-web
java -jar target\corridor-web-1.0.0.jar

# 前端，端口 5176，/api 与 /openapi 都代理到 8099
cd ..\front
npm install
npm run dev
```

打包前先停掉正在跑的 java：Windows 会锁住 jar，repackage 写不进去。

- 运营台：http://localhost:5176
- Swagger：http://localhost:8099/swagger-ui.html
- H2 控制台：http://localhost:8099/h2-console（JDBC URL 见 `source/back_end/corridor-web/src/main/resources/application.yml`）

数据库是 H2 文件库，落在 `source/back_end/corridor-web/data/`。删掉这个目录就是全新环境，启动会自动建表并灌种子数据。
注意：枚举值变更（例如新增 attempt 状态）时 H2 的 check 约束不会随 `ddl-auto=update` 扩展，得删库重建。

### 演示脚本

```powershell
pwsh -File scripts\demo.ps1
```

脚本按七幕跑，每幕都有断言，最后打印「全部 N 项检查通过」，当前是 31 项。可以对着屏幕讲，也可以当回归用。

1. **幂等**：同 key 重发回放同一 intentNo，改金额 409
2. **超时未知**：未查证前 retry 被拦，查证后落到终态
3. **换通道重试**：首个通道拒绝，重试换通道，intentNo 不变
4. **清算对账**：出批次、跑对账、三类差错、人工核实
5. **退款拒付**：部分退款 + 拒付败诉，反向分录后试算仍平
6. **锁汇**：报价、换算、点差计算
7. **chaipay**：预下单 → 模拟付款 → 通知入账 → 部分退款 → 拉账单核对 tradeNo
8. **支付账户**：造数开户 → 回调重放只入账一次 → 12 并发扣 10 笔余额 → 提现退票回退 → 四面全平

同一天重复跑第 4 幕不会重复出批次，会出带序号的补批，所以脚本可以反复执行。

---

## 六、如果面试只给十分钟

按这个顺序讲，每段一句话，能撑住追问：

1. **架构选择**：单应用分模块，因为支付的核心是事务边界而不是服务边界。
2. **intent / attempt 分离**：重试不动 intentNo，attempt 记录每次通道交互，支付状态机和渠道状态机解耦。
3. **幂等三层**：唯一索引防并发、指纹防改单、响应回放防重复扣款。
4. **超时未知**：`TIMEOUT_UNKNOWN` 独立状态，未决期间禁止重试，必须先向渠道查证。
5. **账本**：双分录只追加，余额是汇总出来的，捕获时四笔分录借贷必平，试算平衡接口兜底。
6. **对账**：三方比对，差错分类不自动抹平，人工核实留痕。
7. **取舍**：不堆微服务、不上 Kafka、不用 ML 路由，因为讲不清细节的技术不如不讲。
8. **chaipay 与 HIS**：自己实现一套开放平台（appId / RSA2 / 异步通知 / 查单兜底 / 对账单），
   再把它接进 HIS 收费台当第四个扫码渠道；讲的是「作为商户接别人」和「作为平台被接」两套视角。

常见的追问和答法写在 `docs/interview.md`。

---

## 七、目录

```
chaipay/
├── source/
│   ├── back_end/                    Maven 聚合根（Java 21 / Boot 3.3.6）
│   │   ├── pom.xml
│   │   ├── corridor-core-common/    ApiResult、BizException、枚举、金额工具、outbox
│   │   ├── corridor-core-spi/       PaymentProductPort：产品模块调支付核心的唯一入口
│   │   ├── corridor-ms-merchant/    商户与费率
│   │   ├── corridor-ms-fx/          汇率、报价、锁汇、币种小数位
│   │   ├── corridor-ms-channel/     通道模型 + adapter/（三个模拟实现 + Stripe 骨架）
│   │   ├── corridor-ms-ledger/      双分录账本
│   │   ├── corridor-ms-payment/     intent/attempt/refund 状态机、幂等、路由、风控
│   │   ├── corridor-ms-chaipay/     类支付宝开放平台
│   │   │   ├── gateway/             开放平台接口、收银台、通知重试
│   │   │   ├── client/              商户侧客户端（签名、验签）
│   │   │   ├── account/             支付账户：余额、充值、提现、冻结、对账、场景剧本
│   │   │   ├── service/             产品编排（下单/查/关/退/账单）
│   │   │   └── support/             RSA2 待签串、元分换算
│   │   ├── corridor-ms-settlement/  清算批次、补批
│   │   ├── corridor-ms-dispute/     拒付生命周期
│   │   ├── corridor-ms-platform/    运营指标、模拟流量、种子数据
│   │   └── corridor-web/            启动模块 + application.yml + data/
│   └── front/                       Vue 3 + Vite + Element Plus
│       └── src/
│           ├── api/                 request.js + 每个业务域一个模块
│           ├── lib/                 金额/时间/状态字典
│           ├── router/              index.js + guard.js
│           └── views/               每个业务域一个目录 + index.vue（含 chaipay、accounts）
├── scripts/demo.ps1                 八幕演示脚本
├── .keys/                           chaipay 两对 RSA 密钥（演示用）
├── .tools/                          项目自带 Maven（不进版本库）
└── docs/                            账务说明、面试问答
```

模块依赖是单向的：`common ← 无`，业务模块各自依赖 `common`；`payment` 再依赖
`merchant + fx + channel + ledger + spi`；`chaipay` 只依赖 `common + spi`，不依赖 `payment`；
`platform` 汇总所有模块，`web` 依赖所有模块并负责启动。

---

## 八、已知边界

写在明面上，免得被问到时现编：

- **渠道是模拟的**。成功率和延迟由 attemptNo 做确定性散列算出来，同一笔重放结果一致。
  Stripe 适配器只有骨架，没有真实签名和证书。
- **清算是同步跑批**。真实系统是 T+1 定时任务 + 文件交换，这里用接口手动触发，
  批次状态直接置 PAID，没有"已出账待打款"的中间态。
- **没有做分账和代付**。跨境里这两块很重（平台抽佣、多商户结算），但会把范围撑爆。
- **风控是规则不是模型**。金额阈值、国家黑名单、卡 BIN 频次，够演示拦截逻辑，谈不上策略。
- **chaipay 是同库两个角色**。网关和商户共用一个 H2，靠「网关落库、产品只读」划清写入边界；
  真实部署必须拆成两个库、两个应用，这里是为了让一条链路能在一台机器上讲完。
- **chaipay 只做扫码付**。没有 APP 调起、没有免密代扣、没有分账；HIS 的小程序统一下单那一支
  明确返回不支持，而不是给假参数。
- **单机单库**。并发和分片没验证过，真要上量，先按商户分库，再考虑读写分离。

---

## 九、支付账户：余额这一块最容易出事

扫码付走的是「钱从银行卡直接到平台」，账户体系走的是「钱先存在平台，再慢慢花」。
后者的风险全在内部：余额到底准不准、并发会不会重复扣、回调重放会不会加两次钱。
这一块单独做在 `corridor-ms-chaipay/account`，共四张表：

| 表 | 作用 | 关键约束 |
|---|---|---|
| `pay_account` | 账户当前余额 | 可用 + 冻结，金额为 long 分 |
| `pay_account_txn` | 只追加的账户流水 | 每笔带「变动后余额」，对账能定位到具体一笔 |
| `pay_recharge_order` | 充值单 | `PENDING → SUCCESS/CLOSED`，30 分钟过期 |
| `pay_withdraw_order` | 提现单 | 受理时本金进冻结，T+1 到账 |

### 四条口径，先定死再写代码

1. **余额是缓存，流水才是账**。`available_minor` 可以改，但每次改都必须同时插一条流水；
   对账永远以流水净额为准，差额只能靠反向流水纠正，不许直接 update 余额。
2. **扣钱用带条件的 UPDATE，不用先查再改**。`update ... set available = available - ? where available >= ?`，
   返回 0 就是余额不足。两个请求同时读到 100 都想扣 100，行锁保证只有一个能成功。
3. **回调幂等靠状态 CAS**。`update ... set status='SUCCESS' where status='PENDING' and expire_at > now`，
   拿到 1 才加钱，拿到 0 就当已处理直接回成功——报错会让渠道一直重试。
4. **手续费先收后退**。提现受理时确认收入，出款失败时反向冲回，账上不留没有依据的收入。

### 四面：对账对的是什么

| 面 | 比什么 | 不平说明什么 |
|---|---|---|
| 业务账 | 账户余额 = 流水净额 | 有人绕过流水改了余额，或流水写失败但事务提交了 |
| 会计账 | 账本负债余额 = 账户余额 | 资金动作漏了记账，或记错方向 |
| 单据 | 充值成功单合计 = 入金流水合计 | 有单没入账（回调丢了），或有入账没单（凭空加钱） |
| 渠道 | 提现成功单合计 = 出款流水，且每笔都有渠道流水号 | 银行回执没回来就销了账 |

接口在 `GET /api/chaipay/account-tools/recon`，返回每一笔差异的账户、四个金额和差异说明，
不做自动抹平——差异是查出来的，不是平掉的。

### 演示时怎么讲

页面上「场景剧本」下拉直接跑四个剧本，跑完的结果弹窗里就是对照数字：

- **并发扣款**：余额只够 10 笔，同时发 12 笔 → 成功 10、被拒 2、余额正好 0。
  讲的是「条件更新把判断和扣减压进一条 SQL」，比分布式锁便宜，也不会被锁超时拖死。
- **回调重放**：同一张充值单确认 5 次、同一订单支付 3 次 → 入账流水 1 条、扣款流水 1 条。
  讲的是「幂等键 + 状态 CAS」，不是靠查一遍再判断。
- **提现失败**：受理 → 银行退票 → 本金和手续费都回可用，余额回到受理前。
  讲的是「在途资金必须放冻结，不能在受理时直接扣掉」。
- **四面全平**：账户合计 = 账本负债 = 流水净额；备付金 = 账户余额 + 手续费收入 + 商户待清算。
  讲的是「余额、流水、账本、单据四个来源互相验证」。

### 三个坑，都是这轮真踩出来的

1. **H2 的 check 约束不跟 ddl-auto 走**。给 `LedgerBizType` 加了 `ACCOUNT_RECHARGE` 之后，
   建表时生成的 `check (biz_type in (...))` 还钉在老库文件里，插新值直接约束冲突。
   处理是启动后从 `INFORMATION_SCHEMA` 找到该列的约束并 drop（`LedgerSchemaPatch`），
   生产环境应该出迁移脚本，不能这么干。
2. **账本余额口径是「借 - 贷」**，负债和收入科目贷方为正，直接展示会是负数。
   `AccountLedger` 里对负债、收入、待清算统一取反，否则对账页面天天报「余额与账本不符」。
3. **并发首次记账会撞科目唯一键**。两个线程同时发现科目不存在、同时 insert，一个必然失败。
   所以启动时把平台自有科目（备付金、商户待清算、手续费收入）先建出来。

### 边界

- **没有真实银行**。充值靠手动调 `confirm` 模拟回调，提现靠 `settle/fail` 模拟回执。
- **没有实名与限额分级**。限额是账户上的两个字段，真实系统要按实名等级、场景、监管要求分档。
- **没有利息与资金池计息**。备付金账户只做加减，不计息、不分账。
- **余额支付还没接进 HIS 收费台**。要不要加 `PaymentMethodEnum` 的码值得跟 HIS 主系统对齐，
  这里先不擅自定码。

如果继续做，下一步是：把清算改成定时任务 + 状态机（PENDING → GENERATED → PAID），
加上分账（一笔交易拆给多个收款方），再把 outbox 的投递端从日志换成真实的 MQ / webhook，
让"账记了但消息没发出去"这种情况真的可控。
