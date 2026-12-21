#!/usr/bin/env bash
# Build the debug APK, install it on the connected device and launch it.
set -euo pipefail
source "$(dirname "$0")/env.sh"
require_device

cd "$PROJECT_ROOT"
./gradlew :app:assembleDebug --quiet
APK="$(python3 -c 'import json,pathlib; p=pathlib.Path("app/build/outputs/apk/debug/output-metadata.json"); print(p.parent / json.loads(p.read_text())["elements"][0]["outputFile"])')"
adb -s "$ANDROID_SERIAL" install -r "$APK"
python3 "$PROJECT_ROOT/scripts/kompakt_device.py" --package "$DEBUG_APP_ID" --activity "$DEBUG_APP_ID/$MAIN_ACTIVITY" >/dev/null
echo "Started $DEBUG_APP_ID on $(adb shell getprop ro.product.model | tr -d '\r')"
