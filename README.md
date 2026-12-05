# chaipay 汇道

跨境支付编排与清算平台，单机可跑，渠道为模拟实现。包含三块内容：

- **支付平台**：收单、授权、请款、退款、拒付、清算、三方对账，双分录账本记账
- **chaipay 开放平台**：类支付宝的扫码支付网关，appId、RSA2 签名、异步通知、收银台、对账单
- **支付账户**：余额、充值、提现、冻结、余额支付，四面账户核对

同时作为商户接入 HIS 项目的收费台，作为第四个扫码支付渠道。

## 技术栈

| 项 | 值 |
|---|---|
| 后端 | Java 21、Spring Boot 3.3.6、Spring Data JPA、H2 文件库 |
| 前端 | Vue 3、Vite 5、Element Plus |
| 端口 | 后端 8099，前端 5176 |
| 数据 | 21 张表，金额统一 `long` 分 |

## 模块

| 模块 | 内容 |
|---|---|
| `corridor-core-common` | 统一返回、异常处理、枚举、金额工具、outbox 事件 |
| `corridor-core-spi` | `PaymentProductPort`，产品模块调支付核心的端口 |
| `corridor-ms-merchant` | 商户与费率 |
| `corridor-ms-fx` | 汇率报价、锁汇、币种小数位 |
| `corridor-ms-channel` | 通道模型与适配层，三个模拟渠道 + Stripe 骨架 |
| `corridor-ms-ledger` | 双分录账本、科目、试算平衡 |
| `corridor-ms-payment` | intent / attempt / refund 状态机、幂等、路由、风控 |
| `corridor-ms-chaipay` | 开放平台网关、商户客户端、产品编排、支付账户 |
| `corridor-ms-settlement` | 清算批次、补批 |
| `corridor-ms-dispute` | 拒付流程 |
| `corridor-ms-platform` | 运营指标、模拟流量、种子数据 |
| `corridor-web` | 启动模块与配置 |

## 目录

```
chaipay/
├── source/
│   ├── back_end/            Maven 聚合根，12 个模块
│   └── front/               Vue 3 运营台
└── docs/
    ├── 00-开发文档/         账务说明、设计问答、跨境支付业务
    ├── 01-初始化DDL/        建表基线，6 个 SQL 共 21 张表
    └── 02-铺底基础数据/     商户与通道的铺底 SQL
```

## 跨境支付业务

本项目按跨境收单的真实链路建模，业务口径如下：

- **参与方**：消费者、商户、收单机构（本项目扮演的角色）、卡组织、发卡行与合作银行
- **四段时序**：3DS 认证 → 授权（秒级，只冻结额度）→ 清算（日切批量交换明细、算净额）→ 结算（T+1~T+3 划付，扣费后给商户入账）
- **费用结构**：交换费、卡组织费、收单加价、跨境与换汇费、拒付费；商户拿到的是扣费后的净额
- **币种**：交易币种、清算币种、结算币种可能各不相同，涉及换汇、DCC 与锁汇
- **本地支付方式**：钱包、实时银行转账、直扣、先买后付、现金凭证，各市场主流方式不同（Pix、UPI、PayNow、iDEAL 等）
- **拒付**：持卡人发起争议，走调单、举证、裁决，败诉方资金退回并被收拒付费
- **合规**：支付业务许可、外汇名录登记与 PIA 备付金账户、单笔限额、T+1 结售汇、真实性审核、AML/KYC、PCI DSS、3DS

业务细节、各市场支付方式对照以及和本项目模块/表的映射，见 [docs/00-开发文档/03-跨境支付业务.md](docs/00-开发文档/03-跨境支付业务.md)。

## 功能

- **支付主链路**：下单 → 风控 → 路由 → 授权 → 请款 → 清算 → 对账，支持撤销、部分/全额退款、拒付
- **幂等**：商户号 + 幂等键唯一约束，请求指纹比对，重复请求回放上次响应
- **路由**：通道状态、币种、国家等硬条件过滤，再按成功率/成本/优先级打分，决策原因落库
- **账本**：双分录只追加，余额由分录汇总，试算平衡校验借贷相等
- **清算与对账**：按渠道与币种出批次，内部流水、渠道回单、清算批次三方比对，差错只标记不抹平
- **chaipay 网关**：预下单、查单、关单、退款、收银台、异步通知、CSV 对账单下载
- **支付账户**：开户、充值单、提现单、冻结/解冻、余额支付，账户余额与流水、账本、单据、渠道四面对账
- **运营台**：交易、通道、清算、对账、拒付、账本、chaipay、支付账户各一页，另有指标看板与模拟流量

## 接口

| 前缀 | 说明 |
|---|---|
| `/api/payments` | 下单、查询、重试、确认、撤销、退款 |
| `/api/ledger` | 科目、分录、试算平衡 |
| `/api/merchants`、`/api/fx`、`/api/channels` | 商户、汇率、通道 |
| `/api/settlements`、`/api/recon`、`/api/disputes` | 清算、对账、拒付 |
| `/api/dashboard`、`/api/simulation` | 指标、模拟流量 |
| `/api/chaipay` | 预下单、查单、关单、退款、通知 |
| `/api/chaipay/accounts`、`/recharges`、`/withdraws`、`/account-tools` | 账户、充值、提现、四面核对 |
| `/openapi/chaipay/*` | 开放平台网关：交易、收银台、账单下载 |

Swagger：`http://localhost:8099/swagger-ui.html`

## 运行

环境 JDK 21、Node 18+。打包用 IDEA 自带的 Maven 3.9.9（Maven 面板 `clean → package`）。

```powershell
# 后端，工作目录必须在 corridor-web（H2 用相对路径 ./data/corridor）
cd source\back_end\corridor-web
java -jar target\corridor-web-1.0.0.jar

# 前端
cd source\front
npm install
npm run dev
```

- 运营台 http://localhost:5176
- 后端 http://localhost:8099
- H2 控制台 http://localhost:8099/h2-console

数据库为 H2 文件库，位于 `source/back_end/corridor-web/data/`。启动时自动建表补列，空库会灌入商户、通道与基础数据；删掉 `data/` 即重置。需要显式初始化时按顺序执行 `docs/01-初始化DDL` 的 6 个 SQL，再导入 `docs/02-铺底基础数据` 中的种子数据。

## 已知限制

- 渠道为模拟实现，成功率与延迟按 `attemptNo` 确定性散列生成；Stripe 适配器只有骨架
- 清算为同步触发，批次直接置 `PAID`，无「已出账待打款」中间态；未做分账、代付
- chaipay 只做扫码付，无 APP 调起与免密代扣
- 支付账户无实名与限额分级，备付金不计息
- 网关与商户共用同一库，靠写入边界区分角色；单机单库，未做分库分表
