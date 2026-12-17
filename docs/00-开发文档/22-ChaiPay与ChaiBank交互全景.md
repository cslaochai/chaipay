# ChaiPay 与 ChaiBank 交互全景

ChaiBank 一身两角：发卡行 + 清算网络。ChaiPay 是被清算的收单机构。

本文只回答一件事：两边之间现在走了哪些报文，哪些该走还没走。单条链路的时序见 `21-收银台到银行全链路.md`。

## 1 边界

| 能力域 | 归属 | 落点 |
| --- | --- | --- |
| 卡 BIN、持卡人账户、授权决策、3DS2 | ChaiBank 发卡行侧 | `bank/cards/*`、`bank/3ds/*` |
| 清算成员、报文清算、多边轧差、场次、排队、透支额度 | ChaiBank 网络侧 | `bank_participant`、`bank_clearing_message`、`bank_netting_batch`、`bank_clearing_queue` |
| 商户进件、支付意图、清分、结算批、出款、对账、差错 | ChaiPay | `chaipay-ms-payment`、`chaipay-ms-settlement` |

ChaiPay 在 `bank_participant` 中已登记为成员，因此它同时是"收单机构"和"清算参与方"。下面按这两个身份分开看。

## 2 已连通的 15 个调用点

调用方统一是 `ChaiBankClient`，出口为 `chaiBankRestClient`，返回统一信封 `{code,message,data}`，`code≠200` 一律抛业务异常，不把失败当成功往下走。

| # | 身份 | 业务动作 | 端点 | 触发时机 | 幂等键 |
| --- | --- | --- | --- | --- | --- |
| 1 | 收单 | 账户列表 | `GET /api/bank/accounts` | 出款选账户 | — |
| 2 | 收单 | 单账户余额 | `GET /api/bank/accounts/{no}` | 出款前校验 | — |
| 3 | 收单 | 清算入账 | `POST /api/bank/settle/credit` | 结算批确认净额后 | `refNo=batchNo` |
| 4 | 收单 | 提交出款 | `POST /api/bank/payouts` | 商户提现 | `payoutNo` |
| 5 | 收单 | 出款进度 | `GET /api/bank/payouts/{no}` | 出款状态轮询 | — |
| 6 | 收单 | 卡授权 | `POST /api/bank/cards/authorize` | 收银台下单 | `authNo` |
| 7 | 收单 | 3DS1 挑战回填 | `POST /api/bank/cards/auth/{no}/challenge` | 短信口令回传 | `authNo` |
| 8 | 收单 | 3DS2 AReq | `POST /api/bank/3ds/authenticate` | 大额或境外强制认证 | `authNo+deviceChannel` |
| 9 | 收单 | 3DS2 CReq | `POST /api/bank/3ds/challenge` | 挑战码回填 | `transId` |
| 10 | 清算 | 法人列表 | `GET /api/bank/orgs` | 对账按法人出文件 | — |
| 11 | 清算 | 生成对账文件 | `POST /api/bank/recon-files/generate` | 日终对账 | `orgNo+bizDate` |
| 12 | 清算 | 下载对账文件 | `GET /api/bank/recon-files/{no}/download` | 对账解析 | `fileNo` |
| 13 | 收单 | 预授权 | `POST /api/bank/cards/pre-auth` | MANUAL 模式下单 | `attemptNo` |
| 14 | 收单 | 请款 | `POST /api/bank/cards/auth/{authNo}/capture` | 商户显式请款 | `authNo` |
| 15 | 收单 | 撤销 | `POST /api/bank/cards/auth/{authNo}/void` | 授权单关单 | `authNo` |

覆盖的业务线：卡收单授权、日终清算入账、商户出款、银行对账。四条都已跑通，`docs/03-验收脚本/full-chain.ps1` 有断言。

第 13-15 条对应发卡行的两种扣款语义，必须分清：

| 发卡行交易类型 | 端点 | 扣款时点 | Chaipay 对应模式 |
| --- | --- | --- | --- |
| `AUTH` 直接授权 | `/cards/authorize` | 授权那一刻 `cards.spend()` 实扣 | `AUTO`，本地记账即可，**不能再请款** |
| `PRE_AUTH` 预授权 | `/cards/pre-auth` | 请款那一刻才实扣 | `MANUAL`，必须显式请款 |

把 `AUTH` 当预授权请款会被发卡行拒（`该笔不是预授权，不能请款`）；把 `PRE_AUTH` 当 `AUTH` 又会少扣一次钱。这条边界在 `CardAuthService` 里是硬校验，不是约定。

## 3 未接入的能力

ChaiBank 已开放、ChaiPay 未调用。按优先级排。

### P0 业务语义已经断开

| 能力 | 端点 | 现状 | 后果 |
| --- | --- | --- | --- |
| 清算文件下发 | `GET /api/bank/settle/files`、`/files/{no}/content` | 平台 `clearing_file` 自造 | 没有卡组织原始凭证，钱从哪来无从追溯 |
| 文件投递回执 | `POST /api/bank/settle/deliveries/files/{no}`、`/{no}/ack` | 无 | 文件送达没有回执，差错时无法举证 |
| 拒付 | `POST /api/bank/cards/chargebacks`、`/{no}/accept|reject|arbitrate` | 平台自有 `dispute` 模块，与银行不通 | 银行拒付单号在平台查不到，申驳材料银行收不到 |

### P1 清算网络侧看不见 ChaiPay

| 能力 | 端点 | 缺口 |
| --- | --- | --- |
| 清算成员与透支额度 | `GET /api/bank/clearing/participants`、`POST /participants/{no}/overdraft` | 平台不知道自己在清算所的头寸上限，出款无约束 |
| 清算报文 | `GET /api/bank/clearing/messages`、`POST /messages/{msgId}/verify` | 收单清算不产生 pacs.008，轧差池里没有 ChaiPay |
| 场次关闭 | `POST /api/bank/clearing/sessions/{no}/close` | 日切点与平台跑批时点未对齐 |
| 多边轧差 | `POST /api/bank/netting/run`、`/batches/{no}/settle`、`/batches/{no}/items` | ChaiBank 轧差只含银行自发起汇款 |
| 清算签名 | `GET /api/bank/clearing/signing-key`、`/signing-keys/rotate` | 报文无签名校验，只做 JSON 传输 |
| 退票回传 | `GET /api/bank/payouts/{no}` 状态回查 | 平台 `bank_return` 靠文件，不靠接口 |

### P2 可演示但非必需

| 能力 | 端点 | 用途 |
| --- | --- | --- |
| 网络管理 | `POST /api/bank/network/0800`、`/mac/verify`、`/8583/pack`、`/8583/parse` | 链路自检与 MAC 校验，真实收单前置机必做 |
| 汇率与结售汇 | `GET /api/bank/fx/rates`、`POST /api/bank/fx/deals` | 平台汇率目前不来自银行 |
| 营业日 | `GET /api/bank/business-date/history`、`POST /business-date/cut` | 日切联动 |
| 差错工单 | `GET /api/bank/tickets`、`/tickets/{no}/resolve` | 与平台差错处理打通 |
| 账户冻结 | `GET /api/bank/freezes`、`POST /freezes/{no}/release` | 司法冻结同步 |
| 合规报送 | `GET /api/bank/compliance/reports` | 大额与可疑交易 |
| 证书 | `GET /api/portal/pki/certs`、`/api/portal/partner-keys` | 合作方密钥轮换 |

## 4 三处语义断层

不是"少写了一个接口"，是两边各自都记了账，但记的不是同一件事。

**卡授权（已打通）**。原先 MANUAL 模式也调 `/cards/authorize`，而发卡行那侧的 `AUTH` 是授权即扣款，于是出现"银行已扣钱、平台停在 AUTHORIZED 等手动请款"的错位；撤销时银行按 `AUTH` 整笔冲正退款，平台却只把本地状态改成 `CANCELED`，两边各走各的。现在按交易类型分流：`AUTO` 走 `AUTH` + 本地记账，`MANUAL` 走 `PRE_AUTH`；请款、撤销都先回发卡行确认，确认不过就不落账，事务回滚到授权态。

**拒付**。平台 `chargeback_lifecycle` 与银行 `card_chargeback` 是两套号、两套状态机。银行发起拒付后，平台只能靠对账文件被动发现，七天答复期从文件到达才开始算，已经晚了一步。

**清算文件**。平台的 `clearing_file` 是自己生成的，银行的 `settle/files` 才是卡组织下发的原始凭证。缺了"下发-投递-回执"三段，账能平但证不成链，审计时无法证明净额的来源。

## 5 补齐顺序

1. ~~卡授权生命周期~~：已完成。`pre-auth` / `capture` / `void` 三条接上，`PaymentService` 按 `captureMode` 分流，请款失败回滚到 `AUTHORIZED` 不落账。
2. 清算文件换源：`clearing_file` 改由 `/api/bank/settle/files` 拉取，文件号落库，`file_type+biz_date` 做唯一键。
3. 拒付对接：银行拒付单号写入 `chargeback_lifecycle`，`accept/reject/arbitrate` 三个动作直接代理到银行。
4. 清算参与：结算批确认后上送一笔净额清算指令，让 ChaiBank 的 `bank_netting_item` 里出现 ChaiPay。
5. 额度约束：出款前读 `participants/{no}/overdraft`，超限直接拦，不再靠事后对账发现。

前三条做完，链路才从"能演示"变成"能举证"。后两条做完，ChaiBank 的清算视图才真正包含 ChaiPay。

## 6 验证标准

| 项 | 通过标准 |
| --- | --- |
| 请款 | 平台 `CAPTURED` 时，银行 `cards/auths` 同 `authNo` 状态为请款完成 |
| 清算文件 | 平台 `clearing_file.file_no` 能在银行 `settle/files` 查到同名文件 |
| 回执 | `deliveries` 状态从 `SENT` 推进到 `ACKED` |
| 拒付 | 银行 `chargebacks` 单号在平台 `chargeback_lifecycle` 可查，状态一致 |
| 轧差 | `netting/batches/{no}/items` 含 `participantNo=ChaiPay` 的净额行 |
