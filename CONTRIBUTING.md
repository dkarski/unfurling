# Contributing

Bug reports and wording corrections are welcome. Include the app version, device/Android version, steps to reproduce,
and what you expected. Use synthetic habits in examples and screenshots; please do not attach personal journal exports
or device backups. For private security reports, see [SECURITY](SECURITY.md).

Build and check commands are in [README](README.md). Install test builds only with `-PtestInstall` so the `.test` package
stays separate from a real journal. UI changes should follow MMD and the existing monochrome components; compare the
phone web companion with the Kompakt reference. Keep storage and exchange rules compatible in both apps.

English and Polish are the current text sources. Corrections to either are welcome. Additional languages wait for the
source content freeze; inherited resource folders are not a reviewed Unfurling translation set. Run `scripts/i18n_check.py`
after string edits, and preserve format arguments. No new dependency should be added without a reason in `docs/DECISIONS.md`.

Use a small work branch and describe the behavior changed and the checks performed. Commit messages are one or two
sentences in the passive voice. See [CODE_OF_CONDUCT.md](CODE_OF_CONDUCT.md) for participation guidelines.
