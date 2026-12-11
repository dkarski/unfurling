#!/usr/bin/env bash
# One command for the regression of the printed sheet (TASK-35): the same cases printed by the WEB desktop (the
# standard), the mobile WEB and this app, and compared. Exit code 1 when any case differs.
#
# Needs: the WEB repo with its static export served (cd WEB && npm run build && npm run serve, or any
# `serve out -l PORT`), the Kompakt (or another device) connected with the .test app installed
# (./gradlew :app:installDebug -PtestInstall), poppler (pdftoppm, pdfinfo) and Pillow.
# Usage: scripts/sheet_check.sh WEB_REPO BASE_URL [WORK_DIR]
#   e.g. scripts/sheet_check.sh ../ink-unfurling-web http://localhost:3100
# Results: WORK_DIR/{desktop,phone,apk}/*.pdf, WORK_DIR/diff-{phone,apk}/*.png (reference | test | difference).
set -uo pipefail
cd "$(dirname "$0")/.."
WEB=${1:?path to the WEB repo}; URL=${2:?base url of the served export}; WORK=${3:-build/sheet-check}
mkdir -p "$WORK"
node "$WEB/scripts/print-reference.mjs" "$URL" "$WORK/desktop" || exit 1
node "$WEB/scripts/print-reference.mjs" "$URL" "$WORK/phone" phone || exit 1
scripts/sheet_dump.sh "$WEB/tests-e2e/print-reference/cases.json" "$WORK/apk" || exit 1
status=0
echo "== mobile WEB against the desktop WEB"; python3 scripts/sheet_diff.py "$WORK/desktop" "$WORK/phone" --out "$WORK/diff-phone" | tail -3 || status=1
echo "== APK against the desktop WEB";        python3 scripts/sheet_diff.py "$WORK/desktop" "$WORK/apk" --out "$WORK/diff-apk" | tail -3 || status=1
exit $status
