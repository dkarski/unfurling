# Unfurling for Kompakt

Grow at your own pace. A calm habit journal. Mark your days, keep your own rhythm, and carry your journal between Kompakt, the browser and paper.
Made for the [Mudita Kompakt](https://mudita.com/products/phones/mudita-kompakt/) and its E Ink screen.

<p>
  <img src="store/screenshots/01-journal.png" width="190" alt="A day in a synthetic habit journal">
  <img src="store/screenshots/02-menu.png" width="190" alt="The menu with illustrated Day and Week choices">
  <img src="store/screenshots/03-empty.png" width="190" alt="An empty journal with the Unfurling illustration and Add your first habit button">
  <img src="store/screenshots/05-data.png" width="190" alt="Export and import choices for journal data">
</p>

## Features

- Add habits and mark the days you complete them. Look back through weeks and months.
- Change the journal's appearance, reorder habits and archive those you are taking a break from.
- Move your journal by file or QR code. Choose which collections to import and undo the last import if needed.
- Open the [companion web app](https://unfurling.life/) to use your journal in the browser or print it.
- English and Polish. Change the app language in Settings.
- Fully offline. No account, ads or tracking. The camera is used to scan transfer codes.

## Install

Requires Android 12 or later. See [SECURITY.md](SECURITY.md) for the signing certificate and how to verify a download.

## Support and contact

Unfurling is free. If you enjoy it, you can leave a tip:

[![Support me on Ko-fi](https://ko-fi.com/img/githubbutton_sm.svg)](https://ko-fi.com/danielkarski)

For bugs and ideas, open an issue or email daniel.karski5q@gmail.com.

## Privacy and license

Your journal is stored on your device. See the [Privacy Policy](docs/PRIVACY_POLICY.md) and [Terms of Use](docs/TERMS_OF_USE.md).

Copyright 2026 Daniel Karski. The application code is licensed under the [Apache License 2.0](LICENSE).
The Unfurling name, logo and original illustrations are reserved separately. Third-party components retain their own
licenses. See [NOTICE](NOTICE) and Open source licenses in Settings → About.

The application shell was adapted from Kompakt App Template and LifePoints by Daniel Karski.

To build the app or contribute, see [CONTRIBUTING.md](CONTRIBUTING.md).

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
