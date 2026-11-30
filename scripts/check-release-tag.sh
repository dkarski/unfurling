#!/usr/bin/env bash
# Read-only validation. Resolve once and build the returned immutable commit.
set -euo pipefail
TAG="${1:?Pass an existing vX.Y.Z or vX.Y.Z-rc.N tag}"
TRUSTED_MAIN="${2:?Pass the trusted main commit}"
[[ "$TAG" =~ ^v(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)(-rc\.[1-9][0-9]*)?$ ]] || { echo 'Invalid release tag' >&2; exit 1; }
MAIN_COMMIT="$(git rev-parse --verify "$TRUSTED_MAIN^{commit}")"
RELEASE_COMMIT="$(git rev-parse --verify "refs/tags/$TAG^{commit}")"
git merge-base --is-ancestor "$RELEASE_COMMIT" "$MAIN_COMMIT" || { echo 'Release tag is outside trusted main history' >&2; exit 1; }
VERSION="${TAG#v}"
VERSION="${VERSION%%-rc.*}"
SOURCE_VERSION="$(git show "$RELEASE_COMMIT:version.txt")"
[[ "$SOURCE_VERSION" == "$VERSION" ]] || { echo 'Release tag does not match version.txt' >&2; exit 1; }
printf 'sha=%s\nversion=%s\n' "$RELEASE_COMMIT" "$VERSION"
