#!/bin/bash
# =====================================================================
# run-dev.sh — Start Last Mile Navigator in dev+local mode (Mac/Linux)
# Usage:  bash run-dev.sh   OR   ./run-dev.sh
# =====================================================================

set -e

# --- Java 17 (Homebrew location on Mac) ---
# If using Homebrew:
export JAVA_HOME=$(/usr/libexec/java_home -v 17)

# If using Eclipse Temurin downloaded directly, uncomment and adjust path:
# export JAVA_HOME="/Library/Java/JavaVirtualMachines/temurin-17.jdk/Contents/Home"

export PATH="$JAVA_HOME/bin:$PATH"

# --- Spring profiles: 'dev' seeds demo patients, 'local' loads secrets ---
export SPRING_PROFILES_ACTIVE="dev,local"

echo "JAVA_HOME                = $JAVA_HOME"
echo "SPRING_PROFILES_ACTIVE   = $SPRING_PROFILES_ACTIVE"
echo ""
java -version
echo ""
echo "Starting Spring Boot..."
echo ""

mvn spring-boot:run
