<p align="center">
  <img src="source/front/public/brand/logo.svg" alt="ChaiPay 财付宝" width="72" height="72" />
</p>

<h1 align="center">chaipay 财付宝</h1>

<p align="center">跨境支付编排与清算平台，单机可跑</p>

<p align="center">
  <img alt="Java" src="https://img.shields.io/badge/Java-21-orange.svg">
  <img alt="Spring Boot" src="https://img.shields.io/badge/Spring%20Boot-3.3.6-6DB33F.svg">
  <img alt="Vue" src="https://img.shields.io/badge/Vue-3.5-42B883.svg">
  <img alt="MySQL" src="https://img.shields.io/badge/MySQL-8-4479A1.svg">
  <img alt="Vite" src="https://img.shields.io/badge/Vite-5-646CFF.svg">
  <img alt="License" src="https://img.shields.io/badge/License-Private-lightgrey.svg">
</p>

<p align="center">
  <a href="#项目简介">简介</a> ·
  <a href="#功能模块">功能模块</a> ·
  <a href="#技术栈">技术栈</a> ·
  <a href="#系统架构">架构</a> ·
  <a href="#目录结构">目录</a> ·
  <a href="#快速开始">快速开始</a> ·
  <a href="#配置说明">配置</a> ·
  <a href="#文档">文档</a> ·
  <a href="#联系与许可">联系</a>
</p>

## 项目简介

chaipay 是跨境支付编排与清算平台，覆盖收单、授权、请款、退款、拒付、清算、三方对账与结算，双分录账本记账；自带一套类支付宝的开放平台（appId、RSA2 签名、异步通知、收银台、对账单）与支付账户体系。

渠道适配层为内置实现，可替换为真实收单行与银行接口。项目同时以商户身份接入 HIS 收费台，作为第四个扫码支付渠道。

| 维度 | 当前代码基线（2026-12-28） |
|---|---|
| 后端 | 14 个 Maven 模块，模块化单体、MyBatis-Plus，单一可部署单元 |
| 运营台 | 45 个路由；另有独立商户中心（6 个页面） |
| 数据库 | MySQL 8，42 个 DDL 脚本 / 353 张表；其中 89 张已接实体，264 张仅有表结构 |
| 接口 | 认证、支付、退款、风控、账本、商户、代理、汇率、通道、计费、清结算、对账、拒付、通知、支付账户、开放平台 |

> 当前唯一缺口清单与分期依据为 [CP-DOC-201 跨境与国内结算功能差距与扩展规划](docs/00-开发文档/23-跨境与国内结算功能差距与扩展规划.md)。6 册 Word 保留原始设计基线，不再作为代码现状的唯一依据。项目定位已确认为**生产上线**方向（D-01），按四期路线图推进；当前仅完成一期"口径统一与断链修复"，仍为演示教学级仿真，不具备承接真实资金的条件，生产化硬前置见该文档 §6.1。

## 功能模块

**支付主链路**：下单 → 风控 → 路由 → 授权 → 请款 → 清算 → 对账，支持撤销、部分/全额退款、拒付。意图与尝试分离，重试只新增尝试，意图号对商户恒定。

**幂等与路由**：商户号 + 幂等键唯一约束，请求指纹比对，重复请求回放上次响应；通道按状态、币种、国家硬过滤，再按成功率、成本、优先级打分，决策原因落库。

**账本与对账**：双分录只追加，余额由分录汇总，试算平衡校验借贷相等；内部流水、渠道回单、清算批次三方比对，差错只标记不抹平。

**清结算与出款**：按日切出清算批次，支持补批与净额汇总、出款审批、保证金与中间态管理，拒付资金反向冲回；结算单生成后由出款单据驱动打款。

**开放平台**：预下单、查单、关单、退款、收银台、异步通知、CSV 对账单下载。appId + RSA2 签名接入，通知失败按退避重投，outbox 事件可单条补偿。

**周边业务**：已具备订阅代扣、分账、商户进件与 KYC、名单筛查、涉外申报页面、结算保证金、代理分佣、差错工单和银行对账文件等实现；具体闭环程度以 CP-DOC-201 为准。

**支付账户**：开户、充值单、提现单、冻结/解冻、余额支付，账户余额与流水、账本、单据、渠道四面对账。

**认证与权限**：账号密码登录、图形验证码、Bearer 令牌、角色与按钮级权限（`perm`）、登录日志；四个角色各铺若干账号，登录名取姓名全拼，初始口令统一 `admin123`，登录页「一键登录」可查看完整清单；演示阶段 `chaipay.auth.demo-full-access` 放开全部菜单与按钮。

**资金流向地图与运营台**：全球跨境结算流向、国内支付流转两张自绘图表，按轮询刷新；运营台另附流量生成与全链路铺底，用于造数与联调。

## 技术栈

### 后端

| 技术 | 版本 | 用途 |
|---|---|---|
| Java | 21 | 运行时 |
| Spring Boot | 3.3.6 | 容器与自动装配，端口 8099 |
| MyBatis-Plus | 3.5.7 | 实体映射与查询，`BaseMapper` + `LambdaQueryWrapper`；雪花主键使用 `ASSIGN_ID` |
| Spring Security + JJWT | 随 Boot | 登录鉴权，令牌放 `Authorization: Bearer` |
| MySQL | 8 | 库 `chaipay`，与 HIS 同实例、独立 schema |
| springdoc-openapi | 随 Boot | Swagger UI，`/swagger-ui.html` |
| Lombok | 随 Boot | 实体样板代码 |

### 前端

| 技术 | 版本 | 用途 |
|---|---|---|
| Vue | 3.5 | 组合式 API + `<script setup>` |
| Vite | 5.4 | 开发服务器 5176，按需编译 |
| Element Plus | 2.9 | 表格、表单、弹窗、菜单 |
| vue-router | 4.5 | hash 路由，运营台 45 个路由，含登录守卫与权限过滤 |
| axios | 1.7 | 统一请求封装，自动带令牌，401 跳登录 |
| ECharts | 6.1 | 资金流向地图与运行总览图表 |

### 数据

| 项 | 口径 |
|---|---|
| 表数量 | 42 个 DDL 脚本 / 353 张表，按支付、商户、账务、清结算、对账、风控、合规、外汇、开放平台、运营、报表等领域分篇；实体覆盖度以 CP-DOC-201 附录 A 为准 |
| 主键 | `bigint` 雪花号，应用侧生成，列上不带 `AUTO_INCREMENT` |
| 金额 | `bigint` 分，不用小数；汇率 `decimal(18,6)` |
| 枚举 | 落 `varchar`，不建 MySQL 原生 `ENUM` |
| 字符集 | `utf8mb4` / `utf8mb4_0900_ai_ci`，引擎 `InnoDB` |

## 系统架构

后端是 14 个模块的模块化单体，单进程部署，按既有模块边界组织代码与数据访问。

| 模块 | 职责 |
|---|---|
| core-common | 统一返回、异常处理、枚举、金额工具、outbox 事件、雪花发号器 |
| core-spi | `PaymentProductPort`，产品模块调支付核心的端口 |
| ms-auth | 登录认证、用户、角色与权限 |
| ms-merchant / ms-agent | 商户、进件/KYC、费率、代理与分佣 |
| ms-payment | intent / attempt / refund 状态机、幂等、路由、风控 |
| ms-channel | 通道模型、ChaiBank 与内置通道适配、Stripe 骨架 |
| ms-ledger | 双分录账本、科目、试算平衡 |
| ms-fx / ms-fee | 汇率报价与锁汇、计费与手续费 |
| ms-open | 开放平台网关、商户客户端、产品编排、支付账户、通知重投 |
| ms-settlement | 清算、对账、结算、出款、分账、保证金与差错 |
| ms-dispute | 拒付、举证与争议流程 |
| ms-platform | 运行指标、审计、资金流向、商户中心、流量生成与铺底 |
| web | 启动模块、配置与全模块装配 |

一笔钱走过的顺序：`payment` 建意图并做幂等与风控 → `channel` 路由并扣款 → `ledger` 记双分录 → `settlement` 日切出批次并三方对账 → `open` 回写商户通知。

## 目录结构

```
chaipay/
├── source/
│   ├── back_end/                Maven 聚合根，14 个模块
│   │   ├── chaipay-core-common/
│   │   ├── chaipay-core-spi/
│   │   ├── chaipay-ms-*/
│   │   └── chaipay-web/         启动模块，端口 8099
│   ├── front/                   Vue 3 运营台，端口 5176
│   └── merchant-front/          Vue 3 商户中心，端口 5177
└── docs/
    ├── 00-开发文档/             6 册 Word、补充专题文档与 CP-DOC-201 扩展规划
    ├── 01-初始化DDL/            42 个 DDL 脚本，353 张表
    └── 02-铺底基础数据/         通道 15 条、商户 20001 家（含 HIS 接入的长沙市麓康医院）、商户通道账户 23920 条、账号 47 个（平台 29 / 商户 15 / 代理 3）、跨境主体 12 个、走廊 38 条、走廊规则 49 条
```

## 快速开始

环境：JDK 21、Maven 3.6+、Node 18+、MySQL 8。

```powershell
# 1. 建库建表：空库按 docs/01-初始化DDL 下文件编号顺序执行（00 建库，01 → 14、20 → 34 建表）

# 2. 后端
cd source\back_end\chaipay-web
java -jar target\chaipay-web-1.0.0.jar

# 3. 前端
cd source\front
npm install
npm run dev
```

| 入口 | 地址 |
|---|---|
| 运营台 | http://localhost:5176 |
| 后端 | http://localhost:8099 |
| Swagger | http://localhost:8099/swagger-ui.html |

持久层为 MyBatis-Plus，**不自动建表**：先执行 `docs/01-初始化DDL/00-建库.sql` 及其后各脚本建 schema 与表，再启动服务；`SeedData`、`AuthSeedData` 等初始化器在启动时灌入商户、通道、科目、费率与管理员账号。DDL 脚本用于首次建库与已有库对齐。

启动后可跑只读冒烟验证本期改动：`powershell -ExecutionPolicy Bypass -File docs\03-验收脚本\phase1-smoke.ps1`（10 条 PASS/FAIL），详见 [CP-DOC-204](docs/00-开发文档/26-一期改动说明与验收指南.md)。

## 配置说明

主配置 `source/back_end/chaipay-web/src/main/resources/application.yml` 只放**非敏感项与环境变量占位**，仓库与构建产物中不含任何密钥、口令：

- **本机开发**：把敏感值放在用户目录 `~/.chaipay/application-local.yml`，由 `spring.config.import` 在启动时引入。该文件已被 `.gitignore` 忽略，且不在 `resources/` 下，不会打进 jar。
- **其他环境**：直接用下表同名环境变量注入，不需要 local 文件；local 文件优先级高于主配置占位。
- **缺参即失败**：启动时 `RequiredConfigValidator` 会一次性列出所有缺失的必需配置键与修复提示，不使用兜底默认密钥。

| 环境变量 | 对应配置键 | 说明 |
|---|---|---|
| `CHAIPAY_DB_URL` / `CHAIPAY_DB_USERNAME` / `CHAIPAY_DB_PASSWORD` | `spring.datasource.*` | MySQL 连接，必需 |
| `CHAIPAY_JWT_SECRET` | `chaipay.auth.jwt-secret` | 至少 32 字节，必需 |
| `CHAIPAY_APP_PRIVATE_KEY` | `chaipay.app-private-key` | 商户侧签名私钥（PKCS8 Base64），必需 |
| `CHAIPAY_PUBLIC_KEY` | `chaipay.chaipay-public-key` | 商户侧验签用平台公钥，必需 |
| `CHAIPAY_PLATFORM_PRIVATE_KEY` | `chaipay.platform-private-key` | 网关侧签名私钥，必需 |
| `CHAIPAY_APP_PUBLIC_KEY` | `chaipay.app-public-key` | 网关侧验签用商户公钥，必需 |
| `CHAIBANK_SIGN_PRIVATE_KEY` / `CHAIBANK_BANK_PUBLIC_KEY` / `CHAIBANK_CLIENT_*` | `chaibank.*` | 银行机机签名与证书，未上证书体系时可留空，不伪造成功 |
| `CHAIPAY_SIM_ENABLED` / `CHAIPAY_MOCK_LATENCY` | `chaipay.sim` / `chaipay.mock` | 仿真节拍与上游时延，演示默认开，生产置 `false` |
| `CHAIPAY_DEMO_LOGIN` / `CHAIPAY_CAPTCHA_REVEAL` / `CHAIPAY_DEMO_FULL_ACCESS` | `chaipay.auth.*` | 体验账号开关，上线前均置 `false` |
| `CHAIPAY_OPENAPI_RPM` | `chaipay.openapi.rate-limit.per-minute` | 开放网关按 appId 限流，默认 600 |
| `CHAIPAY_REFUND_APPROVE_CNY` / `CHAIPAY_REFUND_PENDING_EXPIRE_HOURS` | `chaipay.refund.*` | 代客退款复核线与待复核存活时限 |
| `CHAIPAY_WORKER_ID` | `chaipay.snowflake.worker-id` | 雪花机器号，默认 0 |

| 固定项 | 值 | 说明 |
|---|---|---|
| `server.port` | 8099 | 后端端口 |
| `spring.jackson.time-zone` | `Asia/Shanghai` | 时间统一东八区 |
| `mybatis-plus.global-config.db-config.id-type` | `assign_id` | 主键统一雪花号 |
| `management.endpoints.web.exposure.include` | health,info,prometheus,metrics | 探针与指标端点 |

前端开发代理见 `source/front/vite.config.js`，`/api` 与 `/openapi` 转发到 8099。

## 文档

| 文档 | 内容 |
|---|---|
| [详细设计说明书](docs/00-开发文档/101-详细设计说明书.docx) | 82 页、101 张表：类与方法级设计，覆盖支付、通道、账务、清结算、对账、拒付、汇率、开放平台、账户、前端十个域，含 130 余个接口清单与 14 项缺口 |
| [需求规格说明书](docs/00-开发文档/101-需求规格说明书.docx) | 75 条 FR 编号需求：交易、退款、幂等、路由与通道、风控、账务、清结算出款、对账、拒付、汇率、开放平台、账户、财付宝扫码、运营台、权限、HIS 接入，附验收场景与追溯 |
| [业务架构设计说明书](docs/00-开发文档/102-业务架构设计说明书.docx) | 11 个业务域与模块映射、资金走向、各域内部流程、跨域协作、8 条闭环（含 1 条断链） |
| [概要设计说明书](docs/00-开发文档/104-概要设计说明书.docx) | 分层与运行时、12 模块依赖、数据结构与一致性机制、接口与安全概览、部署、出错处理、遗留风险 |
| [用户需求说明书](docs/00-开发文档/105-用户需求说明书.docx) | 63 条 URS 诉求（角色、优先级、落位）、跨角色共性口径、非功能指标、约束与合规、追溯矩阵与未落位登记 |
| [业务能力与模块全景](docs/00-开发文档/24-业务能力与模块全景.md) | CP-DOC-202：18 个能力域、14 模块职责与依赖边界、能力域→模块→任务映射、接口索引与讲述路径 |
| [系统设计与架构设计](docs/00-开发文档/25-系统设计与架构设计.md) | CP-DOC-203：分层架构与部署视图、8 条核心链路、12 条架构决策、数据模型、清算网络适配层接入规范、合规输出与非功能指标 |
| [一期改动说明与验收指南](docs/00-开发文档/26-一期改动说明与验收指南.md) | CP-DOC-204：本期改了什么（前端零改动）、上手路径、冒烟与 Swagger 两种验收方式、9 条 F 的观察点、新增端点清单、查表 SQL 与数据触发方式 |
| [面试讲述手册：业务全流程与核心表串联](docs/00-开发文档/27-面试讲述手册-业务全流程与核心表串联.md) | CP-DOC-205：一分钟电梯陈述、六段主链逐段「业务重点/技术点/核心表」、核心表串联键、三条旁路、双栈兼容、高频追问答法与讲述红线 |

## 已知限制

- 渠道适配层为内置实现，成功率与延迟按 `attemptNo` 确定性散列生成；Stripe 适配器只有骨架
- 清算为同步触发，批次直接置 `PAID`，无「已出账待打款」中间态；未做分账、代付
- 开放平台只做扫码付，无 APP 调起与免密代扣
- 支付账户无实名与限额分级，备付金不计息
- 网关与商户共用同一库，靠写入边界区分角色；单机单库，未做分库分表
- 353 张表中 89 张已接实体与接口，264 张只有 DDL 与设计文档，实体按「计费 → 凭证 → 出款 → 清算 → 对账 → 申报」顺序接入；差距清单以 [CP-DOC-201](docs/00-开发文档/23-跨境与国内结算功能差距与扩展规划.md) 为唯一事实来源
- 表结构由 `docs/01-初始化DDL/_generator` 的规格文件生成，改字段须改 `spec_*.py` 后重跑 `gen.py`

## 联系与许可

- **作者**：隔壁老柴（GitHub [@cslaochai](https://github.com/cslaochai)）
- **邮箱**：1043188782@qq.com
- **问题反馈**：优先提交 Issue，内部协作者可通过 Gitea 仓库联系
- **License**：私有项目，保留所有权利
