// SPORTIVE CI 파이프라인: 빌드 → 배포 → API 회귀 테스트 → UI(E2E) 테스트
//
// 실행 환경: Windows 의 로컬 Jenkins (서비스 계정 LocalSystem)
// 사전 준비: Jenkins Credentials 에 Secret text 'sportive-db-password' (PostgreSQL postgres 비밀번호)
// 자세한 설명: ci/README.md
pipeline {
    agent any

    options {
        skipDefaultCheckout()              // Checkout 단계에서 한 번만 받는다
        disableConcurrentBuilds()          // 배포 포트와 CI DB 를 같이 쓰므로 한 번에 하나만
        buildDiscarder(logRotator(numToKeepStr: '30'))
        timeout(time: 45, unit: 'MINUTES')
    }

    // GitHub 웹훅은 localhost 로 들어올 수 없으므로 5분마다 main 변경을 확인한다
    triggers {
        pollSCM('H/5 * * * *')
    }

    parameters {
        booleanParam(name: 'RESET_DB', defaultValue: true,
            description: 'CI DB(sportive_ci)를 지우고 시드 데이터로 새로 시작한다 (회귀 테스트는 켜 두는 것을 권장)')
        booleanParam(name: 'RUN_API_TESTS', defaultValue: true, description: 'Postman(Newman) API 회귀 테스트')
        booleanParam(name: 'RUN_UI_TESTS', defaultValue: true, description: 'Playwright UI E2E 테스트')
    }

    environment {
        DEPLOY_DIR    = 'C:\\Sportive-deploy'
        BACKEND_PORT  = '8090'
        FRONTEND_PORT = '4173'
        CI_DB         = 'sportive_ci'
        DB_PASSWORD   = credentials('sportive-db-password')
        // Gradle·Playwright 내려받기 파일을 빌드마다 다시 받지 않도록 Jenkins 홈 아래에 둔다
        GRADLE_USER_HOME         = "${env.JENKINS_HOME}\\tools-cache\\gradle"
        PLAYWRIGHT_BROWSERS_PATH = "${env.JENKINS_HOME}\\tools-cache\\ms-playwright"
        PATH = "C:\\Program Files\\nodejs;C:\\Program Files\\Git\\cmd;${env.PATH}"
    }

    stages {
        stage('Checkout') {
            steps {
                checkout scm
                // 이전 빌드의 테스트 결과가 섞이지 않도록 지운다
                powershell "Remove-Item reports, test/playwright/test-results -Recurse -Force -ErrorAction SilentlyContinue; exit 0"
                powershell 'git log -1 --format="%h %an %s"'
            }
        }

        stage('Build') {
            parallel {
                stage('Backend') {
                    steps {
                        dir('backend') {
                            bat 'gradlew.bat clean bootJar --no-daemon --console=plain'
                        }
                    }
                }
                stage('Frontend') {
                    steps {
                        dir('frontend') {
                            bat 'npm ci --no-audit --no-fund --loglevel=error'
                            bat 'npm run build'
                        }
                    }
                }
            }
        }

        stage('Deploy') {
            steps {
                powershell ".\\ci\\stop.ps1 -DeployDir '${DEPLOY_DIR}' -BackendPort ${BACKEND_PORT} -FrontendPort ${FRONTEND_PORT}"
                script {
                    if (params.RESET_DB) {
                        powershell ".\\ci\\reset-db.ps1 -DbName '${CI_DB}'"
                    }
                }
                powershell ".\\ci\\deploy.ps1 -DeployDir '${DEPLOY_DIR}' -BackendPort ${BACKEND_PORT} -FrontendPort ${FRONTEND_PORT} -DbName '${CI_DB}'"
            }
        }

        stage('API Test') {
            when { expression { params.RUN_API_TESTS } }
            steps {
                // 실패해도 UI 테스트는 계속 돌리고, 빌드는 UNSTABLE 로 표시한다
                catchError(buildResult: 'UNSTABLE', stageResult: 'UNSTABLE') {
                    powershell ".\\ci\\run-api-tests.ps1 -BaseUrl 'http://localhost:${BACKEND_PORT}/api/v1'"
                }
            }
        }

        stage('UI Test') {
            when { expression { params.RUN_UI_TESTS } }
            steps {
                catchError(buildResult: 'UNSTABLE', stageResult: 'UNSTABLE') {
                    powershell ".\\ci\\run-ui-tests.ps1 -BaseUrl 'http://localhost:${FRONTEND_PORT}' -DbName '${CI_DB}'"
                }
            }
        }
    }

    post {
        always {
            powershell "New-Item -ItemType Directory -Force reports | Out-Null; Copy-Item '${DEPLOY_DIR}\\logs\\*.log' -Destination reports -ErrorAction SilentlyContinue; exit 0"
            junit testResults: 'reports/**/*.xml', allowEmptyResults: true
            archiveArtifacts artifacts: 'reports/**, test/playwright/test-results/**', allowEmptyArchive: true
        }
        success {
            echo "배포 완료, 테스트 통과: http://localhost:${FRONTEND_PORT}"
        }
        unstable {
            echo '배포는 됐지만 실패한 테스트가 있습니다. Test Result 와 reports 산출물을 확인하세요.'
        }
        failure {
            echo '빌드 또는 배포가 실패했습니다. 콘솔 로그와 reports/backend.log 를 확인하세요.'
        }
    }
}
