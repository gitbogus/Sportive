# Postman 컬렉션을 Newman 으로 실행한다 (API 회귀 테스트).
# 결과: reports\api\newman-junit.xml (Jenkins 테스트 결과), reports\api\newman-report.html
param(
    [string]$Workspace = (Resolve-Path "$PSScriptRoot\..").Path,
    [string]$BaseUrl = 'http://localhost:8090/api/v1'
)
$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = [Text.Encoding]::UTF8

$out = "$Workspace\reports\api"
New-Item -ItemType Directory -Force $out | Out-Null

# Newman 은 ci/package.json 에 버전을 고정해 두고 package-lock 그대로 설치한다
Push-Location $PSScriptRoot
try {
    & npm.cmd ci --no-audit --no-fund --loglevel=error
    if ($LASTEXITCODE -ne 0) { throw "npm ci 실패 (exit $LASTEXITCODE)" }
} finally { Pop-Location }

$newman = "$PSScriptRoot\node_modules\.bin\newman.cmd"
& $newman run "$Workspace\postman\Sportive.postman_collection.json" `
    --env-var "baseUrl=$BaseUrl" `
    --reporters 'cli,junit,htmlextra' `
    --reporter-junit-export "$out\newman-junit.xml" `
    --reporter-htmlextra-export "$out\newman-report.html" `
    --reporter-htmlextra-title 'SPORTIVE API 회귀 테스트' `
    --color off --disable-unicode
$code = $LASTEXITCODE
Write-Host "[api-test] newman exit $code"
exit $code
