# Release preparation

The developer builds and signs the minified APK locally. Keep signing credentials outside version control.

1. Set the version in `version.txt`. The Android version code is `major * 1000000 + minor * 1000 + patch`.
2. Run the checks in [CONTRIBUTING.md](../CONTRIBUTING.md#build-and-check). The **Prepare unsigned release** workflow can also build an existing
   `vX.Y.Z` or `vX.Y.Z-rc.N` tag in the history of `main`.
3. An authorized maintainer runs `scripts/release.sh` with the expected certificate fingerprint and local Gradle signing settings.
4. Check the certificate using [SECURITY](../SECURITY.md) and record the signed APK SHA-256.
5. Distribute those exact signed bytes through GitHub Releases and InkApps once the release is approved.
