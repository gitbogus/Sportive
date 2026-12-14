// [1/3] 웹사이트 배포: 소스 받기 → 백엔드·프론트엔드 빌드 → 단위·통합 테스트(JUnit) → CI DB 초기화 → 배포(4173/8090)
// 단위·통합 테스트가 하나라도 실패하면 배포하지 않는다.
// 성공하면 2-API-Test 를 같은 커밋으로 실행한다.
// 사전 준비: Jenkins Credentials 의 Secret text 'sportive-db-password'. 설명은 ci/README.md
pipeline {
    agent any

    options {
        skipDefaultCheckout()
        disableConcurrentBuilds()
        buildDiscarder(logRotator(numToKeepStr: '30'))
        timeout(time: 30, unit: 'MINUTES')
    }

    // GitHub 웹훅은 localhost 로 들어올 수 없으므로 5분마다 main 변경을 확인한다
    triggers {
        pollSCM('H/5 * * * *')
    }

    parameters {
        booleanParam(name: 'RESET_DB', defaultValue: true,
            description: 'CI DB(sportive_ci)를 지우고 시드 데이터로 새로 시작한다 (회귀 테스트는 켜 두는 것을 권장)')
        booleanParam(name: 'RUN_TESTS', defaultValue: true,
            description: '배포가 끝나면 2-API-Test → 3-UI-Test 를 이어서 실행한다')
    }

    environment {
        DEPLOY_DIR    = 'C:\\Sportive-deploy'
        BACKEND_PORT  = '8090'
        FRONTEND_PORT = '4173'
        CI_DB         = 'sportive_ci'
        // 통합 테스트 전용 DB (Docker 가 없으므로 Testcontainers 대신 로컬 PostgreSQL). 실행마다 지우고 새로 만든다
        TEST_DB_URL   = 'jdbc:postgresql://localhost:5432/sportive_ci_test'
        DB_PASSWORD   = credentials('sportive-db-password')
        GRADLE_USER_HOME = "${env.JENKINS_HOME}\\tools-cache\\gradle"
        PATH = "C:\\Program Files\\nodejs;C:\\Program Files\\Git\\cmd;${env.PATH}"
    }

    stages {
        stage('Checkout') {
            steps {
                script {
                    def scmVars = checkout scm
                    env.SOURCE_COMMIT = scmVars.GIT_COMMIT
                }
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

        stage('Unit Test') {
            steps {
                dir('backend') {
                    bat 'gradlew.bat test --no-daemon --console=plain'
                }
            }
            post {
                always {
                    junit testResults: 'backend/build/test-results/test/*.xml', allowEmptyResults: false
                    archiveArtifacts artifacts: 'backend/build/reports/tests/test/**', allowEmptyArchive: true
                }
            }
        }

        stage('Reset DB') {
            when { expression { params.RESET_DB } }
            steps {
                powershell ".\\ci\\stop.ps1 -DeployDir '${DEPLOY_DIR}' -BackendPort ${BACKEND_PORT} -FrontendPort ${FRONTEND_PORT}"
                powershell ".\\ci\\reset-db.ps1 -DbName '${CI_DB}'"
            }
        }

        stage('Deploy') {
            steps {
                powershell ".\\ci\\deploy.ps1 -DeployDir '${DEPLOY_DIR}' -BackendPort ${BACKEND_PORT} -FrontendPort ${FRONTEND_PORT} -DbName '${CI_DB}'"
            }
        }
    }

    post {
        always {
            powershell "New-Item -ItemType Directory -Force reports | Out-Null; Copy-Item '${DEPLOY_DIR}\\logs\\*.log' -Destination reports -ErrorAction SilentlyContinue; exit 0"
            archiveArtifacts artifacts: 'reports/*.log', allowEmptyArchive: true
        }
        success {
            echo "배포 완료: http://localhost:${FRONTEND_PORT} (commit ${env.SOURCE_COMMIT})"
            script {
                if (params.RUN_TESTS) {
                    build job: '2-API-Test', wait: false,
                        parameters: [string(name: 'SOURCE_COMMIT', value: env.SOURCE_COMMIT ?: '')]
                }
            }
        }
        failure {
            echo '빌드 · 단위 테스트 · 배포 중 실패: 테스트 결과(Test Result)와 콘솔 로그, 산출물 reports/backend.log 를 확인하세요. 배포와 API · UI 테스트는 실행하지 않습니다.'
        }
    }
}
