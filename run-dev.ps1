# =====================================================================
# run-dev.ps1 — Start Last Mile Navigator in dev+local mode
# Usage:  .\run-dev.ps1
# =====================================================================

$ErrorActionPreference = "Stop"

# --- Java 17 (Eclipse Temurin) ---
$env:JAVA_HOME = "C:\Program Files\Eclipse Adoptium\jdk-17.0.18.8-hotspot"
$env:PATH      = "$env:JAVA_HOME\bin;$env:PATH"

# --- Spring profiles: 'dev' seeds demo patients, 'local' loads secrets ---
$env:SPRING_PROFILES_ACTIVE = "dev,local"

Write-Host "JAVA_HOME                = $env:JAVA_HOME"
Write-Host "SPRING_PROFILES_ACTIVE   = $env:SPRING_PROFILES_ACTIVE"
Write-Host ""
java -version
Write-Host ""
Write-Host "Starting Spring Boot..." -ForegroundColor Cyan
Write-Host ""

mvn spring-boot:run "-Dspring-boot.run.jvmArguments=-Djava.net.preferIPv4Stack=true"