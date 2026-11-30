# Contributing

Bug reports and wording corrections are welcome. Include the app version, device/Android version, steps to reproduce,
and what you expected. Use synthetic habits in examples and screenshots; please do not attach personal journal exports
or device backups. For private security reports, see [SECURITY](SECURITY.md).

UI changes should follow MMD and the existing monochrome components. Compare the phone web companion with the
Kompakt reference and keep storage and exchange rules compatible in both apps.

English and Polish are the current text sources. Corrections to either are welcome. Additional languages wait for the
source content freeze; inherited resource folders are not a reviewed Unfurling translation set. Run `scripts/i18n_check.py`
after string edits, and preserve format arguments. No new dependency should be added without a reason in `docs/DECISIONS.md`.

Use a small work branch and describe the behavior changed and the checks performed. Commit messages are one or two
sentences in the passive voice. See [CODE_OF_CONDUCT.md](CODE_OF_CONDUCT.md) for participation guidelines.

## Build and check

On macOS, install Android Studio and the Android SDK (platform 35, build-tools 35 and
platform-tools). `scripts/env.sh` uses the bundled JBR; `KOMPAKT_JAVA_HOME` and `ANDROID_HOME`
can override the defaults. The build targets Java 17 and Android API 31 or later.

```sh
source scripts/env.sh
python3 scripts/i18n_check.py --quiet
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug -PtestInstall
```

For a connected device with USB debugging authorized:

```sh
./gradlew :app:installDebug -PtestInstall
adb shell am start -n dev.dkarski.unfurling.test/dev.dkarski.unfurling.MainActivity
```

**Use the shown `.test` build commands for device tests.** Debug uses `-PtestInstall`; the minified test variant below
always uses `.test`. This protects the journal in `.debug`. `scripts/uitest.py` targets `.test`.

An unsigned, minified compile check needs no signing key:

```sh
./gradlew :app:assembleRelease
```

To check R8 on the device with the existing developer debug certificate:

```sh
./gradlew :app:assembleMinifiedTest
# app/build/outputs/apk/minifiedTest/app-minifiedTest.apk: signed locally, minified, non-debuggable, .test only
```

This variant contains no debug activities. It can update the debug `.test` app signed with the same debug certificate.
It is not a production RC and must not be distributed as one. Use the regular debug `.test` build again after testing.
The default release task retains its existing production identity/signing configuration.
For the native file-result regression, open Data > Export with synthetic data and run
`python3 scripts/file_lifecycle_test.py --serial SERIAL` (after sourcing `scripts/env.sh`).
The check kills only the background `.test` process while the system picker is open and requires Data to become ready again.

Release signing is configured through untracked `local.properties`; keys and passwords must
stay outside Git. Version 1.0.0 uses a dedicated production key. See [release preparation](docs/RELEASING.md).

## Project documentation

- [Acceptance scenarios](docs/ACCEPTANCE.md)
- [Interchange format and synthetic fixtures](contract/README.md)
- [Localization process](docs/TRANSLATIONS.md)
- [Runtime dependency notices](docs/licenses/README.md)
