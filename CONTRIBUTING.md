# Contributing

Bug reports and wording corrections are welcome. Include the app version, device/Android version, steps to reproduce,
and what you expected. Use synthetic habits in examples and screenshots; please do not attach personal journal exports
or device backups. For private security reports, see [SECURITY](SECURITY.md).

UI changes should follow MMD and the existing monochrome components. Compare the phone web companion with the
Kompakt reference and keep storage and exchange rules compatible in both apps.

The app is in 63 languages, most of them machine translated; corrections are welcome. Run `scripts/i18n_check.py` after string edits,
and preserve format arguments; see [Translations](docs/TRANSLATIONS.md). No new dependency should be added without a reason in `docs/DECISIONS.md`.

Use a small work branch and describe the behavior changed and the checks performed. Commit messages are one or two
sentences in the passive voice; the pull request title follows the rules in [Pull requests](#pull-requests). See [CODE_OF_CONDUCT.md](CODE_OF_CONDUCT.md) for participation guidelines.

## Build and check

On macOS, install Android Studio and the Android SDK (platform 35, build-tools 35 and
platform-tools). `scripts/env.sh` uses the bundled JBR; `KOMPAKT_JAVA_HOME` and `ANDROID_HOME`
can override the defaults. Set up [Ink Shared](#ink-shared) before running Gradle. The build targets Java 17 and Android API 31 or later.

```sh
source scripts/env.sh
python3 scripts/i18n_check.py --quiet
python3 scripts/launcher_icon.py check   # themed icon: the monochrome layer must be the mark alone
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug -PtestInstall
```

For a connected device with USB debugging authorized:

```sh
./gradlew :app:assembleDebug -PtestInstall
adb -s "$ANDROID_SERIAL" install -r "$(python3 -c 'import json,pathlib; p=pathlib.Path("app/build/outputs/apk/debug/output-metadata.json"); print(p.parent / json.loads(p.read_text())["elements"][0]["outputFile"])')"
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
# app/build/outputs/apk/minifiedTest/unfurling-kompakt-<version>-minifiedTest.apk: signed locally, minified, non-debuggable, .test only
```

This variant contains no debug activities. It can update the debug `.test` app signed with the same debug certificate.
It is not a production RC and must not be distributed as one. Use the regular debug `.test` build again after testing.
The default release task builds an unsigned APK with the production application ID.
For the native file-result regression, open Data > Export with synthetic data and run
`python3 scripts/file_lifecycle_test.py --serial SERIAL` (after sourcing `scripts/env.sh`).
The check kills only the background `.test` process while the system picker is open and requires Data to become ready again.

Release APKs are signed only by the Release workflow with the app's production key; keys and passwords never
belong in Git. See [releasing](docs/RELEASING.md).

## Pull requests

Pull requests are squash-merged. The title becomes the commit on `main` and, for `feat`, `fix` and `perf`, a line in
the changelog. Titles follow [Conventional Commits](https://www.conventionalcommits.org/), checked by CI; release pull
requests of the bot are exempt.

| Type | Use for | Version |
|---|---|---|
| `feat` | a new or improved feature | minor |
| `fix` | a bug in a published version | patch |
| `perf` | a speed or memory improvement | patch |
| `docs`, `ci`, `build`, `chore`, `refactor`, `test` | everything else | none, not in the changelog |

`feat!:` marks a breaking change and makes a major release.

Write the subject for users, as one sentence in the passive voice that starts with a capital letter and has no final
period: `feat: Daily notes were added`, not `feat: add NoteStore`. Judge it against the latest published release:
clearer texts are `feat`, not `fix`, and a change to something new in the same unreleased version gets no line of its
own.

If a pull request has several user-visible changes, list them at the end of its description. Each line becomes a
changelog entry:

```text
BEGIN_COMMIT_OVERRIDE
feat: Daily notes were added
fix: The note list no longer jumps to the top after a language change
END_COMMIT_OVERRIDE
```


## Project documentation

- [Releasing and signing](docs/RELEASING.md)
- [Acceptance scenarios](docs/ACCEPTANCE.md)
- [Interchange format and synthetic fixtures](contract/README.md)
- [Translations](docs/TRANSLATIONS.md)
- [Runtime dependency notices](docs/licenses/README.md)

Device commands require the intended `ANDROID_SERIAL`. Read [device readiness](docs/DEVICE.md) before installation or UI checks; build first and install on that serial only.

## Ink Shared

For a pinned build, set `ORG_GRADLE_PROJECT_inkUiRepo` to the absolute path of a Maven
repository containing the Ink UI version in `gradle/libs.versions.toml`, including Gradle
module metadata. This also covers the test and licence scripts. With other dependencies
cached, run `./gradlew --offline :app:assembleDebug :app:assembleRelease`.
This branch requires a local artifact until public distribution is available.

For work on Ink UI 0.2.0 sources, set `KOMPAKT_JAVA_HOME` to a JDK 17 installation
before sourcing `scripts/env.sh`. With JBR 21 the library targets different JVM versions
for Kotlin and Java. Then `./gradlew --offline --include-build "$UI" :app:assembleDebug`
uses the Ink Shared ui directory in place of the pinned artifact. Verify the pin without
substitution. Change the version, affected imports and [runtime notices](docs/licenses/README.md)
together. Revert that set together. For 0.1.0 restore the local AppButton and its imports
while keeping the library divider. Check habit creation, archive selection and data exchange in both themes.

Ink Tools runs from the checkout with Python 3.9+. Before and after a delivery, run
`python3 scripts/check-ink-tools.py` and compare `python3 scripts/store_shots.py --plan`.
Stop if integrity fails. Update the manifest `scripts/ink_tools.lock.json` and the files
it lists from one trusted delivery in a separate commit. Revert that commit to roll back.
Keep journal scenes in `scripts/store_shots_config.py` and device operations in
`scripts/uitest.py`. Tools and UI can be updated independently.
