@echo off
cd /d "%~dp0.."
set "JAVA_HOME=C:\Users\anas\.jdks\ms-17.0.20.1"
echo [1/3] Demarrage de MongoDB (27017) et RabbitMQ (5672 / 15672)...
docker compose up -d
echo.
echo [2/3] Lancement du simulateur auth-service (8081) et gamification-service (8084)...
start "SkillQuest Simulateur Auth+Gamif" cmd /k node demo\fake-auth-and-gamif.js
echo.
echo [3/3] Lancement de community-service (8086) connecte a MongoDB et RabbitMQ reels...
echo Interface App : http://localhost:8086/
echo Swagger UI    : http://localhost:8086/swagger-ui.html
echo RabbitMQ UI   : http://localhost:15672 (guest / guest)
echo.
if exist "target\community-service-1.0.0.jar" (
    "%JAVA_HOME%\bin\java.exe" -jar target\community-service-1.0.0.jar --eureka.client.enabled=false
) else (
    call mvnw.cmd spring-boot:run "-Dspring-boot.run.arguments=--eureka.client.enabled=false"
)
pause
