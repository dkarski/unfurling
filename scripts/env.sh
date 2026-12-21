#!/usr/bin/env bash
# Shared environment for project scripts. Sourced, not executed.
# Uses Android Studio's bundled JBR (arm64) instead of the system x86_64 JDK,
# and the SDK's platform-tools adb instead of an old one elsewhere on PATH.

export ANDROID_HOME="${ANDROID_HOME:-$HOME/Library/Android/sdk}"
export JAVA_HOME="${KOMPAKT_JAVA_HOME:-/Applications/Android Studio.app/Contents/jbr/Contents/Home}"

BUILD_TOOLS_DIR="$(ls -d "$ANDROID_HOME"/build-tools/* 2>/dev/null | sort -V | tail -1)"
export PATH="$JAVA_HOME/bin:$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$BUILD_TOOLS_DIR:$PATH"

PROJECT_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
export PROJECT_ROOT

# App identity: application id and slug, set once when the app is created from the template.
APP_ID="dev.dkarski.unfurling"
export APP_SLUG="unfurling-kompakt"
export DEBUG_APP_ID="${DEBUG_APP_ID:-$APP_ID.debug}" # UI tests: DEBUG_APP_ID=$APP_ID.test leaves the .debug data alone
export TEST_APP_ID="$APP_ID.test" # gradlew -PtestInstall and minifiedTest
export RELEASE_APP_ID="$APP_ID"
export MAIN_ACTIVITY="$APP_ID.MainActivity"

# Resolve a single device on demand; never silently prefer the physical phone over an emulator.
# Fails with a clear message when no device/emulator is connected.
require_device() {
  ANDROID_SERIAL="$(python3 "$PROJECT_ROOT/scripts/kompakt_device.py" --select)" || return 1
  export ANDROID_SERIAL
}
