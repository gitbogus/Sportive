# CI 전용 DB를 지우고 빈 DB로 다시 만든다.
# 백엔드가 시작될 때 Flyway 가 테이블을 만들고 DataSeeder 가 시드 데이터(관리자·회원·상품·주문)를 넣는다.
# 매 빌드 같은 데이터에서 시작하므로 회귀 테스트 결과가 이전 빌드에 영향을 받지 않는다.
#
# 필요: 환경 변수 DB_PASSWORD (postgres 비밀번호)
param(
    [string]$DbName = 'sportive_ci',
    [string]$DbUser = 'postgres',
    [string]$DbHost = 'localhost',
    [int]$DbPort = 5432,
    [string]$Psql = 'C:\Program Files\PostgreSQL\19\bin\psql.exe'
)
$ErrorActionPreference = 'Stop'

if ($DbName -notmatch '^[a-z_][a-z0-9_]*$') { throw "DB 이름 형식이 올바르지 않습니다: $DbName" }
# 개발 DB나 성능 테스트 DB를 실수로 지우지 않도록 막는다
if ($DbName -in 'sportive', 'sportive_perf', 'postgres') { throw "$DbName 은 CI 에서 지울 수 없는 DB 입니다." }
if (-not $env:DB_PASSWORD) { throw '환경 변수 DB_PASSWORD 가 없습니다.' }
if (-not (Test-Path $Psql)) { throw "psql 을 찾을 수 없습니다: $Psql" }

$env:PGPASSWORD = $env:DB_PASSWORD
$common = @('-h', $DbHost, '-p', $DbPort, '-U', $DbUser, '-d', 'postgres', '-v', 'ON_ERROR_STOP=1', '-q')

Write-Host "[reset-db] DROP/CREATE $DbName"
& $Psql @common -c "DROP DATABASE IF EXISTS $DbName WITH (FORCE);"
if ($LASTEXITCODE -ne 0) { throw "DROP DATABASE 실패 (exit $LASTEXITCODE)" }
& $Psql @common -c "CREATE DATABASE $DbName ENCODING 'UTF8' TEMPLATE template0;"
if ($LASTEXITCODE -ne 0) { throw "CREATE DATABASE 실패 (exit $LASTEXITCODE)" }
Write-Host "[reset-db] 완료"
