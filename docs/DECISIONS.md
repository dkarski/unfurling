# Technical decisions

- The app runs offline and stores the journal in SQLite. A user can transfer it using the versioned [exchange format](../contract/README.md).
- An import updates the selected journal collections and the undo copy transactionally. Language, theme and other device preferences remain local.
- Debug device checks use the separate `.test` package. Production builds use the release application ID and need the same signing certificate for updates.
- Releases: release-please proposes the version and changelog from pull request titles, and merging the release pull request is the only manual step; CI signs the APK with the key stored in the `release` environment (8 December 2026, replaces local signing). See [releasing](RELEASING.md).
- Version 1.0.0 includes English and Polish. Device checks should cover Android behavior and the Kompakt's E Ink display separately.
- Printing: the sheet is drawn a second time (`print/`, `PdfDocument` via `PrintManager`; no WebView, no new permission) and must equal the WEB desktop sheet for the same data and look (owner decision G6, 10 December 2026). `scripts/sheet_check.sh` prints the reference cases on WEB desktop, mobile WEB and this app and compares the PDFs (`scripts/sheet_diff.py`); run it after any change of the sheet or of the WEB `Paper.tsx`. The system print dialog is the only preview.

- Ink UI keeps the MMD primary button, dotted disabled state and divider consistent across apps. Unfurling controls the theme, labels and actions. HeaderButton, outlined controls and journal drawing remain local. Ink Tools shares screenshot engine fixes while the journal setup and scenes stay here.
