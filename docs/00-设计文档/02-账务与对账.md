# 账务模型

## 科目体系

没有会计科目表，账户号直接编码了业务含义，好处是排查时看一眼账户号就知道钱在哪。

| 账户号模式 | 类型 | 含义 |
|---|---|---|
| `A-RECV:{channel}:{cur}` | 资产 | 渠道应收，钱还在渠道手里没结回来 |
| `A-CASH:PLATFORM:{cur}` | 资产 | 平台备付金，清算后到账 |
| `L-PAYABLE:{merchant}:{cur}` | 负债 | 商户待结算 |
| `L-CHANNEL-FEE:{cur}` | 负债 | 应付渠道成本 |
| `R-FEE:{cur}` | 收入 | 平台手续费 |
| `R-DISPUTE:{cur}` | 收入 | 拒付处理费 |
| `R-FX-SPREAD:{cur}` | 收入 | 换汇点差 |

余额不落库。`GET /api/ledger/accounts` 实时 `SUM(借) - SUM(贷)` 算出来，慢一点但不会出现
"余额字段和分录对不上"这种最难查的 bug。量大了再考虑加物化视图，那是后面的事。

## 一笔 USD 19.99 的完整推演

商户 MERUS0001（费率 250bps），通道 CH_US_CARD（成本 180bps），同币种结算。

### 捕获

```
gross       1999
platformFee   14   = 1999 * 250bps，四舍五入
channelCost   36   = 1999 * 180bps
net          1949   = 1999 - 14 - 36
```

```
借  A-RECV:CH_US_CARD:USD      1999
贷  L-PAYABLE:MERUS0001:USD    1949
贷  R-FEE:USD                    14
贷  L-CHANNEL-FEE:USD            36
```

借方 1999，贷方 1949+14+36 = 1999。平。

### 清算

渠道不会逐笔打款，而是按日聚合、扣掉渠道费后把净额打过来。所以清算做两件事：冲销渠道应收、冲销应付渠道费。

```
借  A-CASH:PLATFORM:USD        1963     实际到账 = gross - channelCost
借  L-CHANNEL-FEE:USD            36     冲平应付渠道费
贷  A-RECV:CH_US_CARD:USD      1999     冲平应收
```

借 1999 = 贷 1999。

注意 1963 不是商户能拿的钱：其中 1949 是 `L-PAYABLE` 负债（待打款给商户），14 是平台手续费。
资产 1963 = 负债 1949 + 收入 14，恒等式成立。平台手续费不需要单独记一笔现金流入，
它就留在这笔到账里，捕获时已经确认为 `R-FEE` 收入。

商户出款是独立动作（`POST /api/settlements/payout`）：

```
借  L-PAYABLE:MERUS0001:USD    1949     负债打平
贷  A-CASH:PLATFORM:USD        1949     钱真的出去
```

### 退款（退 6.00，即 600 minor）

按比例退手续费，保证不会把手续费退超：

```
netRefund     = 600 * 1949/1999 ≈ 585
feeRefund     = 600 - 585       =  15
借  L-PAYABLE:MERUS0001:USD     585     商户待结算减少
借  R-FEE:USD                    15     手续费收入冲回
贷  A-RECV:CH_US_CARD:USD       600     向渠道追款
```

退款不碰 `L-CHANNEL-FEE`——渠道成本一般不退，这是真实的成本损失，账上要看得到。

### 拒付

开案时先把钱从商户待结算挪走，挂到应收，同时确认拒付处理费（这里举例 fee=15）：

```
借  L-PAYABLE:MERUS0001:USD    2014     gross + 处理费
贷  A-RECV:CH_US_CARD:USD      1963     gross - channelCost
贷  L-CHANNEL-FEE:USD            36
贷  R-DISPUTE:USD                15
```

借 2014，贷 1963 + 36 + 15 = 2014。平。

裁决商户胜诉：反向冲回本金，**处理费不退**（银行照收）。

```
借  A-RECV:CH_US_CARD:USD      1963
借  L-CHANNEL-FEE:USD            36
贷  L-PAYABLE:MERUS0001:USD    1999
```

裁决商户败诉：钱真的赔出去，平台承担。

### 换汇点差（未入账，设计留在这里）

USD 收单、CNY 结算，锁汇报价 35bps 点差。100.00 USD：

- 中间价 7.122034 → 71220 minor CNY
- 客户价 7.097107 → 70971 minor CNY
- 点差收入 249 minor CNY

当前实现里，`GET /api/fx/convert` 会把这 249 算出来给前端展示，但**没有生成分录**，
`R-FX-SPREAD` 账户只是 `LedgerAccounts` 里预留下来的常量。原因说清楚：

要正确入账，必须记两个币种的应收——收单币种下应收渠道 100.00 USD，结算币种下应付商户 709.71 CNY，
中间隔着 712.20 CNY（按中间价）。这违反了账本"同凭证同币种"的铁律，
得先把一条凭证拆成两条（USD 端和 CNY 端）、再引入一个"换汇过渡账户"来搭桥。

这是本项目明确留下的缺口。面试被问到时的答法：点差已经在报价层闭环，
账务层要么拆双币种凭证、要么加过渡科目，我选择了先不把账做歪，把缺口写在文档里。

正确形态大致是：

```
凭证一（USD 侧）
借  A-CASH:PLATFORM:USD        10000
贷  A-RECV:CH_US_CARD:USD      10000

凭证二（CNY 侧，引入 FX 过渡账户）
借  A-FX-CLEARING:CNY          71220     按中间价换进来的
贷  L-PAYABLE:MERCN0001:CNY    70971
贷  R-FX-SPREAD:CNY              249
```

## 三道铁律

`LedgerService.post()` 每次记账前校验，任一不满足抛 500 并回滚整个事务：

1. **同凭证同币种**。跨币种混记会让试算平衡失去意义，换汇必须拆成两个凭证。
2. **金额为正**。方向用 DEBIT/CREDIT 表达，负数会让借贷合计校验形同虚设。
3. **借贷必平**。`sum(debit) == sum(credit)`，差一分都拒绝。

## 为什么不自动调平

对账发现差 500，直觉做法是补一笔 500 让账平掉。这是错的。

差额背后可能是：渠道手续费算错、汇率用错、渠道漏结了一笔、内部重复记账。
在没查清之前补账，等于用一个错误掩盖另一个错误，月底出报表时会对不上业务口径。

所以 `POST /api/recon/{reconId}/resolve` 只做两件事：写核实结论、把状态置为 RESOLVED。
金额一分不动。要调整账务，走单独的人工调账流程（本项目没做，属于已知边界）。
