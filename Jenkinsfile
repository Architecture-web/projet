// Pipeline SkillQuest : compilation, tests, analyse SonarQube, contrôle du Quality Gate et images Docker.
// Prérequis Jenkins : serveur SonarQube nommé « SonarQube », maven, node, npx, @sonar/scan et docker (voir ci/).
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

        stage('SonarQube Docker') {
            steps {
                sh 'rm -rf .scannerwork Backend/target/sonar'
                withSonarQubeEnv('SonarQube') {
                    // Ce scanner ne lit que « sonar-project.properties » : on y place le temps de l'analyse les
                    // réglages Docker (copie de travail de Jenkins seulement)
                    sh '''
                        trap 'git checkout -- sonar-project.properties' EXIT
                        cp sonar-docker.properties sonar-project.properties
                        sonar-scanner-npm -Dsonar.host.url=$SONAR_HOST_URL
                        grep -q '^projectKey=skillquest-docker$' .scannerwork/report-task.txt
                    '''
                }
                timeout(time: 10, unit: 'MINUTES') {
                    waitForQualityGate abortPipeline: true
                }
            }
        }

        stage('Images Docker') {
            steps {
                // L'étiquette « revision » indique le commit contenu dans chaque image
                sh '''
                    for service in $(docker/app-services.sh); do
                      # « frontend » : pages web, utilisées seulement par auth-service
                      docker build --build-context frontend=Frontend --label com.skillquest.ci=true --label org.opencontainers.image.revision=$GIT_COMMIT \
                        -t "skillquest/$service" "Backend/$service"
                    done
                '''
            }
            post {
                always {
                    // Supprime seulement les anciennes images construites par ce pipeline
                    sh 'docker image prune -f --filter label=com.skillquest.ci=true'
                }
            }
        }

        stage('Démarrage image') {
            // Eureka est le seul service qui démarre sans base de données : il vérifie que l'image fonctionne
            environment {
                SMOKE = "skillquest-ci-smoke-${env.BUILD_NUMBER}"
            }
            steps {
                sh '''
                    docker run -d --name "$SMOKE" --memory 512m -e JAVA_TOOL_OPTIONS=-Xmx256m skillquest/eureka-server
                    for i in $(seq 40); do
                      state=$(docker inspect -f '{{.State.Health.Status}}' "$SMOKE")
                      if [ "$state" = healthy ]; then echo "Image démarrée"; exit 0; fi
                      sleep 3
                    done
                    docker logs --tail 50 "$SMOKE"
                    echo "L'image ne démarre pas (état : $state)"; exit 1
                '''
            }
            post {
                always {
                    sh 'docker rm -f "$SMOKE" || true'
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
