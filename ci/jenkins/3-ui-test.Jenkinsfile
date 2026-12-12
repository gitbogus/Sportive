// [3/3] UI E2E 테스트: 배포된 화면(4173)에 Playwright TC-001~010 을 실행한다 (화면 → API → DB 확인).
// 1-Deploy 가 배포한 커밋(SOURCE_COMMIT)의 테스트 코드를 쓴다.
pipeline {
    agent any

    options {
        skipDefaultCheckout()
        disableConcurrentBuilds()
        buildDiscarder(logRotator(numToKeepStr: '30'))
        timeout(time: 30, unit: 'MINUTES')
    }

    parameters {
        string(name: 'SOURCE_COMMIT', defaultValue: '', description: '테스트할 커밋 (비우면 main 최신)')
    }

    environment {
        FRONTEND_PORT = '4173'
        CI_DB         = 'sportive_ci'
        DB_PASSWORD   = credentials('sportive-db-password')
        PLAYWRIGHT_BROWSERS_PATH = "${env.JENKINS_HOME}\\tools-cache\\ms-playwright"
        PATH = "C:\\Program Files\\nodejs;C:\\Program Files\\Git\\cmd;${env.PATH}"
    }

    stages {
        stage('Checkout') {
            steps {
                checkout scm
                script {
                    if (params.SOURCE_COMMIT?.trim()) {
                        bat "git checkout --force ${params.SOURCE_COMMIT.trim()}"
                    }
                }
                powershell 'git log -1 --format="%h %an %s"; Remove-Item reports, test/playwright/test-results -Recurse -Force -ErrorAction SilentlyContinue; exit 0'
            }
        }

        stage('Check Deployment') {
            steps {
                powershell """
                    try { Invoke-WebRequest -Uri 'http://localhost:${FRONTEND_PORT}/api/v1/categories' -UseBasicParsing -TimeoutSec 10 | Out-Null }
                    catch { throw '배포된 화면이 응답하지 않습니다. 1-Deploy 를 먼저 실행하세요.' }
                """
            }
        }

        stage('UI Test') {
            steps {
                catchError(buildResult: 'UNSTABLE', stageResult: 'UNSTABLE') {
                    powershell ".\\ci\\run-ui-tests.ps1 -BaseUrl 'http://localhost:${FRONTEND_PORT}' -DbName '${CI_DB}'"
                }
            }
        }
    }

    post {
        always {
            junit testResults: 'reports/ui/*.xml', allowEmptyResults: true
            archiveArtifacts artifacts: 'reports/ui/**, test/playwright/test-results/**', allowEmptyArchive: true
        }
        success  { echo "UI 테스트 통과: http://localhost:${FRONTEND_PORT}" }
        unstable { echo '실패한 UI 테스트가 있습니다. Test Result 와 test-results 의 스크린샷·영상·trace 를 확인하세요.' }
    }
}
