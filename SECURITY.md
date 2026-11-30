# Security

Please report suspected vulnerabilities privately to Daniel Karski at daniel.karski5q@gmail.com, including the app version
and synthetic reproduction steps. Do not send a personal journal, backup, signing key or password. Fixes and any release communication will be
coordinated with the maintainer.

Production signing certificate SHA-256 (Unfurling 1.0.0):

```text
7a7ac728329e0c14123bcf6c5513c975ba7edf5b594aa8f016d85c8ee44784fc
```

Future updates must use this same signing key.

Use the Android SDK `apksigner verify --print-certs <apk>` command and compare its signer certificate
SHA-256 digest with the fingerprint above.
