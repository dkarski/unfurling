# Technical decisions

- The app runs offline and stores the journal in SQLite. A user can transfer it using the versioned [exchange format](../contract/README.md).
- An import updates the selected journal collections and the undo copy transactionally. Language, theme and other device preferences remain local.
- Debug device checks use the separate `.test` package. Production builds use the release application ID and need the same signing certificate for updates.
- Version 1.0.0 includes English and Polish. Device checks should cover Android behavior and the Kompakt's E Ink display separately.
