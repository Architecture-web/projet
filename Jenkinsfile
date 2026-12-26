// Pipeline SkillQuest : compilation, tests, analyse SonarQube et contrôle du Quality Gate.
// Prérequis Jenkins : serveur SonarQube nommé « SonarQube », maven, node, npx et @sonar/scan (voir ci/).
pipeline {
    agent any

    options {
        timestamps()
        disableConcurrentBuilds()
        timeout(time: 45, unit: 'MINUTES')
        buildDiscarder(logRotator(numToKeepStr: '10', artifactNumToKeepStr: '3'))
    }

    environment {
        // Broker réservé aux tests ; RabbitMqIntegrationTest est ignoré si la variable est vide
        RABBITMQ_TEST_URI = "${env.CI_RABBITMQ_URI ?: ''}"
        JACOCO = 'org.jacoco:jacoco-maven-plugin:0.8.13'
    }

    stages {
        stage('Tests Java') {
            steps {
                dir('Backend') {
                    sh 'mvn -B -ntp clean $JACOCO:prepare-agent verify $JACOCO:report'
                }
            }
            post {
                always {
                    junit 'Backend/*/target/surefire-reports/*.xml'
                }
            }
        }

        stage('Tests Node') {
            steps {
                dir('Backend/job-notification-service') {
                    sh '''
                        npm ci --no-audit --no-fund
                        mkdir -p coverage
                        node --test --experimental-test-coverage \
                          --test-reporter=spec  --test-reporter-destination=stdout \
                          --test-reporter=junit --test-reporter-destination=coverage/junit.xml \
                          --test-reporter=lcov  --test-reporter-destination=coverage/lcov.info
                        # lcov : chemins relatifs à la racine du dépôt, comme dans sonar-project.properties
                        sed -i 's#^SF:#SF:Backend/job-notification-service/#' coverage/lcov.info
                    '''
                }
            }
            post {
                always {
                    junit 'Backend/job-notification-service/coverage/junit.xml'
                }
            }
        }

        stage('SonarQube Java') {
            steps {
                // waitForQualityGate lit le premier rapport trouvé : ne garder que celui de l'analyse en cours
                sh 'rm -rf .scannerwork Backend/target/sonar'
                withSonarQubeEnv('SonarQube') {
                    dir('Backend') {
                        sh 'mvn -B -ntp org.sonarsource.scanner.maven:sonar-maven-plugin:sonar'
                    }
                }
                timeout(time: 10, unit: 'MINUTES') {
                    waitForQualityGate abortPipeline: true
                }
            }
        }

        stage('SonarQube JavaScript') {
            steps {
                sh 'rm -rf .scannerwork Backend/target/sonar'
                withSonarQubeEnv('SonarQube') {
                    sh 'sonar-scanner-npm -Dsonar.host.url=$SONAR_HOST_URL'
                }
                timeout(time: 10, unit: 'MINUTES') {
                    waitForQualityGate abortPipeline: true
                }
            }
        }

        stage('Archivage') {
            steps {
                archiveArtifacts artifacts: 'Backend/*/target/*-1.0.0.jar', fingerprint: true
            }
        }
    }
}
