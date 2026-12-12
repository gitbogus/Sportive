# CI 배포 환경(백엔드·프론트엔드)을 멈춘다.
# deploy.ps1 이 남긴 PID 파일로 프로세스 트리를 종료하고, 그래도 포트를 잡고 있는 java/node 가 있으면 정리한다.
param(
    [string]$DeployDir = 'C:\Sportive-deploy',
    [int]$BackendPort = 8090,
    [int]$FrontendPort = 4173
)
$ErrorActionPreference = 'Continue'

foreach ($name in 'backend', 'frontend') {
    $pidFile = Join-Path $DeployDir "$name.pid"
    if (Test-Path $pidFile) {
        $procId = (Get-Content $pidFile -Raw).Trim()
        if ($procId -and (Get-Process -Id $procId -ErrorAction SilentlyContinue)) {
            Write-Host "[stop] $name (PID $procId)"
            & taskkill.exe /PID $procId /T /F | Out-Null
        }
        Remove-Item $pidFile -Force -ErrorAction SilentlyContinue
    }
}

# PID 파일이 없거나 어긋난 경우: CI 전용 포트를 잡은 java/node 만 정리한다
foreach ($port in $BackendPort, $FrontendPort) {
    $conns = Get-NetTCPConnection -State Listen -LocalPort $port -ErrorAction SilentlyContinue
    foreach ($c in $conns) {
        $p = Get-Process -Id $c.OwningProcess -ErrorAction SilentlyContinue
        if ($p -and $p.ProcessName -in 'java', 'node') {
            Write-Host "[stop] port $port 의 $($p.ProcessName) (PID $($p.Id))"
            & taskkill.exe /PID $p.Id /T /F | Out-Null
        }
    }
}

# 포트가 풀릴 때까지 잠깐 기다린다
$deadline = (Get-Date).AddSeconds(20)
while ((Get-Date) -lt $deadline) {
    $busy = Get-NetTCPConnection -State Listen -LocalPort $BackendPort, $FrontendPort -ErrorAction SilentlyContinue
    if (-not $busy) { break }
    Start-Sleep -Milliseconds 500
}
exit 0
