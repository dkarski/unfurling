# Security

## Reporting a vulnerability

Report vulnerabilities privately through
[GitHub security advisories](https://github.com/dkarski/unfurling/security/advisories/new), not in public issues.
Include the app version and synthetic reproduction steps; do not send a personal journal, backup, signing key or
password.

Unfurling has no network access or accounts. It asks for the camera only to scan a QR code with journal data. The most
relevant issues are in how the app reads imported data and how it is built, signed and released.

## Verifying a download

Every release is signed with the same key. The SHA-256 fingerprint of the signing certificate (since Unfurling 1.0.0)
is:

    7a7ac728329e0c14123bcf6c5513c975ba7edf5b594aa8f016d85c8ee44784fc

To check an APK, run `apksigner verify --print-certs <apk>` (Android SDK Build-Tools) and compare the
`SHA-256 digest` with the fingerprint above.
