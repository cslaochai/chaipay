# ChaiBank 接口冒烟
$base = "http://127.0.0.1:8096"
$pass = 0; $fail = 0; $lines = New-Object System.Collections.ArrayList

function Show($ok, $name, $note) {
  if ($ok) { $script:pass++ } else { $script:fail++ }
  [void]$lines.Add(("{0,-5} {1,-40} {2}" -f ($(if ($ok) {'PASS'} else {'FAIL'})), $name, $note))
}

function Call($name, $method, $path, $headers, $body) {
  try {
    if ($body -ne $null) {
      $r = Invoke-RestMethod -Uri "$base$path" -Method $method -Headers $headers -ContentType 'application/json' -Body ($body | ConvertTo-Json -Depth 5)
    } else {
      $r = Invoke-RestMethod -Uri "$base$path" -Method $method -Headers $headers
    }
    Show ($r.code -eq 200) $name ("code=" + $r.code)
    return $r.data
  } catch {
    $m = $_.ErrorDetails.Message; if (-not $m) { $m = $_.Exception.Message }
    Show $false $name (($m -replace "`n", ' ').Substring(0, [Math]::Min(120, ($m -replace "`n", ' ').Length)))
    return $null
  }
}

# 1 登录
$login = $null
try {
  $login = (Invoke-RestMethod -Uri "$base/api/portal/login" -Method Post -ContentType 'application/json' -Body (@{username='admin';password='bank123'} | ConvertTo-Json)).data
  Show $true 'portal 登录' ("token 长度 " + $login.token.Length + "，账户 " + $login.accounts.Count + " 户")
} catch {
  Show $false 'portal 登录' ($_.ErrorDetails.Message)
}
$H = @{ Authorization = "Bearer $($login.token)" }

# 2 总览与账户
$ov = Call 'portal 首页总览' GET '/api/portal/overview' $H
if ($ov) { [void]$lines.Add("      备付金合计(分)=" + ($ov.accounts | Measure-Object -Property balanceMinor -Sum).Sum + " 待处理出款=" + $ov.pendingPayouts) }
Call 'portal 账户列表' GET '/api/portal/accounts' $H | Out-Null

# 3 收单清算入账
$ref = "SMOKE-SETTLE-" + (Get-Random)
$dep = Call 'bank 收单清算入账' POST '/api/bank/settle/credit' @{} @{ accountNo='6217000000000001'; amountMinor=128800; refNo=$ref; counterpartyName='VISA 清算'; remark='12月13日清算净额' }
if ($dep) { [void]$lines.Add("      入账后余额(分)=" + $dep.balanceMinor) }
Call 'bank 入账幂等重放' POST '/api/bank/settle/credit' @{} @{ accountNo='6217000000000001'; amountMinor=128800; refNo=$ref } | Out-Null

# 4 出款：成功一单
$p1 = Call 'bank 受理出款(成功路径)' POST '/api/bank/payouts' @{} @{ payoutNo=("PO" + (Get-Random)); payerAccountNo='6217000000000001'; payeeName='上海某某贸易有限公司'; payeeAccountNo='6222020000001234'; payeeBank='工商银行上海分行'; amountMinor=56000; remark='货款结算' }
# 5 出款：退汇一单（尾号 99）
$p2 = Call 'bank 受理出款(退汇路径)' POST '/api/bank/payouts' @{} @{ payoutNo=("PO" + (Get-Random)); payerAccountNo='6217000000000001'; payeeName='不存在收款人'; payeeAccountNo='6222020000000199'; payeeBank='建设银行'; amountMinor=33000; remark='退汇验证' }

# 6 授权
$auth1 = Call 'card 授权批准' POST '/api/bank/cards/authorize' @{} @{ requestId=("RQ" + (Get-Random)); cardNo='4242424242424242'; amountMinor=25900; currency='USD'; merchantName='Demo Store'; mcc='5734'; channel='ECOM' }
$auth2 = Call 'card 授权拒绝 51' POST '/api/bank/cards/authorize' @{} @{ requestId=("RQ" + (Get-Random)); cardNo='4242424242420002'; amountMinor=10000; currency='USD'; merchantName='Demo Store'; mcc='5734'; channel='ECOM' }
$auth3 = Call 'card 触发 3DS' POST '/api/bank/cards/authorize' @{} @{ requestId=("RQ" + (Get-Random)); cardNo='4242424242424242'; amountMinor=180000; currency='USD'; merchantName='Demo Store'; mcc='5734'; channel='ECOM' }
if ($auth3) { Call 'card 3DS 挑战通过' POST ("/api/bank/cards/auth/" + $auth3.authNo + "/challenge?approve=true") @{} $null | Out-Null }
Call 'card 授权流水' GET '/api/bank/cards/auths?limit=10' $H | Out-Null

# 7 等出款推进
Start-Sleep -Seconds 10
$pp = Call 'bank 出款单轮询' GET ("/api/bank/payouts/" + $p1.payoutNo) @{} $null
if ($pp) { [void]$lines.Add("      成功单状态=" + $pp.status + " 回执=" + $pp.receiptNo) }
$pr = Call 'bank 退汇单轮询' GET ("/api/bank/payouts/" + $p2.payoutNo) @{} $null
if ($pr) { [void]$lines.Add("      退汇单状态=" + $pr.status + " 原因=" + $pr.failReason) }

# 8 对账单
$st = Call 'bank 生成当日对账单' POST ('/api/bank/statements/generate?accountNo=6217000000000001&date=' + (Get-Date -Format 'yyyy-MM-dd')) @{} $null
if ($st) { [void]$lines.Add("      对账单 " + $st.statementNo + " 期初=" + $st.openingMinor + " 收=" + $st.creditMinor + " 支=" + $st.debitMinor + " 期末=" + $st.closingMinor + " 笔数=" + $st.txnCount) }
Call 'bank 对账单列表' GET '/api/bank/statements?accountNo=6217000000000001' @{} $null | Out-Null
if ($st) {
  try {
    $csv = Invoke-WebRequest -Uri "$base/api/bank/statements/$($st.statementNo)/csv" -UseBasicParsing
    Show ($csv.StatusCode -eq 200) 'bank 对账单 CSV' ("字节 " + $csv.Content.Length)
  } catch { Show $false 'bank 对账单 CSV' $_.Exception.Message }
}

# 9 门户其它
Call 'portal 出款列表' GET '/api/portal/payouts?page=1&size=5' $H | Out-Null
Call 'portal 授权观察' GET '/api/portal/cards/auths?limit=5' $H | Out-Null
Call 'portal 流水查询' GET '/api/portal/accounts/6217000000000001/txns?page=1&size=5' $H | Out-Null

# 10 签名自检
$sk = Call 'bank 公布签名公钥' GET '/api/bank/signing-key' @{} $null
if ($sk) { Show ([bool]$sk.fingerprint) 'bank 公钥指纹可读' ("keyId=" + $sk.keyId + " fp=" + $sk.fingerprint) }
try {
  $r = Invoke-WebRequest -Uri "$base/api/bank/accounts" -UseBasicParsing
  $sigHdr = ($r.Headers['X-Bank-Signature'] | Select-Object -First 1)
  $hasSig = [bool]$sigHdr
  Show $hasSig 'bank 响应带签名头' ("sig 长度 " + $(if ($hasSig) { $sigHdr.Length } else { 0 }))
  if ($hasSig -and $sk) {
    $ec = [System.Security.Cryptography.ECDsa]::Create()
    $ec.ImportSubjectPublicKeyInfo([Convert]::FromBase64String($sk.publicKey), [ref]$null)
    $bodyBytes = [Text.Encoding]::UTF8.GetBytes($r.Content)
    $sigBytes = [Convert]::FromBase64String($sigHdr)
    $okSig = $ec.VerifyData($bodyBytes, $sigBytes, [System.Security.Cryptography.HashAlgorithmName]::SHA256, [System.Security.Cryptography.DSASignatureFormat]::Rfc3279DerSequence)
    Show $okSig 'bank 响应签名可验' '公钥独立复验通过'
    $badBytes = [Text.Encoding]::UTF8.GetBytes($r.Content.Replace('6217000000000001', '6217000000000099'))
    $okBad = $ec.VerifyData($badBytes, $sigBytes, [System.Security.Cryptography.HashAlgorithmName]::SHA256, [System.Security.Cryptography.DSASignatureFormat]::Rfc3279DerSequence)
    Show (-not $okBad) 'bank 篡改响应验不过' '改一个字符即 False'
  }
} catch { Show $false 'bank 响应签名自检' $_.Exception.Message }

# ---------- 卡组织报文层：0800 与清算文件 ----------
try {
  $e = (Invoke-RestMethod -Method Post -Uri "$base/api/bank/network/0800" -ContentType 'application/json' -Body '{"manageCode":"001301","stan":"000123"}').data
  Show ($e.responseCode -eq '00') '0800 链路自检' ("0810 应答码 " + $e.responseCode + " rtt=" + $e.rttMs + "ms")
  Show ([bool]$e.macValid) '0800 MAC 自校验' ("DE64 " + $e.requestMac)
  $v1 = (Invoke-RestMethod -Method Post -Uri "$base/api/bank/network/mac/verify" -ContentType 'application/json' -Body (@{data=$e.request; mac=$e.requestMac} | ConvertTo-Json)).data
  Show ([bool]$v1.valid) '整份报文 MAC 可复算' ("期望 " + $v1.expected)
  $tamper = $e.request.Substring(0,70) + ($(if($e.request[70] -eq '3'){'4'}else{'3'})) + $e.request.Substring(71)
  $v2 = (Invoke-RestMethod -Method Post -Uri "$base/api/bank/network/mac/verify" -ContentType 'application/json' -Body (@{data=$tamper; mac=$e.requestMac} | ConvertTo-Json)).data
  Show (-not $v2.valid) '篡改报文 MAC 验不过' ''
  $sf = (Invoke-RestMethod -Method Post -Uri "$base/api/bank/settle/files?orgNo=CHB-CN&currency=CNY").data
  Show ([bool]$sf.fileNo -and $sf.recordCount -gt 0) '清算文件生成' ($sf.fileNo + " 笔数=" + $sf.recordCount + " 净额=" + $sf.netMinor)
  $ct = (Invoke-RestMethod -Method Get -Uri "$base/api/bank/settle/files/$($sf.fileNo)/content").data
  Show ($ct.content -like 'HDR|*' -and $ct.content -like '*TRL|*') '清算文件三段式' ("长度 " + $ct.content.Length)
} catch { Show $false '卡组织报文层' $_.Exception.Message }

$lines | ForEach-Object { $_ }
"----- PASS=$pass FAIL=$fail -----"
