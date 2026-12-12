# Playwright E2E(UI) 테스트를 배포된 화면에 대해 실행한다.
# 결과: reports\ui\playwright-junit.xml, 실패 시 test\playwright\test-results\ (스크린샷·영상·trace)
#
# 필요: 환경 변수 DB_PASSWORD (TC-002·003·009·010 의 DB 확인용)
param(
    [string]$Workspace = (Resolve-Path "$PSScriptRoot\..").Path,
    [string]$BaseUrl = 'http://localhost:4173',
    [string]$DbName = 'sportive_ci',
    [string]$Channel = 'chrome'
)
$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = [Text.Encoding]::UTF8
$env:PYTHONIOENCODING = 'utf-8'
$env:PYTHONUTF8 = '1'

$pw = "$Workspace\test\playwright"
$out = "$Workspace\reports\ui"
New-Item -ItemType Directory -Force $out | Out-Null

# 1) 가상 환경 (워크스페이스에 한 번 만들고 다음 빌드부터 재사용)
$venvPy = "$pw\.venv\Scripts\python.exe"
if (-not (Test-Path $venvPy)) {
    $python = & "$PSScriptRoot\find-python.ps1"
    if ($LASTEXITCODE -ne 0) { throw 'Python 을 찾지 못했습니다.' }
    Write-Host "[ui-test] venv 생성: $python"
    & $python -m venv "$pw\.venv"
    if ($LASTEXITCODE -ne 0) { throw 'venv 생성 실패' }
}
& $venvPy -m pip install -q --disable-pip-version-check -r "$pw\requirements.txt"
if ($LASTEXITCODE -ne 0) { throw 'pip install 실패' }

# 2) 실패 영상 저장에 필요한 ffmpeg (이미 있으면 건너뜀). 브라우저는 PC 에 설치된 Chrome 을 쓴다.
if (-not $env:PLAYWRIGHT_BROWSERS_PATH) { $env:PLAYWRIGHT_BROWSERS_PATH = "$Workspace\.pw-browsers" }
& "$pw\.venv\Scripts\playwright.exe" install ffmpeg
if ($LASTEXITCODE -ne 0) { throw 'playwright install ffmpeg 실패' }

# 3) 실행
$env:BASE_URL = $BaseUrl
$env:DB_NAME = $DbName
$env:PW_CHANNEL = $Channel
Push-Location $pw
try {
    if (Test-Path 'test-results') { Remove-Item 'test-results' -Recurse -Force }
    & $venvPy -m pytest --junitxml "$out\playwright-junit.xml" -o junit_family=xunit2
    $code = $LASTEXITCODE
} finally { Pop-Location }
Write-Host "[ui-test] pytest exit $code"
exit $code
