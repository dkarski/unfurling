#!/usr/bin/env bash
# Shared environment for project scripts. Sourced, not executed.
# Uses Android Studio's bundled JBR (arm64) instead of the system x86_64 JDK,
# and the SDK's platform-tools adb instead of the old one in /usr/local/bin.

export ANDROID_HOME="${ANDROID_HOME:-$HOME/Library/Android/sdk}"
export JAVA_HOME="${KOMPAKT_JAVA_HOME:-/Applications/Android Studio.app/Contents/jbr/Contents/Home}"

BUILD_TOOLS_DIR="$(ls -d "$ANDROID_HOME"/build-tools/* 2>/dev/null | sort -V | tail -1)"
export PATH="$JAVA_HOME/bin:$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$BUILD_TOOLS_DIR:$PATH"

PROJECT_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
export PROJECT_ROOT

# App identity. scripts/init-app.sh rewrites these values when a new app is created from the template.
APP_ID="dev.dkarski.unfurling"
export APP_SLUG="unfurling-kompakt"
export DEBUG_APP_ID="${DEBUG_APP_ID:-$APP_ID.debug}" # dbtest.sh: DEBUG_APP_ID=$APP_ID.test to leave the journal app alone
export RELEASE_APP_ID="$APP_ID"
export MAIN_ACTIVITY="$APP_ID.MainActivity"

# Fails with a clear message when no device/emulator is connected.
require_device() {
  if ! adb get-state >/dev/null 2>&1; then
    echo "No device found. Connect the Kompakt over USB with USB debugging enabled (check: adb devices)." >&2
    exit 1
  fi
}
