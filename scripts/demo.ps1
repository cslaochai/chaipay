#requires -Version 7.0
<#
  chaipay / 汇道 —— 资金一致性演示脚本

  把面试里最容易被追问的场景按顺序演一遍：
    1. 幂等键：同一个 key 只能扣一次钱
    2. 超时未知：先查证再决定，绝不直接判失败
    3. 通道拒付：换通道重试，对商户和外部世界 intentNo 不变
    4. 清算与三方对账：差异只标记、不抹平
    5. 退款与拒付：反向分录之后账本仍然平
    6. 锁汇：报价有效期与点差计算
    7. chaipay 扫码付：下单、付款、通知入账、退款、拉账单
    8. 支付账户：回调重放、并发扣减、提现退回、四面全平

  用法：
    pwsh -File scripts\demo.ps1
    pwsh -File scripts\demo.ps1 -Base http://localhost:8099
#>
param(
    [string]$Base = "http://localhost:8099"
)

$ErrorActionPreference = "Stop"
$ProgressPreference = "SilentlyContinue"

$script:pass = 0
$script:fail = 0

function Banner([string]$text) {
    Write-Host ""
    Write-Host ("-" * 70) -ForegroundColor DarkGray
    Write-Host " $text" -ForegroundColor Cyan
    Write-Host ("-" * 70) -ForegroundColor DarkGray
}

function Step([string]$text) { Write-Host "`n> $text" -ForegroundColor Yellow }
function Pass([string]$text) { $script:pass++; Write-Host "  [OK]   $text" -ForegroundColor Green }
function Fail([string]$text) { $script:fail++; Write-Host "  [FAIL] $text" -ForegroundColor Red }
function Assert([bool]$cond, [string]$text) { if ($cond) { Pass $text } else { Fail $text } }
function Info([string]$text) { Write-Host "         $text" -ForegroundColor DarkGray }

function Api {
    param([string]$Method, [string]$Path, $Body, [hashtable]$Headers)
    $req = @{
        Uri               = "$Base$Path"
        Method            = $Method
        TimeoutSec        = 90
        SkipHttpErrorCheck = $true
    }
    if ($null -ne $Body) {
        $req.Body = ($Body | ConvertTo-Json -Depth 8)
        $req.ContentType = "application/json; charset=utf-8"
    }
    elseif ($Method -ne "GET") {
        # POST 不带 body 时，PowerShell 默认会塞 form-urlencoded，Spring 会拒，
        # 统一发一个空 JSON 对象让 @RequestBody(required=false) 正常走。
        $req.Body = "{}"
        $req.ContentType = "application/json; charset=utf-8"
    }
    if ($null -ne $Headers) { $req.Headers = $Headers }
    $resp = Invoke-WebRequest @req
    $raw = $resp.Content
    if ($raw -is [byte[]]) { $raw = [System.Text.Encoding]::UTF8.GetString($raw) }
    $json = $null
    if ($raw) { try { $json = $raw | ConvertFrom-Json } catch { } }
    [pscustomobject]@{ Status = [int]$resp.StatusCode; Json = $json; Raw = $raw }
}

function NewPaymentBody {
    param([string]$MerchantNo, [string]$OrderNo, [long]$AmountMinor, [string]$Currency,
          [string]$SettleCurrency, [string]$Country, [string]$Method,
          [string]$Strategy = "BALANCED", [bool]$AutoCapture = $true, [bool]$AutoRetry = $true)
    @{
        merchantNo     = $MerchantNo
        orderNo        = $OrderNo
        amountMinor    = $AmountMinor
        currency       = $Currency
        settleCurrency = $SettleCurrency
        country        = $Country
        paymentMethod  = $Method
        strategy       = $Strategy
        autoCapture    = $AutoCapture
        autoRetry      = $AutoRetry
    }
}

function GetCapturedIntent {
    param([int]$Limit = 100)
    $r = Api "GET" "/api/payments?status=CAPTURED&limit=$Limit"
    $r.Json.data | Where-Object { $_.refundedAmountMinor -eq 0 } | Select-Object -First 1
}

# ---------------------------------------------------------------- 0
Banner "0. 环境自检"
try {
    $h = Api "GET" "/actuator/health"
    Assert ($h.Status -eq 200 -and $h.Json.status -eq "UP") "服务在 $Base 正常响应"
}
catch {
    Fail "连不上 $Base。先启动后端：cd source\back_end\corridor-web; java -jar target\corridor-web-1.0.0.jar"
    exit 1
}

$stamp = Get-Date -Format "HHmmssfff"

# ---------------------------------------------------------------- 1
Banner "1. 幂等：同一个 key 只能扣一次钱"

$key = "demo-idem-$stamp"
$orderNo = "DEMO-IDEM-$stamp"
$body = NewPaymentBody -MerchantNo "MERUS0001" -OrderNo $orderNo -AmountMinor 1999 `
    -Currency "USD" -SettleCurrency "USD" -Country "US" -Method "CARD"

Step "首次下单"
$first = Api "POST" "/api/payments" $body @{ "Idempotency-Key" = $key }
Assert ($first.Status -eq 200) "首次下单返回 200"
$intentNo = $first.Json.data.intent.intentNo
Info "intentNo=$intentNo  status=$($first.Json.data.intent.status)  channel=$($first.Json.data.intent.channelCode)"

Step "商户超时重发同一请求（同 key、同报文）"
$second = Api "POST" "/api/payments" $body @{ "Idempotency-Key" = $key }
Assert ($second.Json.data.intent.intentNo -eq $intentNo) "回放同一个 intentNo，没有产生第二笔扣款"

Step "商户拿同一个 key 改了金额"
$changed = $body.Clone()
$changed.amountMinor = 2999
$third = Api "POST" "/api/payments" $changed @{ "Idempotency-Key" = $key }
Assert ($third.Status -eq 409) "被 409 拒绝：幂等键绑定请求指纹，不能拿老 key 换金额"
Info "服务端返回：$($third.Json.message)"

# ---------------------------------------------------------------- 2
Banner "2. 超时未知：先查证，不判失败"

$pending = $null
for ($i = 1; $i -le 4 -and $null -eq $pending; $i++) {
    Api "POST" "/api/simulation/traffic" @{ count = 40 } | Out-Null
    $list = Api "GET" "/api/payments?status=AUTHORIZING&limit=200"
    foreach ($it in $list.Json.data) {
        $det = Api "GET" "/api/payments/$($it.intentNo)"
        $att = $det.Json.data.attempts | Where-Object { $_.status -eq "TIMEOUT_UNKNOWN" } | Select-Object -Last 1
        if ($att) { $pending = [pscustomobject]@{ IntentNo = $it.intentNo; Attempt = $att }; break }
    }
}

if ($null -eq $pending) {
    Write-Host "  [SKIP] 本轮没有造出超时样本（模拟渠道超时概率 2%），重跑一次即可" -ForegroundColor DarkYellow
}
else {
    $intentNo2 = $pending.IntentNo
    $attempt = $pending.Attempt
    Assert ($null -ne $attempt) "渠道超时被记成 TIMEOUT_UNKNOWN，intent 停在 AUTHORIZING 而不是 FAILED"
    Info "$intentNo2  attempt=$($attempt.attemptNo)  latency=$($attempt.latencyMs)ms"

    Step "运营手快，没查证就点了重试"
    $blocked = Api "POST" "/api/payments/$intentNo2/retry" $null
    Assert ($blocked.Status -eq 409) "被 409 拦住：还有未决 attempt，重试可能造成重复扣款"
    Info "$($blocked.Json.message)"

    Step "去渠道查证，把结果回填"
    $resolved = Api "POST" "/api/payments/$intentNo2/resolve-unknown" $null
    Assert ($resolved.Status -eq 200) "查证完成，最终状态 = $($resolved.Json.data.intent.status)"
}

# ---------------------------------------------------------------- 3
Banner "3. 通道拒付：换通道重试，intentNo 不变"

$failedIntent = $null
# EUR 在三个收单通道都能走（CH_US_CARD / CH_EU_CARD / CH_SEPA_RAIL），
# 被拒之后才有"换一条通道"可言；SGD、THB 这类只有单一通道的币种演不出来。
for ($i = 0; $i -lt 120 -and $null -eq $failedIntent; $i++) {
    $b2 = NewPaymentBody -MerchantNo "MERSG0001" -OrderNo "DEMO-RETRY-$stamp-$i" `
        -AmountMinor (500 + $i * 7) -Currency "EUR" -SettleCurrency "SGD" -Country "DE" `
        -Method "CARD" -Strategy "PRIORITY_FIRST" -AutoCapture $false -AutoRetry $false
    $r = Api "POST" "/api/payments" $b2 @{ "Idempotency-Key" = "demo-retry-$stamp-$i" }
    if ($r.Json.data.intent.status -eq "FAILED") { $failedIntent = $r.Json.data.intent.intentNo }
}

if ($null -eq $failedIntent) {
    Write-Host "  [SKIP] 本轮没有造出拒付样本，重跑一次即可" -ForegroundColor DarkYellow
}
else {
    $d3 = Api "GET" "/api/payments/$failedIntent"
    $a3 = $d3.Json.data.attempts
    Assert ($a3.Count -eq 1) "第一次尝试失败，只有一个 attempt"
    Info "被拒通道 $($a3[0].channelCode)  declineCode=$($a3[0].declineCode)"

    Step "换通道重试"
    $retry = Api "POST" "/api/payments/$failedIntent/retry" @{ strategy = "SUCCESS_RATE_FIRST" }
    Assert ($retry.Status -eq 200) "重试返回 200"
    if ($retry.Status -ne 200) { Info "重试被拒：$($retry.Json.message)" }
    $a4 = $retry.Json.data.attempts
    Assert ($a4.Count -eq 2) "多了一条 attempt，而不是改原来那条"
    if ($a4.Count -ge 2) {
        Assert ($a4[1].channelCode -ne $a4[0].channelCode) "第二次换了通道：$($a4[0].channelCode) -> $($a4[1].channelCode)"
        Assert ($retry.Json.data.intent.intentNo -eq $failedIntent) "对商户来说 intentNo 没变，订单还是那一笔"
    }
}

# ---------------------------------------------------------------- 4
Banner "4. 清算与三方对账：差异只标记、不抹平"

Step "T+1 清算，按渠道 + 结算币种出批次"
$stl = Api "POST" "/api/settlements/run" @{}
Assert ($stl.Status -eq 200) "清算接口正常，本次新增 $($stl.Json.data.Count) 个批次"
# 同一天重复跑不会重复出批次（同一个 渠道+币种 只出一批），所以判据落在「批次表里有批」，
# 不是「这一次必须新增」——后者在第二次执行时必然为 0
$batches = Api "GET" "/api/settlements"
Assert ($batches.Json.data.Count -ge 1) "批次表当前共 $($batches.Json.data.Count) 个批次"
$stl.Json.data | Select-Object -First 3 | ForEach-Object {
    Info "$($_.batchNo)  gross=$($_.grossMinor)  channelCost=$($_.channelCostMinor)  net=$($_.netMinor)  items=$($_.itemCount)"
}

Step "拉渠道对账单做三方对账"
$rec = Api "POST" "/api/recon/run" @{}
$s = $rec.Json.data
Assert ($s.matched -ge 1) "对账完成"
Info "匹配 $($s.matched) / 金额不符 $($s.amountMismatch) / 渠道缺单 $($s.missingInChannel) / 内部缺单 $($s.missingInternal)"

$ex = Api "GET" "/api/recon/exceptions"
$exList = $ex.Json.data
Assert ($exList.Count -ge 1) "留下 $($exList.Count) 笔待处理差异"
$exList | Select-Object -First 3 | ForEach-Object {
    Info "$($_.status)  $($_.intentNo)  内部=$($_.internalAmountMinor) 渠道=$($_.channelAmountMinor)  diff=$($_.diffMinor)"
}

if ($exList.Count -gt 0) {
    $target = $exList[0]
    $fix = Api "POST" "/api/recon/$($target.reconId)/resolve" @{ remark = "已调渠道回单原始文件，确认差异原因并归档" }
    Assert ($fix.Json.data.status -eq "RESOLVED") "人工核实后置为 RESOLVED；账上金额没有被自动改写"
}

# ---------------------------------------------------------------- 5
Banner "5. 退款与拒付：反向分录之后账本仍然平"

$refundTarget = if ($first.Json.data.intent.status -eq "CAPTURED") { $intentNo } else { (GetCapturedIntent).intentNo }

Step "部分退款（退 30%）"
$refundDetail = Api "GET" "/api/payments/$refundTarget"
$refundable = [long]$refundDetail.Json.data.intent.amountMinor
$amountToRefund = [long]([math]::Round($refundable * 0.3))
if ($amountToRefund -lt 1) { $amountToRefund = 1 }
$refund = Api "POST" "/api/payments/$refundTarget/refund" @{ amountMinor = $amountToRefund; reason = "customer asked for partial refund" }
Assert ($refund.Status -eq 200) "退款成功，状态 = $($refund.Json.data.intent.status)"
Info "$refundTarget  已退 $($refund.Json.data.intent.refundedAmountMinor) / $($refund.Json.data.intent.amountMinor)"

Step "拒付开案 -> 举证 -> 裁决"
$chargeTarget = (GetCapturedIntent).intentNo
$open = Api "POST" "/api/disputes?intentNo=$chargeTarget&reasonCode=4855" $null
if ($open.Status -ne 200) {
    Info "该笔不满足开案条件（$($open.Json.message)），跳过拒付演练"
}
else {
    $dno = $open.Json.data.disputeNo
    Info "$dno  金额=$($open.Json.data.amountMinor)  $($open.Json.data.currency)  举证截止 $($open.Json.data.evidenceDeadline)"
    Api "POST" "/api/disputes/$dno/evidence" @{ note = "shipment proof + AVS match + IP log" } | Out-Null
    $lost = Api "POST" "/api/disputes/$dno/resolve?won=false" $null
    Assert ($lost.Json.data.status -eq "LOST") "裁决商户败诉，本金和拒付费都进账"
}

Step "试算平衡"
$tb = Api "GET" "/api/ledger/trial-balance"
$unbalanced = $tb.Json.data | Where-Object { -not $_.balanced }
Assert ($null -eq $unbalanced) "全部币种 借=贷，diff=0"
$tb.Json.data | ForEach-Object { Info "$($_.currency)  借 $($_.debitTotalMinor) / 贷 $($_.creditTotalMinor)" }

# ---------------------------------------------------------------- 6
Banner "6. 锁汇：报价有效期与点差"

$q = Api "POST" "/api/fx/quotes" @{ merchantNo = "MERCN0001"; baseCurrency = "GBP"; quoteCurrency = "CNY" }
Assert ($q.Status -eq 200) "拿到锁汇报价 $($q.Json.data.quoteNo)"
Info "中间价 $($q.Json.data.midRate)  客户价 $($q.Json.data.clientRate)  点差 $($q.Json.data.spreadBps)bps  15 分钟内有效"

$conv = Api "GET" "/api/fx/convert?quoteNo=$($q.Json.data.quoteNo)&amountMinor=10000"
$c = $conv.Json.data
Assert ($c.spreadIncomeMinor -gt 0) "100.00 GBP 按客户价换汇，点差收入 $($c.spreadIncomeMinor) 分"
Info "客户拿到 $($c.quoteAmountMinor)，按中间价应是 $($c.midAmountMinor)"

# ---------------------------------------------------------------- 7
Banner "7. chaipay：下单、付款、通知入账、退款、拉账单"

$chpOrder = "DEMO-CHP-" + (Get-Date -Format "HHmmss")
$pre = Api "POST" "/api/chaipay/precreate" @{
    merchantNo  = "MERUS0001"
    orderNo     = $chpOrder
    amountMinor = 1999
    currency    = "USD"
    country     = "US"
    subject     = "Corridor demo order"
}
Assert ($pre.Status -eq 200) "预下单成功"
$chp = $pre.Json.data
Assert ($chp.status -eq "WAIT_BUYER_PAY") "网关侧交易停在 WAIT_BUYER_PAY，等买家扫码"
Assert (-not [string]::IsNullOrWhiteSpace($chp.qrCode)) "拿到码串，收银台可直接渲染"
Info "intentNo=$($chp.intentNo)  tradeNo=$($chp.tradeNo)  金额 $($chp.amountMinor) $($chp.currency)"

# 重复预下单必须复用原单，不能多开一笔待付交易
$again = Api "POST" "/api/chaipay/precreate" @{
    merchantNo  = "MERUS0001"
    orderNo     = $chpOrder
    amountMinor = 1999
    currency    = "USD"
    country     = "US"
    subject     = "Corridor demo order"
}
Assert ($again.Json.data.tradeNo -eq $chp.tradeNo) "同订单重复预下单复用同一 tradeNo"

# 模拟买家在收银台付款（这一跳在真实环境由买家钱包完成，不需要商户签名）
$pay = Api "POST" "/openapi/chaipay/trade/fastpay?trade_no=$($chp.tradeNo)&buyer_id=2088demo"
Assert ($pay.Json.code -eq "10000") "模拟付款成功，网关已收单"
Start-Sleep -Seconds 4

# 通知是异步的，也可能丢；查单是兜底，两者都会走同一个 confirmPaid
$q = Api "GET" "/api/chaipay/$($chp.intentNo)/query"
Assert ($q.Json.data.status -eq "TRADE_SUCCESS") "交易变为 TRADE_SUCCESS"
Assert ($q.Json.data.intentStatus -eq "CAPTURED") "支付核心已入账，状态 CAPTURED"

$chpRefund = Api "POST" "/api/chaipay/$($chp.intentNo)/refund" @{ amountMinor = 500; reason = "demo 部分退款" }
Assert ($chpRefund.Json.data.refundedAmountMinor -eq 500) "部分退款 5.00 USD 已冲账"
Info "intentStatus=$($chpRefund.Json.data.intentStatus)"

$bill = Api "GET" "/api/chaipay/bill?date=$(Get-Date -Format 'yyyy-MM-dd')"
Assert ($bill.Status -eq 200 -and $bill.Raw.Contains($chp.tradeNo)) "对账单里能查到这笔 tradeNo"

# ---------------------------------------------------------------- 8
Banner "8. 支付账户：回调重放、并发扣减、提现退回、四面全平"

$sim = Api "POST" "/api/chaipay/account-tools/sim?scene=seed&count=3&amountMinor=5000"
Assert ($sim.Status -eq 200) "造出 $($sim.Json.data.count) 个钱包账户并完成入金"

$accNo = $sim.Json.data.accounts[0].Split('/')[0]
Info "拿第一个账户演：$accNo"

Step "开户幂等：同主体重复开户返回原账户"
$openAgain = Api "POST" "/api/chaipay/accounts" @{
    ownerType = "BUYER"; ownerId = "P20261203001"; ownerName = "王苗苗"; currency = "CNY"
}
Assert ($openAgain.Json.data.accountNo -eq $accNo) "没有生成第二个户"

Step "回调重放：同一张充值单确认两次"
$rch = (Api "POST" "/api/chaipay/recharges" @{ accountNo = $accNo; amountMinor = 1000; channel = "BANK_SIM" }).Json.data
$before = [long](Api "GET" "/api/chaipay/accounts/$accNo").Json.data.availableMinor
Api "POST" "/api/chaipay/recharges/$($rch.rechargeNo)/confirm" @{ channelTxnNo = "DEMO-TXN-1" } | Out-Null
$dup = Api "POST" "/api/chaipay/recharges/$($rch.rechargeNo)/confirm" @{ channelTxnNo = "DEMO-TXN-1" }
$after = [long](Api "GET" "/api/chaipay/accounts/$accNo").Json.data.availableMinor
Assert ($dup.Json.data.status -eq "SUCCESS" -and ($after - $before) -eq 1000) "只入账一次，余额 +1000"

Step "并发扣款：余额只够 10 笔，同时发 12 笔"
$race = (Api "POST" "/api/chaipay/account-tools/sim?scene=race&amountMinor=100").Json.data
Assert ($race.success -eq 10 -and $race.rejected -eq 2) "10 成功 / 2 因余额不足被拒"
Assert ($race.balanceAfterMinor -eq 0) "余额正好扣到 0，没有透支也没有多扣"

Step "提现失败：银行退票后本金与手续费回退"
$wf = (Api "POST" "/api/chaipay/account-tools/sim?scene=withdraw-fail&amountMinor=100").Json.data
Assert ($wf.status -eq "FAILED" -and $wf.refunded) "余额回到受理前 $($wf.balanceBeforeMinor) 分"

Step "四面对账"
$recon = (Api "GET" "/api/chaipay/account-tools/recon").Json.data
Assert ($recon.balanced) "账户余额 = 流水净额 = 账本负债；充值单 = 入金流水；提现单 = 出款流水"
Info "账户合计 $($recon.summary.accountTotalMinor) 分，备付金 $($recon.summary.bankAssetMinor) 分 = 余额 + 手续费 $($recon.summary.feeRevenueMinor) + 商户待清算 $($recon.summary.merchantPendingMinor)"

# ---------------------------------------------------------------- 汇总
Banner "汇总"
$dash = Api "GET" "/api/dashboard/overview"
$d = $dash.Json.data
Info "今日捕获 $($d.capturedCountToday) 笔，成功率 $([math]::Round($d.successRate * 100, 1))%，待处理未知 $($d.pendingUnknown) 笔，对账未结 $($d.reconOpenExceptions) 笔，账本平衡=$($d.ledgerBalanced)"

Write-Host ""
if ($script:fail -eq 0) {
    Write-Host " 全部 $($script:pass) 项检查通过" -ForegroundColor Green
    exit 0
}
else {
    Write-Host " 通过 $($script:pass) 项，失败 $($script:fail) 项" -ForegroundColor Red
    exit 1
}
