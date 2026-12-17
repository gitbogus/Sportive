# SPORTIVE CI (Jenkins)

`main` 에 변경이 올라오면 Jenkins 가 **웹사이트 배포 → API 테스트 → UI 테스트** 파이프라인을 차례로 실행한다.
Jenkins 의 `Sportive` 폴더에 파이프라인 3개가 있고, 앞 파이프라인이 끝나면 다음 파이프라인을 같은 커밋으로 실행한다.

```
1-Deploy ──성공──▶ 2-API-Test ──성공·UNSTABLE──▶ 3-UI-Test
```

| 파이프라인 | 정의 파일 | 단계 | 다음으로 넘어가는 조건 |
|---|---|---|---|
| **1-Deploy** 웹사이트 배포 | [`jenkins/1-deploy.Jenkinsfile`](jenkins/1-deploy.Jenkinsfile) | Checkout → Build(백엔드 `bootJar` / 프론트엔드 `npm run build` 병렬) → **Unit Test**(JUnit 단위 · 통합 224개) → Reset DB → Deploy(복사·실행·상태 확인) | 성공하면 2-API-Test 실행. 단위 테스트 · 빌드 · 배포가 실패하면 배포 · 테스트하지 않음 |
| **2-API-Test** API 회귀 테스트 | [`jenkins/2-api-test.Jenkinsfile`](jenkins/2-api-test.Jenkinsfile) | Checkout(배포한 커밋) → 배포 확인 → Newman(요청 249개) | 성공 또는 실패한 테스트가 있어도(UNSTABLE) 3-UI-Test 실행 |
| **3-UI-Test** UI E2E 테스트 | [`jenkins/3-ui-test.Jenkinsfile`](jenkins/3-ui-test.Jenkinsfile) | Checkout(배포한 커밋) → 배포 확인 → Playwright TC-001~010, TC-301·302·305~309·311·312 | - |

- **단위 · 통합 테스트**: 1-Deploy 의 Unit Test 단계가 `gradlew test` 를 실행하고 결과를 Jenkins 테스트 결과(JUnit)로 보여 준다. 하나라도 실패하면 배포하지 않는다. Jenkins PC 에 Docker 가 없어 Testcontainers 대신 로컬 PostgreSQL 의 `sportive_ci_test` DB 를 매번 지우고 새로 만들어 쓴다 (`TEST_DB_URL`).
- **배치 끄기**: 배포한 CI 서버는 `JOBS_ENABLED=false` 로 실행해 미결제 자동 취소 · 자동 구매 확정이 테스트 데이터를 바꾸지 않게 한다 (배치 로직은 JUnit 에서 고정 시계로 확인).
- **회귀 테스트**: 1-Deploy 가 매번 CI 전용 DB(`sportive_ci`)를 지우고 시드 데이터로 다시 시작하므로, 이전 빌드나 개발 DB 상태에 영향을 받지 않는다.
- **E2E 테스트**: 실제 배포된 화면(4173)과 API(8090)에 대해 화면 → API → DB 까지 확인한다.
- **같은 커밋 보장**: 1-Deploy 가 배포한 커밋을 `SOURCE_COMMIT` 파라미터로 넘겨, 테스트 코드도 그 커밋 기준으로 실행한다.
- **트리거**: 1-Deploy 가 5분마다 `main` 변경 확인(`pollSCM`). localhost Jenkins 는 GitHub 웹훅을 받을 수 없어서다.
- **따로 실행**: 테스트 파이프라인만 다시 돌릴 수 있다 (`SOURCE_COMMIT` 을 비우면 `main` 최신 테스트 코드). 배포가 안 되어 있으면 "배포 확인" 단계에서 멈춘다.
- **결과 표시**: 실패한 테스트가 있으면 UNSTABLE(노란색), 빌드·배포·환경 오류는 FAILURE(빨간색).

## 포트

| 용도 | 포트 |
|---|---|
| 개발 (vite / Spring Boot) | 5173 / 8080 |
| Jenkins | 8081 |
| 성능 테스트 백엔드 | 8082 |
| **CI 배포 프론트엔드 / 백엔드** | **4173 / 8090** |

배포된 서버는 빌드가 끝나도 계속 실행된다. 빌드가 성공하면 http://localhost:4173 에서 최신 `main` 을 볼 수 있다.

## 처음 설정 (한 번)

1. **PostgreSQL 비밀번호 등록**: Jenkins 관리 → Credentials → System → Global → Add Credentials
   - Kind: `Secret text`, ID: `sportive-db-password`, Secret: postgres 비밀번호
2. **폴더 만들기**: 새로운 Item → 이름 `Sportive` → `Folder`
3. **파이프라인 3개 만들기**: `Sportive` 폴더 안에서 새로운 Item → `Pipeline`, 각각 아래처럼 설정
   - Definition: `Pipeline script from SCM`, SCM: `Git`, Repository URL: `https://github.com/gitbogus/Sportive.git`, Branch: `*/main`

   | 이름 | Script Path |
   |---|---|
   | `1-Deploy` | `ci/jenkins/1-deploy.Jenkinsfile` |
   | `2-API-Test` | `ci/jenkins/2-api-test.Jenkinsfile` |
   | `3-UI-Test` | `ci/jenkins/3-ui-test.Jenkinsfile` |
4. `1-Deploy` 를 한 번 실행한다. 첫 빌드에서 파라미터와 5분 주기 트리거가 등록되고, 끝나면 테스트 파이프라인이 이어서 돈다.
5. **Git 경로**: Jenkins 서비스가 git 을 못 찾으면(`Cannot run program "git.exe"`) Jenkins 관리 → Tools → Git installations 의 Path 를 `C:\Program Files\Git\cmd\git.exe` 로 지정한다.

필요한 Jenkins 플러그인: Pipeline, Git, JUnit, Credentials Binding, Folders (기본 추천 플러그인에 포함).

## 실행 환경 메모

Jenkins 는 Windows 서비스(LocalSystem 계정)로 돌기 때문에 사용자 PATH 를 모른다.

- Java 21, Node.js, Git: 시스템 PATH 사용 (`C:\Program Files\...`)
- Python: [`find-python.ps1`](find-python.ps1) 이 `PYTHON_EXE` → PATH → Program Files → 사용자 설치 폴더 순으로 찾는다. 못 찾으면 Jenkins 전역 환경 변수 `PYTHON_EXE` 를 지정한다.
- 브라우저: PC 에 설치된 Chrome (`PW_CHANNEL=chrome`), 화면 없이(headless) 실행
- Gradle·Playwright 내려받기 파일은 `%JENKINS_HOME%\tools-cache` 에 두고 빌드끼리 같이 쓴다.
- psql: `C:\Program Files\PostgreSQL\19\bin\psql.exe`

## 결과 보기

각 파이프라인의 빌드 화면에서:

- **Test Result**: API·UI 테스트 케이스별 성공/실패 (JUnit)
- **Build Artifacts**
  - 1-Deploy: `reports/backend.log`, `reports/frontend.log` (배포 서버 로그)
  - 2-API-Test: `reports/api/newman-report.html` (요청·응답·검증 상세 리포트)
  - 3-UI-Test: `test/playwright/test-results/` (실패한 테스트의 스크린샷·영상·trace)

## 로컬에서 같은 과정 실행

Jenkins 없이 PowerShell 에서 단계별로 돌릴 수 있다 (저장소 루트에서).

```powershell
$env:DB_PASSWORD = '<postgres 비밀번호>'
cd backend;  .\gradlew.bat clean bootJar; cd ..
cd frontend; npm ci; npm run build; cd ..
.\ci\reset-db.ps1                      # sportive_ci 초기화
.\ci\deploy.ps1                        # 4173 / 8090 실행
.\ci\run-api-tests.ps1
.\ci\run-ui-tests.ps1
.\ci\stop.ps1                          # 배포 중지
```

## 파일

| 파일 | 역할 |
|---|---|
| [`jenkins/1-deploy.Jenkinsfile`](jenkins/1-deploy.Jenkinsfile) | 1-Deploy 파이프라인 |
| [`jenkins/2-api-test.Jenkinsfile`](jenkins/2-api-test.Jenkinsfile) | 2-API-Test 파이프라인 |
| [`jenkins/3-ui-test.Jenkinsfile`](jenkins/3-ui-test.Jenkinsfile) | 3-UI-Test 파이프라인 |
| [`deploy.ps1`](deploy.ps1) | 결과물 복사, 서버 실행, 상태 확인 |
| [`stop.ps1`](stop.ps1) | 배포 서버 중지 (PID 파일, CI 포트) |
| [`reset-db.ps1`](reset-db.ps1) | CI DB 초기화 (개발·성능 DB 는 지우지 못하게 막음) |
| [`run-api-tests.ps1`](run-api-tests.ps1) | Newman 실행, JUnit·HTML 리포트 |
| [`run-ui-tests.ps1`](run-ui-tests.ps1) | Playwright 실행, JUnit 리포트 |
| [`serve-frontend.mjs`](serve-frontend.mjs) | 빌드된 화면 서빙 + `/api` 를 백엔드로 전달 (외부 패키지 없음) |
| [`find-python.ps1`](find-python.ps1) | Python 위치 찾기 |
| [`package.json`](package.json) | Newman 버전 고정 |
