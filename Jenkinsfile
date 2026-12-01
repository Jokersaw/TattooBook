pipeline {
    agent any
    options {
        skipDefaultCheckout(true)
        disableConcurrentBuilds()
    }
    triggers { pollSCM('H/5 * * * *') }
    stages {
        stage('Checkout') {
            steps {
                deleteDir()
                checkout scm
            }
        }
        stage('Build and Test') {
            steps {
                sh 'docker build --progress=plain --target build --no-cache-filter build -t tattoobook-build:ci .'
            }
        }
        stage('Docker Image') {
            steps {
                sh 'docker build --progress=plain -t tattoobook:ci .'
            }
        }
        stage('Deploy') {
            steps {
                sh 'docker compose -p tattoobook-ci config --quiet'
                sh 'docker compose -p tattoobook-ci up -d --no-build --wait --wait-timeout 180'
            }
        }
        stage('Health Check') {
            steps {
                sh '''
                    docker compose -p tattoobook-ci ps
                    docker compose -p tattoobook-ci exec -T app curl -fsS http://localhost:8080/actuator/health | tee health.json
                    grep -q '"status":"UP"' health.json
                '''
                archiveArtifacts artifacts: 'health.json', fingerprint: true
            }
        }
    }
    post {
        failure {
            sh 'docker compose -p tattoobook-ci logs --tail=80 || true'
        }
    }
}
