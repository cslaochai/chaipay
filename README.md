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

| 维度 | 现状 |
|---|---|
| 后端 | 12 个 Maven 模块，单一可部署单元 |
| 管理端 | 21 个页面：登录、运行总览、2 张资金流向图、14 个业务页、3 个系统管理页 |
| 数据库 | MySQL 8，336 张表 / 29 个建表脚本，主键统一雪花号 |
| 接口 | 认证、支付、退款、风控、账本、商户、汇率、通道、清结算、对账、拒付、通知、支付账户、资金流向、开放平台 |

## 功能模块

**支付主链路**：下单 → 风控 → 路由 → 授权 → 请款 → 清算 → 对账，支持撤销、部分/全额退款、拒付。意图与尝试分离，重试只新增尝试，意图号对商户恒定。

**幂等与路由**：商户号 + 幂等键唯一约束，请求指纹比对，重复请求回放上次响应；通道按状态、币种、国家硬过滤，再按成功率、成本、优先级打分，决策原因落库。

**账本与对账**：双分录只追加，余额由分录汇总，试算平衡校验借贷相等；内部流水、渠道回单、清算批次三方比对，差错只标记不抹平。

**清结算与出款**：按日切出清算批次，支持补批与净额汇总，拒付资金反向冲回；结算单生成后由出款单据驱动打款。

**开放平台**：预下单、查单、关单、退款、收银台、异步通知、CSV 对账单下载。appId + RSA2 签名接入，通知失败按退避重投，outbox 事件可单条补偿。

**支付账户**：开户、充值单、提现单、冻结/解冻、余额支付，账户余额与流水、账本、单据、渠道四面对账。

**认证与权限**：账号密码登录、图形验证码、Bearer 令牌、角色与按钮级权限（`perm`）、登录日志；四个角色各铺若干账号，登录名取姓名全拼，初始口令统一 `admin123`，登录页「一键登录」可查看完整清单；演示阶段 `chaipay.auth.demo-full-access` 放开全部菜单与按钮。

**资金流向地图与运营台**：全球跨境结算流向、国内支付流转两张自绘图表，按轮询刷新；运营台另附流量生成与全链路铺底，用于造数与联调。

## 技术栈

### 后端

| 技术 | 版本 | 用途 |
|---|---|---|
| Java | 21 | 运行时 |
| Spring Boot | 3.3.6 | 容器与自动装配，端口 8099 |
| Spring Data JPA | 随 Boot | 实体映射与查询，`ddl-auto=update` 只补列 |
| Hibernate | 6.5 | 雪花主键走 `@IdGeneratorType`，枚举按 varchar 落库 |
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
| vue-router | 4.5 | hash 路由，21 个页面，含登录守卫与权限过滤 |
| axios | 1.7 | 统一请求封装，自动带令牌，401 跳登录 |
| ECharts | 6.1 | 资金流向地图与运行总览图表 |

### 数据

| 项 | 口径 |
|---|---|
| 表数量 | 336 张 / 29 个脚本（01 → 14、20 → 34），按支付、商户、账务、清结算、对账、风控、合规、外汇、开放平台、运营、报表等领域分篇 |
| 主键 | `bigint` 雪花号，应用侧生成，列上不带 `AUTO_INCREMENT` |
| 金额 | `bigint` 分，不用小数；汇率 `decimal(18,6)` |
| 枚举 | 落 `varchar`，不建 MySQL 原生 `ENUM` |
| 字符集 | `utf8mb4` / `utf8mb4_0900_ai_ci`，引擎 `InnoDB` |

## 系统架构

后端是 12 个模块的模块化单体，单进程部署，模块之间只走接口、不共享表。

| 模块 | 职责 |
|---|---|
| core-common | 统一返回、异常处理、枚举、金额工具、outbox 事件、雪花发号器 |
| core-spi | `PaymentProductPort`，产品模块调支付核心的端口 |
| ms-payment | intent / attempt / refund 状态机、幂等、路由、风控 |
| ms-channel | 通道模型与适配层，四家内置通道 + Stripe 骨架 |
| ms-ledger | 双分录账本、科目、试算平衡 |
| ms-merchant / ms-fx | 商户费率、汇率报价与锁汇 |
| ms-open | 开放平台网关、商户客户端、产品编排、支付账户、通知重投 |
| ms-settlement / ms-dispute | 清算补批、三方对账、拒付流程 |
| ms-platform | 认证与权限、运行指标、资金流向地图、流量生成与铺底 |
| web | 启动模块与配置 |

一笔钱走过的顺序：`payment` 建意图并做幂等与风控 → `channel` 路由并扣款 → `ledger` 记双分录 → `settlement` 日切出批次并三方对账 → `open` 回写商户通知。

## 目录结构

```
chaipay/
├── source/
│   ├── back_end/                Maven 聚合根，12 个模块
│   │   ├── chaipay-core-common/
│   │   ├── chaipay-core-spi/
│   │   ├── chaipay-ms-*/
│   │   └── chaipay-web/         启动模块，端口 8099
│   └── front/                   Vue 3 运营台，端口 5176
└── docs/
    ├── 00-设计文档/             21 篇 Word：11 篇概要设计 + 10 篇详细设计
    ├── 01-初始化DDL/            建库 + 29 个建表脚本，336 张表
    └── 02-铺底基础数据/         商户与通道铺底 SQL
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

空库首次启动时 `ddl-auto=update` 会补建缺失的表，`SeedData` 与 `AuthSeedData` 自动灌入商户、通道、科目与管理员账号，不必先手跑铺底 SQL；铺底脚本用于已有库对齐或手工初始化。

## 配置说明

配置集中在 `source/back_end/chaipay-web/src/main/resources/application.yml`。

| 配置项 | 值 | 说明 |
|---|---|---|
| `server.port` | 8099 | 后端端口 |
| `spring.datasource.url` | 内网 MySQL 实例的 `chaipay` 库 | 与 HIS 同实例、独立 schema，地址与账号见 `application.yml` |
| `spring.jpa.hibernate.ddl-auto` | `update` | 只补列，不清表 |
| `spring.jpa.properties.hibernate.type.prefer_native_enum_types` | `false` | 枚举落 varchar，新增取值不改表 |
| `spring.jackson.time-zone` | `Asia/Shanghai` | 时间统一东八区 |
| 雪花机器号 | 默认 0 | `-Dchaipay.snowflake.worker-id=N` 或环境变量 `CHAIPAY_WORKER_ID` |
| `chaipay.auth.demo-login` | `true` | 体验账号一键登录（免图形验证码，口令照常校验） |
| `chaipay.auth.demo-full-access` | `true` | 体验账号权限全通，角色只作标识；上线前置 `false` 回归角色授权 |

前端开发代理见 `source/front/vite.config.js`，`/api` 与 `/openapi` 转发到 8099。

## 文档

**概要设计**

| 文档 | 内容 |
|---|---|
| [平台设计](docs/00-设计文档/01-平台设计.docx) | 产业链位置、内部分层、页面组织、资金走向 |
| [账务与对账](docs/00-设计文档/02-账务与对账.docx) | 科目体系、分录生成、试算平衡与对账口径 |
| [跨境支付业务](docs/00-设计文档/03-跨境支付业务.docx) | 四段时序、费用结构、币种与合规、各市场支付方式 |
| [库表设计](docs/00-设计文档/04-库表设计.docx) | 表领域划分、约束与主键口径 |
| [跨境结算业务流程](docs/00-设计文档/05-跨境结算业务流程.docx) | 六段时序、双资金池、一笔 100 美元的数字推演、合规红线 |
| [厂商能力对标](docs/00-设计文档/06-厂商能力对标.docx) | 支付宝/微信跨境/Airwallex 的能力清单与表映射、取舍口径 |
| [库表扩展设计](docs/00-设计文档/07-库表扩展设计.docx) | 第二批 53 张表的用途、六个设计决策、状态机与落代码顺序 |
| [全库表目录](docs/00-设计文档/08-全库表目录.docx) | 336 张表逐个的脚本位置、中文名与一句话用途，按 29 个脚本分节 |
| [第三批表设计说明](docs/00-设计文档/09-第三批表设计说明.docx) | 261 张表的建模思路：一张表对应哪个业务对象、主从表怎么挂、哪些只留骨架 |
| [业务闭环设计](docs/00-设计文档/10-业务闭环设计.docx) | 14 个工位的进出单、100 美元全链落点、七笔录账、三条回环、六条自检 SQL、日切时序 |
| [能力缺口与迭代拆分](docs/00-设计文档/11-能力缺口与迭代拆分.docx) | 现状与目标能力差距、按阶段的迭代项与验收口径 |

**详细设计**（对着代码写，每条结论都能落到类名与方法）

| 文档 | 内容 |
|---|---|
| [详细设计总览](docs/00-设计文档/12-详细设计总览.docx) | 文档地图、模块依赖、REST 与错误码约定、单号前缀、事务边界、定时任务与配置 |
| [支付核心详细设计](docs/00-设计文档/13-支付核心详细设计.docx) | 主表字段、INTENT/ATTEMPT/REFUND 状态机、下单八步时序、幂等、路由、风控、请款与退款 |
| [通道适配详细设计](docs/00-设计文档/14-通道适配详细设计.docx) | SPI 契约、响应四态、通道表与路由的耦合、确定性散列与阈值、接真实渠道的改动点 |
| [账务详细设计](docs/00-设计文档/15-账务详细设计.docx) | 科目编码、分录表与 post 校验、十三处分录生成点、四类业务分录示例、已知缺口 |
| [清算结算与出款详细设计](docs/00-设计文档/16-清算结算与出款详细设计.docx) | 日切与补批、分组与批次号、结算单聚合、出款单五重校验、状态机与结算文件 |
| [对账与差错详细设计](docs/00-设计文档/17-对账与差错详细设计.docx) | 匹配键与逐笔流程、六态差异分类、模拟注入规则、人工核销与重跑边界 |
| [开放平台详细设计](docs/00-设计文档/18-开放平台详细设计.docx) | 待签串与 RSA2、交易五接口、两层幂等、通知落库与退避重投、收银台与对账单 |
| [支付账户详细设计](docs/00-设计文档/19-支付账户详细设计.docx) | 账户与流水模型、条件更新防双花、余额支付两阶段、充值提现状态机、四面对账 |
| [运营台前端详细设计](docs/00-设计文档/20-运营台前端详细设计.docx) | 工程结构、请求层与令牌刷新、21 条路由与权限码、列表页骨架、内存分页、格式化口径 |
| [接口清单与错误码](docs/00-设计文档/21-接口清单与错误码.docx) | 统一返回、错误码表、按模块分组的一百三十余个接口速查 |

## 已知限制

- 渠道适配层为内置实现，成功率与延迟按 `attemptNo` 确定性散列生成；Stripe 适配器只有骨架
- 清算为同步触发，批次直接置 `PAID`，无「已出账待打款」中间态；未做分账、代付
- 开放平台只做扫码付，无 APP 调起与免密代扣
- 支付账户无实名与限额分级，备付金不计息
- 网关与商户共用同一库，靠写入边界区分角色；单机单库，未做分库分表
- 336 张表中前两批 75 张已接实体与接口，第三批 261 张只有 DDL 与设计文档，实体按「计费 → 凭证 → 出款 → 清算 → 对账 → 申报」顺序接入
- 表结构由 `docs/01-初始化DDL/_generator` 的规格文件生成，改字段须改 `spec_*.py` 后重跑 `gen.py`

## 联系与许可

- **作者**：隔壁老柴（GitHub [@cslaochai](https://github.com/cslaochai)）
- **邮箱**：1043188782@qq.com
- **问题反馈**：优先提交 Issue，内部协作者可通过 Gitea 仓库联系
- **License**：私有项目，保留所有权利
