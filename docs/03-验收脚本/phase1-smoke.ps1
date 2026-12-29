# phase1-smoke.ps1 — Phase-1 remediation read-only smoke test
# Usage:  powershell -ExecutionPolicy Bypass -File docs/03-验收脚本/phase1-smoke.ps1
# NOTE: GET-only. Does NOT create orders, disputes, payouts or any business data.
# Base port 8099 (README / application.yml). Old smoke.ps1 uses 8097 and is outdated.
$ErrorActionPreference = 'Continue'
$base = "http://localhost:8099"
$script:pass = 0
$script:fail = 0

function Login {
  $b = @{ username = 'admin'; password = 'admin123'; demo = $true } | ConvertTo-Json
  return (Invoke-RestMethod -Uri "$base/api/auth/login" -Method Post -ContentType 'application/json' -Body $b -TimeoutSec 10).data.token
}

function Check($name, $path, $token, $expectCode) {
  if (-not $expectCode) { $expectCode = 200 }
  $h = @{ Authorization = "Bearer $token" }
  $r = $null
  try {
    $r = Invoke-RestMethod -Uri "$base$path" -Method Get -Headers $h -TimeoutSec 10
    $ok = ($r.code -eq $expectCode)
    $d = $r.data
    if ($d -is [System.Collections.IEnumerable] -and $d -isnot [string]) { $cnt = @($d).Count }
    elseif ($null -eq $d) { $cnt = 0 }
    else { $cnt = 1 }
    $note = "code=$($r.code) items=$cnt"
    if ($r.message -and $r.code -ne 200) { $note += " msg=$($r.message)" }
  } catch {
    # Invoke-RestMethod throws on any non-2xx. An expected business 4xx is a PASS, not a failure.
    $status = $null
    if ($_.Exception.Response) { $status = [int]$_.Exception.Response.StatusCode }
    $body = $_.ErrorDetails.Message
    if ($expectCode -ne 200 -and $status -eq $expectCode) {
      $ok = $true
      $note = "code=$status (expected business reject)"
      if ($body) { $note += " msg=" + $body.Substring(0, [Math]::Min(90, $body.Length)) }
    } else {
      $ok = $false
      $note = "HTTP $status " + $_.Exception.Message
    }
  }
  if ($ok) { $script:pass++; $mark = 'PASS' } else { $script:fail++; $mark = 'FAIL' }
  Write-Host ("{0,-5} {1,-58} {2}" -f $mark, $name, $note)
  return $r
}

Write-Host "=== ChaiPay Phase-1 smoke (read-only) ===" -ForegroundColor Cyan
try { $t = Login } catch { Write-Host "LOGIN FAILED: $($_.Exception.Message)" -ForegroundColor Red; exit 1 }
Write-Host ("login: OK token-length={0}`n" -f $t.Length) -ForegroundColor Green

# --- F-008 clearing file 3-stage / F-011 frozen statement ---
Check 'evidence clearing-files (F-008)' '/api/settlements/evidence/clearing-files' $t | Out-Null
Check 'evidence statements (F-011)' '/api/settlements/evidence/statements' $t | Out-Null
Check 'evidence statements by merchant' '/api/settlements/evidence/statements/merchant/MERSE0383' $t | Out-Null

# --- F-010 recon rerun protection / payout gate ---
Check 'bank-recon files (F-010)' '/api/bank-recon/files' $t | Out-Null
Check 'bank-recon diffs (F-010)' '/api/bank-recon/diffs' $t | Out-Null

# --- F-009 dispute bank-ref / evidence documents ---
$dr = Check 'dispute list (F-009)' '/api/disputes' $t
Check 'dispute by-bank-ref (F-009)' '/api/disputes/by-bank-ref?bankRefNo=NO-SUCH-BANK' $t | Out-Null
if ($dr -and $dr.data -and @($dr.data).Count -gt 0) {
  $no = @($dr.data)[0].disputeNo
  Check 'dispute documents (F-009)' "/api/disputes/$no/documents" $t | Out-Null
} else {
  Write-Host "SKIP   dispute documents (no dispute in db)"
}

# --- F-005 fx trace ---
Check 'fx deals (F-005)' '/api/fx/deals' $t | Out-Null
# Unknown ref must be a clean business 400, never a 500 (guard works)
Check 'fx trace unknown ref -> 400' '/api/fx/trace?refNo=NO-SUCH-REF' $t 400 | Out-Null

Write-Host ""
Write-Host ""
Write-Host ("RESULT: PASS={0} FAIL={1}" -f $script:pass, $script:fail) -ForegroundColor $(if ($script:fail -eq 0) { 'Green' } else { 'Red' })
Write-Host "Empty data arrays are EXPECTED right after DDL backfill (new tables have 0 rows)."
Write-Host "Guide: CP-DOC-204 in the docs folder (how to generate data & verify by SQL)."
if ($script:fail -gt 0) { exit 1 }
