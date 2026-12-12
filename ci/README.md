# SPORTIVE CI (Jenkins)

`main` 에 변경이 올라오면 Jenkins 가 소스를 받아 **빌드 → 배포 → API 회귀 테스트 → UI(E2E) 테스트**를 차례로 실행한다.
파이프라인 정의는 저장소 루트의 [`Jenkinsfile`](../Jenkinsfile).

## 파이프라인

| 단계 | 내용 | 실패 시 |
|---|---|---|
| Checkout | GitHub `main` 받기, 이전 테스트 결과 삭제 | 빌드 실패 |
| Build (병렬) | 백엔드 `gradlew bootJar` / 프론트엔드 `npm ci` + `npm run build` | 빌드 실패 |
| Deploy | 이전 배포 중지 → CI DB 초기화 → jar·dist 를 `C:\Sportive-deploy` 에 복사 → 실행 → 상태 확인 | 빌드 실패 |
| API Test | Postman 컬렉션을 Newman 으로 실행 (요청 65개) | UNSTABLE (다음 단계는 계속) |
| UI Test | Playwright E2E TC-001~010 을 배포된 화면에 실행 | UNSTABLE |
| post | JUnit 결과 집계, 리포트·실패 스크린샷·서버 로그 보관 | - |

- **회귀 테스트**: 매 빌드 CI 전용 DB(`sportive_ci`)를 지우고 시드 데이터로 다시 시작하므로, 이전 빌드나 개발 DB 상태에 영향을 받지 않는다.
- **E2E 테스트**: 실제 배포된 화면(4173)과 API(8090)에 대해 화면 → API → DB 까지 확인한다.
- **트리거**: 5분마다 `main` 변경 확인(`pollSCM`). localhost Jenkins 는 GitHub 웹훅을 받을 수 없어서다. 수동 실행은 `Build with Parameters`.
- **동시 실행 금지**: 배포 포트와 CI DB 를 같이 쓰므로 빌드는 한 번에 하나씩 돈다.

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
2. **작업 만들기**: 새로운 Item → 이름 `Sportive` → `Pipeline`
   - Pipeline → Definition: `Pipeline script from SCM`, SCM: `Git`
   - Repository URL: `https://github.com/gitbogus/Sportive.git`, Branch: `*/main`, Script Path: `Jenkinsfile`
3. `지금 빌드` 를 한 번 실행한다. 첫 빌드에서 Jenkinsfile 의 파라미터와 5분 주기 트리거가 작업에 등록된다.

필요한 Jenkins 플러그인: Pipeline, Git, JUnit, Credentials Binding (기본 추천 플러그인에 포함).

## 실행 환경 메모

Jenkins 는 Windows 서비스(LocalSystem 계정)로 돌기 때문에 사용자 PATH 를 모른다.

- Java 21, Node.js, Git: 시스템 PATH 사용 (`C:\Program Files\...`)
- Python: [`find-python.ps1`](find-python.ps1) 이 `PYTHON_EXE` → PATH → Program Files → 사용자 설치 폴더 순으로 찾는다. 못 찾으면 Jenkins 전역 환경 변수 `PYTHON_EXE` 를 지정한다.
- 브라우저: PC 에 설치된 Chrome (`PW_CHANNEL=chrome`), 화면 없이(headless) 실행
- Gradle·Playwright 내려받기 파일은 `%JENKINS_HOME%\tools-cache` 에 두고 빌드끼리 같이 쓴다.
- psql: `C:\Program Files\PostgreSQL\19\bin\psql.exe`

## 결과 보기

빌드 화면에서:

- **Test Result**: API·UI 테스트 케이스별 성공/실패 (JUnit)
- **Build Artifacts**
  - `reports/api/newman-report.html`: API 테스트 상세 리포트 (요청·응답·검증)
  - `reports/ui/playwright-junit.xml`, `test/playwright/test-results/`: 실패한 UI 테스트의 스크린샷·영상·trace
  - `reports/backend.log`, `reports/frontend.log`: 배포 서버 로그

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
| [`../Jenkinsfile`](../Jenkinsfile) | 파이프라인 정의 |
| [`deploy.ps1`](deploy.ps1) | 결과물 복사, 서버 실행, 상태 확인 |
| [`stop.ps1`](stop.ps1) | 배포 서버 중지 (PID 파일, CI 포트) |
| [`reset-db.ps1`](reset-db.ps1) | CI DB 초기화 (개발·성능 DB 는 지우지 못하게 막음) |
| [`run-api-tests.ps1`](run-api-tests.ps1) | Newman 실행, JUnit·HTML 리포트 |
| [`run-ui-tests.ps1`](run-ui-tests.ps1) | Playwright 실행, JUnit 리포트 |
| [`serve-frontend.mjs`](serve-frontend.mjs) | 빌드된 화면 서빙 + `/api` 를 백엔드로 전달 (외부 패키지 없음) |
| [`find-python.ps1`](find-python.ps1) | Python 위치 찾기 |
| [`package.json`](package.json) | Newman 버전 고정 |
