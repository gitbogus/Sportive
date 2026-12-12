# Python 3.10 이상 실행 파일 경로를 찾아 출력한다.
# Jenkins 서비스(LocalSystem)는 사용자 PATH 를 모르기 때문에, 사용자 설치 위치까지 찾아본다.
# 순서: 환경 변수 PYTHON_EXE → PATH 의 python → Program Files → 사용자 폴더(AppData\Local\Programs\Python)
$ErrorActionPreference = 'SilentlyContinue'

function Test-Python([string]$exe) {
    if (-not $exe -or -not (Test-Path $exe)) { return $false }
    $v = & $exe -c "import sys; print(sys.version_info >= (3, 10))" 2>$null
    return ($v -eq 'True')
}

$candidates = @()
if ($env:PYTHON_EXE) { $candidates += $env:PYTHON_EXE }
$onPath = (Get-Command python.exe -ErrorAction SilentlyContinue).Source
# WindowsApps 의 python.exe 는 스토어 설치 안내용이라 제외
if ($onPath -and $onPath -notlike '*WindowsApps*') { $candidates += $onPath }
$candidates += Get-ChildItem 'C:\Program Files\Python3*\python.exe' | Sort-Object FullName -Descending | ForEach-Object FullName
$candidates += Get-ChildItem 'C:\Users\*\AppData\Local\Programs\Python\Python3*\python.exe' | Sort-Object FullName -Descending | ForEach-Object FullName

foreach ($c in $candidates) {
    if (Test-Python $c) { Write-Output $c; exit 0 }
}
Write-Error 'Python 3.10 이상을 찾지 못했습니다. Jenkins 환경 변수 PYTHON_EXE 에 python.exe 경로를 지정하세요.'
exit 1
