#!/usr/bin/env bash
# Printouts of the APK for the reference cases, without the print dialog (TASK-35).
# Usage: scripts/sheet_dump.sh CASES_JSON OUT_DIR   (CASES_JSON: tests-e2e/print-reference/cases.json of the WEB repo)
# Installs nothing: build and install the .test app first (./gradlew :app:installDebug -PtestInstall).
# Then compare: scripts/sheet_diff.py WEB_REFERENCE_DIR OUT_DIR --out DIFF_DIR
set -euo pipefail
source "$(dirname "$0")/env.sh"
require_device
PKG=dev.dkarski.unfurling.test
CASES=${1:?cases.json}; OUT=${2:?output dir}
DIR=/sdcard/Android/data/$PKG/files
adb shell input keyevent KEYCODE_WAKEUP; adb shell wm dismiss-keyguard
adb shell mkdir -p "$DIR"
adb push "$CASES" "$DIR/cases.json" >/dev/null
adb shell rm -rf "$DIR/sheet"
adb shell am start -W -n "$PKG/dev.dkarski.unfurling.devtools.SheetDumpActivity" >/dev/null
for _ in $(seq 1 30); do adb shell test -f "$DIR/sheet/done.txt" && break; sleep 1; done
adb shell test -f "$DIR/sheet/done.txt" || { echo "the dump did not finish (adb logcat -d | grep -i SheetDump)"; exit 1; }
rm -rf "$OUT"; mkdir -p "$OUT"
adb pull "$DIR/sheet/." "$OUT" >/dev/null
rm -f "$OUT/done.txt"
echo "$(ls "$OUT"/*.pdf | wc -l | tr -d ' ') PDFs in $OUT"
