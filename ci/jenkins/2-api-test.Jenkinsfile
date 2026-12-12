// [2/3] API 회귀 테스트: 배포된 백엔드(8090)에 Postman 컬렉션을 Newman 으로 실행한다.
// 1-Deploy 가 배포한 커밋(SOURCE_COMMIT)의 컬렉션을 쓴다. 끝나면 3-UI-Test 를 실행한다.
pipeline {
    agent any

    options {
        skipDefaultCheckout()
        disableConcurrentBuilds()
        buildDiscarder(logRotator(numToKeepStr: '30'))
        timeout(time: 15, unit: 'MINUTES')
    }

    parameters {
        string(name: 'SOURCE_COMMIT', defaultValue: '', description: '테스트할 커밋 (비우면 main 최신)')
        booleanParam(name: 'RUN_NEXT', defaultValue: true, description: '끝나면 3-UI-Test 를 이어서 실행한다')
    }

    environment {
        BACKEND_PORT = '8090'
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
                powershell 'git log -1 --format="%h %an %s"; Remove-Item reports -Recurse -Force -ErrorAction SilentlyContinue; exit 0'
            }
        }

        stage('Check Deployment') {
            steps {
                powershell """
                    try { Invoke-WebRequest -Uri 'http://localhost:${BACKEND_PORT}/api/v1/categories' -UseBasicParsing -TimeoutSec 10 | Out-Null }
                    catch { throw '배포된 백엔드가 응답하지 않습니다. 1-Deploy 를 먼저 실행하세요.' }
                """
            }
        }

        stage('API Test') {
            steps {
                // 실패한 테스트가 있으면 UNSTABLE (빌드 자체 오류는 FAILURE)
                catchError(buildResult: 'UNSTABLE', stageResult: 'UNSTABLE') {
                    powershell ".\\ci\\run-api-tests.ps1 -BaseUrl 'http://localhost:${BACKEND_PORT}/api/v1'"
                }
            }
        }
    }

    post {
        always {
            junit testResults: 'reports/api/*.xml', allowEmptyResults: true
            archiveArtifacts artifacts: 'reports/api/**', allowEmptyArchive: true
        }
        success  { script { triggerNext() } }
        // API 테스트가 실패해도 UI 테스트는 따로 확인할 가치가 있으므로 이어서 실행한다
        unstable { script { triggerNext() } }
        failure  { echo '배포 확인 또는 테스트 준비 단계 실패: UI 테스트는 실행하지 않습니다.' }
    }
}

def triggerNext() {
    if (params.RUN_NEXT) {
        build job: '3-UI-Test', wait: false,
            parameters: [string(name: 'SOURCE_COMMIT', value: params.SOURCE_COMMIT ?: '')]
    }
}
