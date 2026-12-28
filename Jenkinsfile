pipeline {
    agent any
    
    parameters {
        choice(
            name: 'APP_ENVIRONMENT',
            choices: ['dev', 'test'],
            description: 'Выберите окружение для запуска приложения (dev или test)'
        )
    }

    environment {
        MAVEN_CMD = 'C:/Program Files/JetBrains/IntelliJ IDEA 2026.2.3/plugins/maven-plugin/lib/maven3/bin/mvn.cmd'
        JAVA_HOME = 'C:/Users/37544/AppData/Local/Programs/Microsoft/jdk-25.0.4.101-hotspot'
        APP_CONFIG = "config/${params.APP_ENVIRONMENT}.properties"
    }

    stages {
        stage('Build') {
            steps {
                echo 'Начинаем компиляцию проекта...'
                bat "\"${env.MAVEN_CMD}\" clean compile"
            }
        }

        stage('Static Analysis') {
            steps {
                echo 'Выполняем статический анализ кода...'
                bat "\"${env.MAVEN_CMD}\" checkstyle:check"
            }
        }

        stage('Test') {
            steps {
                echo 'Запускаем модульные тесты...'
                bat "\"${env.MAVEN_CMD}\" test"
            }
        }

        stage('Package') {
            steps {
                echo 'Упаковываем проект в JAR-файл...'
                bat "\"${env.MAVEN_CMD}\" package -DskipTests"
            }
        }

        stage('Inspect Target') {
            steps {
                echo 'Проверяем содержимое директории target...'
                bat 'dir target'
            }
        }

        // 🆕 ЛР7: Проверка конфигурации через Maven exec:java
        stage('Config Validation') {
            steps {
                echo "=== Проверка конфигурации для окружения: ${params.APP_ENVIRONMENT} ==="
                echo "Файл конфигурации: ${env.APP_CONFIG}"
                bat "\"${env.MAVEN_CMD}\" exec:java -Dexec.mainClass=service.AutoService -Dexec.args=\"--validate-only\" -Dapp.config=${env.APP_CONFIG}"
            }
        }

        // 🆕 ЛР7: Проверка с секретом из Jenkins Credentials
        stage('Config Validation with Secret') {
            steps {
                echo "=== Проверка конфигурации с секретным ключом ==="
                withCredentials([string(credentialsId: 'auto-service-secret-key', variable: 'SECRET_KEY')]) {
                    echo "Окружение: ${params.APP_ENVIRONMENT}"
                    echo "Секретный ключ получен из Jenkins Credentials (значение скрыто)"
                    bat "\"${env.MAVEN_CMD}\" exec:java -Dexec.mainClass=service.AutoService -Dexec.args=\"--validate-only\" -Dapp.config=${env.APP_CONFIG} -Dapp.secret.key=${SECRET_KEY}"
                }
            }
        }
    }

    post {
        always {
            echo 'Pipeline завершён'
        }
        success {
            echo "✅ Pipeline успешно выполнен для окружения ${params.APP_ENVIRONMENT}"
        }
        failure {
            echo "❌ Pipeline завершился с ошибкой"
        }
    }
}