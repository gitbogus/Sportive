# 빌드 결과물을 배포 폴더에 복사하고 백엔드·프론트엔드를 실행한다.
#   백엔드:     java -jar sportive.jar  (http://localhost:<BackendPort>/api/v1)
#   프론트엔드: node serve-frontend.mjs (http://localhost:<FrontendPort>, /api 는 백엔드로 전달)
# 두 프로세스는 빌드가 끝나도 계속 실행된다 (다음 배포 때 stop.ps1 로 교체).
#
# 필요: 환경 변수 DB_PASSWORD
param(
    [string]$Workspace = (Resolve-Path "$PSScriptRoot\..").Path,
    [string]$DeployDir = 'C:\Sportive-deploy',
    [int]$BackendPort = 8090,
    [int]$FrontendPort = 4173,
    [string]$DbName = 'sportive_ci',
    [string]$DbHost = 'localhost',
    [int]$DbPort = 5432,
    [string]$Java = 'java',
    [string]$Node = 'C:\Program Files\nodejs\node.exe',
    [int]$TimeoutSec = 180
)
$ErrorActionPreference = 'Stop'
if (-not $env:DB_PASSWORD) { throw '환경 변수 DB_PASSWORD 가 없습니다.' }

# 1) 이전 배포 중지
& "$PSScriptRoot\stop.ps1" -DeployDir $DeployDir -BackendPort $BackendPort -FrontendPort $FrontendPort

# 2) 결과물 복사
$jar = Get-ChildItem "$Workspace\backend\build\libs\*.jar" | Where-Object { $_.Name -notlike '*-plain.jar' } | Select-Object -First 1
if (-not $jar) { throw 'backend/build/libs 에 실행 jar 가 없습니다. 백엔드 빌드를 먼저 하세요.' }
$dist = "$Workspace\frontend\dist"
if (-not (Test-Path "$dist\index.html")) { throw 'frontend/dist 가 없습니다. 프론트엔드 빌드를 먼저 하세요.' }

New-Item -ItemType Directory -Force "$DeployDir\backend", "$DeployDir\frontend", "$DeployDir\logs" | Out-Null
Copy-Item $jar.FullName "$DeployDir\backend\sportive.jar" -Force
if (Test-Path "$DeployDir\frontend\dist") { Remove-Item "$DeployDir\frontend\dist" -Recurse -Force }
Copy-Item $dist "$DeployDir\frontend\dist" -Recurse
Copy-Item "$PSScriptRoot\serve-frontend.mjs" "$DeployDir\frontend\serve-frontend.mjs" -Force
$commit = if ($env:GIT_COMMIT) { $env:GIT_COMMIT } else { (& git -C $Workspace rev-parse HEAD 2>$null) }
@{ build = $env:BUILD_NUMBER; commit = $commit; deployedAt = (Get-Date).ToString('s') } |
    ConvertTo-Json | Set-Content "$DeployDir\version.json" -Encoding UTF8
Write-Host "[deploy] $($jar.Name), frontend dist -> $DeployDir"

# 3) 실행
# Jenkins 는 빌드가 끝나면 빌드 중 시작된 프로세스를 정리한다. 배포 서버는 남겨야 하므로 표식을 바꾼다.
$env:JENKINS_NODE_COOKIE = 'dontKillMe'
$env:BUILD_ID = 'dontKillMe'
$env:DB_URL = "jdbc:postgresql://${DbHost}:${DbPort}/${DbName}"
$env:SERVER_PORT = "$BackendPort"
$env:SEED_ENABLED = 'true'
# 회귀 테스트 중 데이터가 저절로 바뀌지 않도록 배치(미결제 자동 취소 · 자동 구매 확정 · 적립금 소멸)는 끈다
$env:JOBS_ENABLED = 'false'

function Start-Detached([string]$name, [string]$commandLine, [string]$workDir) {
    $log = "$DeployDir\logs\$name.log"
    # cmd /c 로 감싸서 출력은 로그 파일로 보내고, 창 없이 독립 실행한다
    # /s /c "..." : cmd 는 바깥 따옴표 한 쌍만 벗기므로 안쪽 따옴표(경로)가 그대로 유지된다
    $p = Start-Process -FilePath 'cmd.exe' -ArgumentList "/s /c `"$commandLine > `"$log`" 2>&1`"" `
        -WorkingDirectory $workDir -WindowStyle Hidden -PassThru
    Set-Content "$DeployDir\$name.pid" $p.Id
    Write-Host "[deploy] $name 시작 (PID $($p.Id)), 로그: $log"
}

Start-Detached 'backend' "`"$Java`" -Dfile.encoding=UTF-8 -jar sportive.jar" "$DeployDir\backend"
Start-Detached 'frontend' "`"$Node`" serve-frontend.mjs --dist dist --port $FrontendPort --api http://localhost:$BackendPort" "$DeployDir\frontend"

# 4) 상태 확인: 백엔드 API, 프론트엔드 화면, 프론트엔드를 거친 API 가 모두 200 이어야 한다
function Wait-Http([string]$url) {
    $deadline = (Get-Date).AddSeconds($TimeoutSec)
    while ((Get-Date) -lt $deadline) {
        try {
            $r = Invoke-WebRequest -Uri $url -UseBasicParsing -TimeoutSec 5
            if ($r.StatusCode -eq 200) { Write-Host "[deploy] OK $url"; return }
        } catch { }
        Start-Sleep -Seconds 2
    }
    Write-Host "----- backend.log (마지막 60줄) -----"
    Get-Content "$DeployDir\logs\backend.log" -Tail 60 -ErrorAction SilentlyContinue
    throw "응답 없음 ($TimeoutSec 초): $url"
}

Wait-Http "http://localhost:$BackendPort/api/v1/categories"
Wait-Http "http://localhost:$FrontendPort/"
Wait-Http "http://localhost:$FrontendPort/api/v1/categories"
Write-Host "[deploy] 배포 완료: http://localhost:$FrontendPort"
