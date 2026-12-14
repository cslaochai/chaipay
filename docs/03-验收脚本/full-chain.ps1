$ErrorActionPreference = 'Stop'
$cp = 'http://localhost:8097'
$bk = 'http://localhost:8096'
$ok = 0; $bad = 0
function Chk($name, $cond, $detail) {
  if ($cond) { $script:ok++; Write-Host ("  [PASS] {0} {1}" -f $name, $detail) -ForegroundColor Green }
  else { $script:bad++; Write-Host ("  [FAIL] {0} {1}" -f $name, $detail) -ForegroundColor Red }
}

Write-Host "`n=== 1. 登录 ===" -ForegroundColor Cyan
$t = (Invoke-RestMethod -Method Post "$cp/api/auth/login" -ContentType 'application/json' -Body '{"username":"admin","password":"admin123","demo":true}').data.token
$h = @{ Authorization = "Bearer $t" }
Chk '平台登录' ([bool]$t) ''

Write-Host "`n=== 2. 收银台下单（ChaiBank 境内通道，1500 元 → 触发 3DS）===" -ForegroundColor Cyan
$before = (Invoke-RestMethod -Method Get "$bk/api/bank/accounts/6217000000000001").data.balanceMinor
$outNo = 'CHAIN' + (Get-Date -Format 'HHmmssfff')
$body = @{
  merchantNo = $null; outTradeNo = $outNo; amount = '1500.00'; currency = 'CNY'; settleCurrency = 'CNY'
  country = 'CN'; cardBin = '424242'; paymentMethod = 'CARD'; strategy = 'BALANCED'
  autoCapture = $true; autoRetry = $false; channelCode = 'CHAIBANK_CN'
  cardNo = '4242424242424242'; expiry = '1230'; ecom = $true
}
$m = (Invoke-RestMethod -Method Get "$cp/api/dev/sandbox/options" -Headers $h).data.merchants[0].merchantNo
$body.merchantNo = $m
$r = (Invoke-RestMethod -Method Post "$cp/api/dev/sandbox/crossborder" -Headers $h -ContentType 'application/json' -Body ($body | ConvertTo-Json)).data
$intentNo = $r.trade_no
Chk '下单受理' ([bool]$intentNo) "intentNo=$intentNo status=$($r.trade_status)"
Chk '进入 3DS 待验证' ($r.trade_status -in @('AUTHORIZING', 'PENDING')) ""

Write-Host "`n=== 3. 3DS 口令回填（原授权号）===" -ForegroundColor Cyan
$wrong = $null
try { $wrong = Invoke-RestMethod -Method Post "$cp/api/payments/$intentNo/3ds/complete" -Headers $h -ContentType 'application/json' -Body '{"otp":"000000"}' -ErrorAction Stop } catch { $wrong = $null }
$d1 = (Invoke-RestMethod -Method Get "$cp/api/payments/$intentNo" -Headers $h).data
Chk '错误口令被拒' ($d1.intent.status -eq 'FAILED') "status=$($d1.intent.status) reason=$($d1.intent.failReason)"

$outNo2 = 'CHAIN' + (Get-Date -Format 'HHmmssfff') + 'B'
$body.outTradeNo = $outNo2
$r2 = (Invoke-RestMethod -Method Post "$cp/api/dev/sandbox/crossborder" -Headers $h -ContentType 'application/json' -Body ($body | ConvertTo-Json)).data
$intent2 = $r2.trade_no
$done = (Invoke-RestMethod -Method Post "$cp/api/payments/$intent2/3ds/complete" -Headers $h -ContentType 'application/json' -Body '{"otp":"123456"}').data
Chk '正确口令通过' ($done.intent.status -eq 'CAPTURED') "status=$($done.intent.status)"
$a = $done.attempts | Select-Object -Last 1
Chk '银行授权号回传' ($a.channelRef -like 'AUT*') "ref=$($a.channelRef) latency=$($a.latencyMs)ms"
Chk '金额/手续费' ($done.intent.settleAmountMinor -eq 150000 -and $done.intent.feeMinor -gt 0) "settle=$($done.intent.settleAmountMinor) fee=$($done.intent.feeMinor)"

Write-Host "`n=== 4. 清算跑批 → 银行备付金入账 ===" -ForegroundColor Cyan
$run = (Invoke-RestMethod -Method Post "$cp/api/settlements/run" -Headers $h -ContentType 'application/json' -Body '{}').data
$after = (Invoke-RestMethod -Method Get "$bk/api/bank/accounts/6217000000000001").data.balanceMinor
Chk '生成清算批次' ($run.Count -gt 0) "批次=$($run.Count)"
Chk '银行备付金增加' ($after -ge $before) "$before → $after (+$($after - $before))"

Write-Host "`n=== 5. 银行对账文件抓取与勾对 ===" -ForegroundColor Cyan
$f = (Invoke-RestMethod -Method Post "$cp/api/bank-recon/fetch" -Headers $h -ContentType 'application/json' -Body '{}').data
Chk '抓取对账文件' ($f.Count -gt 0) "文件=$($f[0].fileNo) 行=$($f[0].lineCount) 状态=$($f[0].status)"
$diffs = (Invoke-RestMethod -Method Get "$cp/api/bank-recon/diffs?fileNo=$($f[0].fileNo)" -Headers $h).data
Chk '差异可列出' ($null -ne $diffs) "差异=$($diffs.Count) 条"

Write-Host ("`n----- PASS={0} FAIL={1} -----" -f $ok, $bad) -ForegroundColor Yellow