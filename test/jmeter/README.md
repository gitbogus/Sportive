# SPORTIVE 성능 테스트 (JMeter)

기획서 **6-6 성능 테스트 계획**(PT-001~PT-008)을 JMeter 5.6 으로 측정한다.
대용량 데이터는 개발 DB 와 분리된 **성능 테스트 전용 DB `sportive_perf`** 에 넣고, 그 DB 를 쓰는 백엔드를 **8082 포트**에 따로 띄운다
(8080 개발 서버·5173 홈페이지는 그대로 둔다).

| 파일 | 내용 |
|---|---|
| [`sportive_perf.jmx`](sportive_perf.jmx) | 테스트 계획. 시나리오마다 Thread Group 하나 (`-Jpt` 로 고른 것만 실행) |
| [`run.ps1`](run.ps1) | 실행 스크립트 — CLI 모드 실행, HTML 리포트, 합격 기준 판정 |
| [`sql/generate_bulk.sql`](sql/generate_bulk.sql) | 대용량 데이터 생성 (기획서 1-7, 4-5) |
| [`sql/export_csv.sql`](sql/export_csv.sql) | JMeter 입력 CSV 만들기 (`data/`) |
| `results/` | 실행 결과 (git 제외) |

## 시나리오와 합격 기준 (동시 100명)

| ID | 대상 | 요청 | 합격 기준 |
|---|---|---|---|
| PT-001 | 메인 페이지 | 비회원 메인 화면: `GET /categories` + 인기순·최신순 상품 8개 (트랜잭션 1개로 측정) | p95 1초, 오류율 1% 미만 |
| PT-002 | 상품 목록 | `GET /products` 카테고리·정렬·페이지를 CSV 로 바꿔 가며 | p95 2초 |
| PT-003 | 상품 검색 | `GET /products?q=` 검색어 CSV | p95 2초 |
| PT-004 | 주문 이력 | 회원 로그인 → `GET /orders` → 첫 주문 `GET /orders/{orderNo}` | p95 1초 |
| PT-005 | 장바구니 | 담기 → 조회 → 수량 변경 → 삭제 (매번 비워서 한도에 안 걸리게) | p95 1초, 오류율 1% 미만 |
| PT-006 | 주문 생성 | 바로 구매 `POST /orders` → `POST /payments`(1111, 매번 새 멱등성 키) | p95 2초, 오류율 1% 미만 |
| PT-007 | 재고 차감 | 관리자가 재고 N개 상품 등록 → 회원 M명이 주문 후 **동시에** 결제(Synchronizing Timer) → 남은 재고·재고 이력 검증 | 초과 판매 0건 (판매 수량 = 재고 감소량) |
| PT-008 | 관리자 통계 | `GET /admin/dashboard`, `/admin/sales` 최근 30일·1년 | p95 3초 |

- 회원 시나리오는 스레드마다 다른 성능 회원(`perf1`, `perf2` …)으로 **스레드당 한 번** 로그인하고 토큰을 재사용한다. 로그인 요청도 결과에 따로 나온다. 로그인이 실패하면(타임아웃 등) 그 반복의 요청은 보내지 않고 다음 반복에서 다시 로그인한다. 토큰 없이 401이 쏟아져 결과가 왜곡되는 것을 막기 위해서다.
- 요청 사이에 생각 시간 0.5~1.5초를 둔다 (`-Jthink`, `-JthinkRange` 로 조정). 실제 사용자처럼 쉬지 않고 최대 부하를 보려면 `-Jthink=0 -JthinkRange=0`.
- 부하 단계: 10 → 50 → **100(합격 기준)** → 300 → 500명(한계 확인), 각 단계 **램프업 1분 + 유지 5분**.

## 1. 성능 테스트 DB 준비 (처음 한 번)

PowerShell 기준. `psql` 은 `C:\Program Files\PostgreSQL\19\bin\psql.exe` 에 있다.

```powershell
$env:PGPASSWORD = '<postgres 비밀번호>'       # backend/src/main/resources/application-local.yml 의 값
$psql = 'C:\Program Files\PostgreSQL\19\bin\psql.exe'

& $psql -h localhost -U postgres -c "CREATE DATABASE sportive_perf ENCODING 'UTF8' TEMPLATE template0"
```

### 성능 테스트용 백엔드 실행 (8082)

새 터미널에서 실행하고 켜 둔다. 처음 실행하면 Flyway 가 스키마를 만들고 시드 데이터(admin·user1 … 상품 약 240개)가 들어간다.

```powershell
cd backend
$env:DB_URL = 'jdbc:postgresql://localhost:5432/sportive_perf'
$env:SERVER_PORT = '8082'
.\gradlew.bat bootRun
```

### 대용량 데이터 넣기

백엔드가 뜬 뒤(시드 데이터가 들어간 뒤) 실행한다. 기획서 권장대로 단계별로 키운다.

| 단계 | 회원 | 상품 | 주문 | 걸리는 시간 (이 PC) |
|---|---|---|---|---|
| 1 (연습) | 10,000 | 10,000 | 100,000 | 약 25초 (측정) |
| 2 (목표, 기획서 1-7) | 100,000 | 100,000 | 1,000,000 | 약 5분 (1단계로 추정) |

값을 빼면 2단계 목표치로 만든다.

```powershell
cd test\jmeter\sql
$env:PGCLIENTENCODING = 'UTF8'
& $psql -h localhost -U postgres -d sportive_perf -v members=100000 -v products=100000 -v orders=1000000 -f generate_bulk.sql
```

만들어지는 데이터 (모두 가상 데이터):

- 회원 `perf1`~`perfN`, 비밀번호 `Test1234!`
- 상품 `PRF-0000001`~ (판매 중 90%), 상품마다 옵션 2개 (재고 0 약 5%), 입고 이력
- 주문: 최근 2년에 분산, 주문당 상품 1~3개, **상위 20% 상품에 판매량 약 80%**, 결제 성공 95%·실패 5%, 주문 상태 이력, 구매 확정 상품의 약 30% 리뷰
- 주문번호는 백엔드 규칙(`ORD-서울날짜-주문ID`)과 같아 이후 API 로 생기는 주문과 겹치지 않는다. 주문 금액 = 상품 합계 + 배송비(5만 원 미만 3,000원).

### 단계를 바꿀 때 (DB 다시 만들기)

`generate_bulk.sql` 은 데이터가 이미 있으면 멈춘다. 단계를 바꾸려면:

1. 8082 백엔드를 끈다 (`Ctrl + C`).
2. `& $psql -h localhost -U postgres -c "DROP DATABASE sportive_perf WITH (FORCE)"` 후 위의 `CREATE DATABASE` 를 다시 실행한다.
3. 8082 백엔드를 다시 켠다 (스키마·시드 데이터 생성).
4. `generate_bulk.sql` 을 새 단계 값으로 실행하고, 아래 CSV 도 다시 만든다.

### CSV 만들기

데이터를 넣거나 바꿀 때마다 실행한다 (옵션 ID 가 DB 마다 다르다).

```powershell
cd test\jmeter\data
& $psql -h localhost -U postgres -d sportive_perf -f ..\sql\export_csv.sql
```

| 파일 | 쓰는 곳 | 내용 |
|---|---|---|
| `list_params.csv` | PT-002 | 카테고리 ID, 정렬, 페이지 2,000줄 |
| `keywords.csv` | PT-003 | 상품명 앞말·카테고리명·브랜드·조합 검색어 |
| `options.csv` | PT-005·006 | 판매 중이고 재고 100개 이상인 옵션 ID 5,000개 |

## 2. 실행

8082 백엔드가 켜져 있어야 한다. Windows 기본 설정에서는 스크립트 실행이 막혀 있으므로 `-ExecutionPolicy Bypass` 로 실행한다.

```powershell
cd test\jmeter
powershell -ExecutionPolicy Bypass -File .\run.ps1 -Pt PT-002 -Threads 100        # 동시 100명 (약 6분)
powershell -ExecutionPolicy Bypass -File .\run.ps1 -Pt PT-002 -Stages             # 10→50→100→300→500명 (약 30분)
powershell -ExecutionPolicy Bypass -File .\run.ps1 -Pt PT-007 -Threads 100 -Stock 50
powershell -ExecutionPolicy Bypass -File .\run.ps1 -Pt PT-001 -Threads 10 -Rampup 10 -Duration 60   # 짧게 연습
```

끝나면 합격 기준과 비교한 판정을 출력하고, 결과를 `results\<PT>\<인원>users_<시각>\` 에 남긴다.

```
  ── 판정 (기획서 기준) ──
  합격  p95 321ms (기준 3,000ms)  평균 213ms  TPS 0.8  PT-008 GET /admin/dashboard
  합격  오류율 0.00% (0건, 기준 1% 미만)
  => PT-008 100명: 합격
```

- `report\index.html` — JMeter HTML 리포트 (평균·p90/95/99 응답시간, TPS, 오류율, 시간대별 그래프)
- `result.jtl` — 요청별 원본 결과, `jmeter.log` — 실행 로그

| `run.ps1` 옵션 | 기본값 | 설명 |
|---|---|---|
| `-Pt` | (필수) | `PT-001` ~ `PT-008` |
| `-Threads` | `10` | 동시 사용자 수. 여러 개면 차례로 (`-Threads 10,50,100`) |
| `-Stages` | | 10·50·100·300·500명 차례로 |
| `-Rampup` / `-Duration` | `60` / `360` | 램프업 / 전체 시간(초). 360 = 램프업 1분 + 유지 5분 |
| `-Stock` | `50` | PT-007 테스트 상품 재고 (`-Threads` 가 동시 결제 인원) |
| `-HostName` / `-Port` | `localhost` / `8082` | 대상 백엔드 |
| `-JMeterHome` | `JMETER_HOME` 또는 `C:\Users\bogus\Desktop\apache-jmeter-5.6.3` | JMeter 설치 위치 |

### GUI 로 계획 보기·고치기

측정은 GUI 가 아닌 CLI 로 한다 (기획서 6-6 팁). GUI 는 계획을 보거나 고치고, 요청이 맞게 가는지 확인할 때 쓴다.

```powershell
& 'C:\Users\bogus\Desktop\apache-jmeter-5.6.3\bin\jmeter.bat' -t .\sportive_perf.jmx -Jpt=PT-002 -Jthreads=2 -Jduration=30
```

GUI 에서 실행해 응답을 보려면 테스트 계획 맨 아래 꺼 둔 "결과 트리 (GUI 디버그용)" 를 켠다.
어떤 시나리오가 실행될지는 `-Jpt` 로 정해진다 (주지 않으면 PT-001).

## 주의

- **8082(백엔드)로 직접** 측정한다. 5173 은 Vite 개발 서버를 한 번 더 거치므로 결과가 왜곡된다.
- JMeter 와 서버·DB 가 **같은 PC** 에서 돌면 서로 CPU 를 나눠 쓴다. 결과서에 이 사실을 함께 적는다 (기획서 6-6).
- PT-005·006·007 은 데이터를 바꾼다 (주문·결제가 쌓이고 재고가 줄어든다). 성능 DB 에서만 실행한다.
- 결과서에는 **튜닝 전 → 원인 분석(EXPLAIN, 슬로 쿼리 로그) → 개선 → 튜닝 후** 를 함께 남긴다 (기획서 6-6).
- CPU·메모리·DB 커넥션 수(기획서 측정 항목)는 지금 백엔드에 Actuator 가 없어 JMeter 로는 나오지 않는다. 측정 중 작업 관리자나 `pg_stat_activity` 로 따로 본다.
