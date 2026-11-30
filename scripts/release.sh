#!/usr/bin/env bash
# Local signing only. Never generates a key or publishes an artifact.
set -euo pipefail
source "$(dirname "$0")/env.sh"
cd "$PROJECT_ROOT"
: "${RELEASE_CERT_SHA256:?Set the independently recorded production certificate fingerprint}"
if ! grep -q '^release.storeFile=' local.properties 2>/dev/null; then
  echo "Production signing configuration is absent. Key creation and signing require the owner decision." >&2
  exit 1
fi
VERSION="$(cat version.txt)"
TARGET="dist/unfurling-kompakt-$VERSION.apk"
if [ -e "$TARGET" ]; then
  echo "Refusing to rebuild or overwrite an existing release artifact: $TARGET" >&2
  exit 1
fi
./gradlew :app:assembleRelease --quiet
APK="app/build/outputs/apk/release/app-release.apk"
python3 scripts/verify_apk.py "$APK" --expected-cert "$RELEASE_CERT_SHA256"
mkdir -p dist
cp "$APK" "$TARGET"
(cd dist && shasum -a 256 "unfurling-kompakt-$VERSION.apk" > "unfurling-kompakt-$VERSION.apk.sha256")
echo "Verified local artifact: $TARGET. Distribution is a separate operator action."
