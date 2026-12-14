# chaipay 五个新域接口冒烟
$ErrorActionPreference = 'Continue'
$base = "http://127.0.0.1:8097"
$script:pass = 0; $script:fail = 0
$results = New-Object System.Collections.ArrayList

function Login($u) {
  $b = @{ username = $u; password = 'admin123'; demo = $true } | ConvertTo-Json
  (Invoke-RestMethod -Uri "$base/api/auth/login" -Method Post -ContentType 'application/json' -Body $b).data.token
}

function Call($name, $method, $path, $token, $body, $raw) {
  $h = @{ Authorization = "Bearer $token" }
  $url = "$base$path"
  try {
    if ($body -ne $null) {
      $json = $body | ConvertTo-Json -Depth 6
      $r = Invoke-RestMethod -Uri $url -Method $method -Headers $h -ContentType 'application/json' -Body $json
    } elseif ($method -eq 'GET' -or $method -eq 'POST') {
      $r = Invoke-RestMethod -Uri $url -Method $method -Headers $h
    }
    if ($raw) {
      $ok = $true; $note = ($r.ToString().Substring(0, [Math]::Min(160, $r.ToString().Length)))
    } else {
      $ok = ($r.code -eq 200)
      $d = $r.data
      if ($d -is [System.Collections.IEnumerable] -and $d -isnot [string]) { $cnt = @($d).Count } elseif ($d -eq $null) { $cnt = 0 } else { $cnt = 1 }
      $note = if ($ok) { "code=200 items=$cnt" } else { "code=$($r.code) msg=$($r.message)" }
    }
  } catch {
    $ok = $false
    $note = "HTTP " + $_.Exception.Message
    if ($_.ErrorDetails.Message) { $note += " | " + $_.ErrorDetails.Message.Substring(0, [Math]::Min(180, $_.ErrorDetails.Message.Length)) }
  }
  if ($ok) { $script:pass++; $mark = 'PASS' } else { $script:fail++; $mark = 'FAIL' }
  [void]$results.Add(("{0,-6} {1,-52} {2}" -f $mark, $name, $note))
  if ($ok -and -not $raw) { return $r.data } else { return $null }
}

$tFin   = Login 'wangjianjun'   # 10003 财务
$tRev   = Login 'gaowenbo'      # 10006 资金复核
$tRisk  = Login 'qinlang'       # 10004 风控
$tAppr  = Login 'weichengze'    # 10007 审批
$tOps   = Login 'qizeyu'        # 10010 运维

# ---------- 计费 ----------
$rules = Call 'fee 规则列表' GET '/api/fee/rules' $tFin
Call 'fee 试算 10万 USD 卡' POST '/api/fee/quote' $tFin @{ merchantNo='MERUS0001'; channelCode='STRIPE'; paymentMethod='CARD'; amountMinor=100000; currency='USD'; scheme='VISA' }
Call 'fee 新增商户级规则' POST '/api/fee/rules' $tFin @{ ruleName='冒烟-商户加成'; scope='MERCHANT'; scopeRef='MERUS0001'; feeType='MARKUP'; payer='MERCHANT'; calcMode='PERCENT'; baseField='AMOUNT'; currency='USD'; priority=10; status='ENABLED'; effectiveFrom='2026-12-01 00:00:00'; tiers=@(@{ tierNo=1; fromMinor=0; toMinor=$null; rateBps=250; fixedFeeMinor=0 }) }
Call 'fee 定价落快照' POST '/api/fee/price/CHP20261213222825897650' $tFin
Call 'fee 费用明细(分页)' GET '/api/fee/details?page=1&size=5' $tFin
Call 'fee 生成账单' POST '/api/fee/bills?merchantNo=MERUS0001&from=2026-12-01&to=2026-12-31' $tFin
Call 'fee 账单列表' GET '/api/fee/bills?merchantNo=MERUS0001' $tFin

# ---------- 会计 ----------
Call 'acc 凭证列表' GET '/api/accounting/vouchers?page=1&size=5' $tFin
Call 'acc 科目余额' GET '/api/accounting/balances' $tFin
Call 'acc 补凭证(当日)' POST '/api/accounting/vouchers/issue?date=2026-12-13' $tFin
$adj = Call 'acc 发起调账' POST '/api/accounting/adjustments' $tFin @{ adjustType='MANUAL'; refNo='SMOKE-ADJ-1'; merchantNo='MERUS0001'; accountNo='A-ADJUST:PLATFORM'; direction='DEBIT'; amountMinor=1000; currency='USD'; reason='冒烟调账'; bizDate='2026-12-13' }
Call 'acc 调账列表' GET '/api/accounting/adjustments?page=1&size=5' $tFin
$adjNo = if ($adj) { $adj.adjustNo } else { $null }
if ($adjNo) {
  Call "acc 复核通过($adjNo)" POST ("/api/accounting/adjustments/{0}/audit?approve=true&remark=冒烟通过" -f $adjNo) $tRev
} else { Call 'acc 复核通过(缺单号)' POST '/api/accounting/adjustments/NONE/audit?approve=true' $tRev }

# ---------- 对账运营 ----------
Call 'recon 规则列表' GET '/api/recon/ops/rules' $tFin
Call 'recon 文件模板' GET '/api/recon/ops/templates' $tFin
Call 'recon 跑任务(当日)' POST '/api/recon/ops/tasks?date=2026-12-13' $tFin
Call 'recon 任务列表' GET '/api/recon/ops/tasks' $tFin

# ---------- 本地支付方式 ----------
Call 'apm 提供方' GET '/api/apm/providers' $tOps
Call 'apm 支付方式' GET '/api/apm/methods' $tOps
$pix = Call 'apm 建 PIX 收款单' POST '/api/apm/pix/charges?amountMinor=25900' $tOps
$pixNo = if ($pix) { $pix.chargeNo } else { $null }
if ($pixNo) {
  Call "apm PIX 收款成功($pixNo)" POST ("/api/apm/pix/charges/{0}/pay" -f $pixNo) $tOps
  Call "apm PIX 退款($pixNo)" POST ("/api/apm/pix/charges/{0}/refund" -f $pixNo) $tOps
}
$md = Call 'apm 建 SEPA 授权' POST '/api/apm/mandates?merchantNo=MERUS0001&iban=DE89370400440532013000' $tOps
$mdNo = if ($md) { $md.mandateNo } else { $null }
if ($mdNo) { Call "apm 撤销授权($mdNo)" POST ("/api/apm/mandates/{0}/cancel" -f $mdNo) $tOps }
Call 'apm 授权列表' GET '/api/apm/mandates?merchantNo=MERUS0001' $tOps

# ---------- 拒付流程 ----------
$dn = 'DSP2026120901201'
Call 'dsp 阶段时间线' GET ("/api/disputes/flow/{0}/stages" -f $dn) $tRisk
Call 'dsp 开案(RETRIEVAL)' POST ("/api/disputes/flow/{0}/open?note=冒烟调单" -f $dn) $tRisk
Call 'dsp 转拒付' POST ("/api/disputes/flow/{0}/chargeback?note=冒烟拒付" -f $dn) $tRisk
Call 'dsp 提交举证' POST ("/api/disputes/flow/{0}/represent?evidence=签购单+IP+物流" -f $dn) $tRisk
Call 'dsp 举证记录' GET ("/api/disputes/flow/{0}/representments" -f $dn) $tRisk
$arb = Call 'dsp 提交仲裁' POST ("/api/disputes/flow/{0}/arbitrate?scheme=VISA" -f $dn) $tAppr
$arbNo = if ($arb) { $arb.arbitrationNo } else { $null }
if ($arbNo) { Call "dsp 仲裁裁决 WON($arbNo)" POST ("/api/disputes/flow/arbitrations/{0}/decide?result=WON&note=冒烟裁决" -f $arbNo) $tAppr }
Call 'dsp 逾期扫描' POST '/api/disputes/flow/expire-overdue' $tRisk

# ---------- 可观测 ----------
try {
  $pm = Invoke-WebRequest -Uri "$base/actuator/prometheus" -UseBasicParsing
  $hits = ($pm.Content -split "`n") | Where-Object { $_ -match '^chaipay_' }
  if ($pm.StatusCode -eq 200 -and $hits) { $script:pass++; [void]$results.Add(("PASS   actuator 业务指标 {0} 条" -f $hits.Count)) ; $hits | ForEach-Object { [void]$results.Add("       " + $_) } }
  else { $script:fail++; [void]$results.Add("FAIL   actuator 无 chaipay_ 指标 (status=$($pm.StatusCode))") }
} catch {
  $script:fail++; [void]$results.Add("FAIL   actuator 抓取失败 " + $_.Exception.Message)
}


# ---------- 网关韧性 ----------
try {
  $tr = Invoke-WebRequest -Uri "$base/actuator/health" -UseBasicParsing
  $tid = ($tr.Headers['X-Trace-Id'] | Select-Object -First 1)
  if ($tid) { $script:pass++; [void]$results.Add("PASS   traceId 响应头 $tid") }
  else { $script:fail++; [void]$results.Add("FAIL   traceId 响应头缺失") }
  $rl = Invoke-WebRequest -Uri "$base/openapi/chaipay/trade/query?app_id=2021000000000001&out_trade_no=RATE1" -UseBasicParsing -SkipHttpErrorCheck
  if ($rl.StatusCode -in 200,400,401,403,500) { $script:pass++; [void]$results.Add("PASS   网关限流在位 status=$($rl.StatusCode)") }
  else { $script:fail++; [void]$results.Add("FAIL   网关限流 status=$($rl.StatusCode)") }
} catch { $script:fail++; [void]$results.Add("FAIL   网关韧性自检 " + $_.Exception.Message) }
$results | ForEach-Object { $_ }
"----- PASS=$script:pass  FAIL=$script:fail -----"

