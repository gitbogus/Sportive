<#
.SYNOPSIS
  SPORTIVE JMeter 성능 테스트 실행 (기획서 6-6) — CLI 모드로 실행하고 HTML 리포트를 만든다.

.EXAMPLE
  .\run.ps1 -Pt PT-002 -Threads 100          # 동시 100명 (합격 기준 단계)
.EXAMPLE
  .\run.ps1 -Pt PT-003 -Stages               # 10 → 50 → 100 → 300 → 500명 차례로
.EXAMPLE
  .\run.ps1 -Pt PT-007 -Threads 100 -Stock 50  # 재고 50개에 100명 동시 결제 → 초과 판매 0건 확인
.EXAMPLE
  .\run.ps1 -Pt PT-001 -Threads 10 -Rampup 10 -Duration 60   # 짧게 연습

  결과: results\<PT>\<인원>users_<시각>\report\index.html
#>
param(
    [Parameter(Mandatory)]
    [ValidateSet('PT-001', 'PT-002', 'PT-003', 'PT-004', 'PT-005', 'PT-006', 'PT-007', 'PT-008')]
    [string]$Pt,
    [int[]]$Threads = @(10),
    [switch]$Stages,                 # 기획서 부하 단계 10·50·100·300·500명
    [int]$Rampup = 60,               # 램프업 1분
    [int]$Duration = 360,            # 램프업 1분 + 유지 5분
    [int]$Stock = 50,                # PT-007 테스트 상품 재고
    [string]$HostName = 'localhost',
    [int]$Port = 8082,               # 성능 테스트용 백엔드 (sportive_perf DB)
    [string]$JMeterHome = $(if ($env:JMETER_HOME) { $env:JMETER_HOME } else { 'C:\Users\bogus\Desktop\apache-jmeter-5.6.3' })
)

$ErrorActionPreference = 'Stop'

# 기획서 6-6 합격 기준 (동시 100명): 이름이 'PT-00x' 로 시작하는 측정 항목의 p95, 전체 오류율
$Criteria = @{
    'PT-001' = @{ P95 = 1000; Err = 1 }
    'PT-002' = @{ P95 = 2000 }
    'PT-003' = @{ P95 = 2000 }
    'PT-004' = @{ P95 = 1000 }
    'PT-005' = @{ P95 = 1000; Err = 1 }
    'PT-006' = @{ P95 = 2000; Err = 1 }
    'PT-007' = @{ Err = 0 }          # 초과 판매 검증 Assertion 이 실패하면 오류로 잡힌다
    'PT-008' = @{ P95 = 3000 }
}

function Show-Verdict([string]$pt, [int]$users, [string]$statsFile) {
    $stats = Get-Content $statsFile -Raw -Encoding UTF8 | ConvertFrom-Json
    $c = $Criteria[$pt]
    $ok = $true
    Write-Host ("  ── 판정 (기획서 기준{0}) ──" -f $(if ($users -ne 100 -and $pt -ne 'PT-007') { ", 합격 기준은 100명 단계" } else { '' }))
    foreach ($p in $stats.PSObject.Properties) {
        $s = $p.Value
        if ($p.Name -notlike "$pt*" -or -not $c.P95) { continue }
        $pass = $s.pct2ResTime -le $c.P95
        $ok = $ok -and $pass
        Write-Host ("  {0}  p95 {1:N0}ms (기준 {2:N0}ms)  평균 {3:N0}ms  TPS {4:N1}" -f $(if ($pass) { '합격' } else { '미달' }), $s.pct2ResTime, $c.P95, $s.meanResTime, $s.throughput) -NoNewline
        Write-Host "  $($p.Name)"
    }
    $total = $stats.Total
    $errLimit = if ($null -ne $c.Err) { $c.Err } else { 1 }
    $errPass = if ($errLimit -eq 0) { $total.errorCount -eq 0 } else { $total.errorPct -lt $errLimit }
    $ok = $ok -and $errPass
    Write-Host ("  {0}  오류율 {1:N2}% ({2}건, 기준 {3})" -f $(if ($errPass) { '합격' } else { '미달' }), $total.errorPct, $total.errorCount, $(if ($errLimit -eq 0) { '0건' } else { "$errLimit% 미만" }))
    Write-Host ("  => {0} {1}명: {2}" -f $pt, $users, $(if ($ok) { '합격' } else { '미달 — 원인 분석 필요' })) -ForegroundColor $(if ($ok) { 'Green' } else { 'Red' })
}

$jmeter =Join-Path $JMeterHome 'bin\jmeter.bat'
if (-not (Test-Path $jmeter)) { throw "JMeter 를 찾을 수 없습니다: $jmeter  (-JMeterHome 또는 환경 변수 JMETER_HOME 으로 지정)" }
foreach ($f in 'list_params.csv', 'keywords.csv', 'options.csv') {
    if (-not (Test-Path (Join-Path $PSScriptRoot "data\$f"))) { throw "data\$f 가 없습니다. README 의 'CSV 만들기' 를 먼저 실행하세요." }
}
if ($Stages) { $Threads = 10, 50, 100, 300, 500 }

foreach ($t in $Threads) {
    $out = Join-Path $PSScriptRoot ("results\{0}\{1}users_{2}" -f $Pt, $t, (Get-Date -Format 'yyyyMMdd-HHmmss'))
    New-Item -ItemType Directory -Force $out | Out-Null
    Write-Host ("[{0}] {1} / 동시 {2}명 시작 (램프업 {3}초, 전체 {4}초)" -f (Get-Date -Format 'HH:mm:ss'), $Pt, $t, $Rampup, $Duration)

    & $jmeter -n -t (Join-Path $PSScriptRoot 'sportive_perf.jmx') `
        "-Jpt=$Pt" "-Jthreads=$t" "-Jrampup=$Rampup" "-Jduration=$Duration" "-Jstock=$Stock" "-Jhost=$HostName" "-Jport=$Port" `
        -l "$out\result.jtl" -j "$out\jmeter.log" -e -o "$out\report"
    if ($LASTEXITCODE -ne 0) { throw "JMeter 실행 실패 (종료 코드 $LASTEXITCODE). 로그: $out\jmeter.log" }

    Write-Host "  리포트: $out\report\index.html"
    Show-Verdict $Pt $t "$out\report\statistics.json"
}
