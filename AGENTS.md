# Unfurling: rules for coding agents

These rules come from kompakt-app-template and are the same in every app made from it; app-specific decisions live in
README.md, CONTRIBUTING.md and docs/. Codex reads this file directly, Claude Code through CLAUDE.md. If
AGENTS.local.md exists (local notes outside Git), read it as well.

Every top bar uses `showDivider = false` plus `HorizontalDividerMMD()` (temporary MMD 1.0.2 workaround); new screens
get it through `SecondaryLayout`.

Target device: **Mudita Kompakt** (MuditaOS K, AOSP 12 / API 31, MediaTek MT6761, 3 GB RAM,
E Ink 4.3" 800×480, no Google services). Real-device behaviour beats emulator behaviour.

## Stack (do not change without a recorded reason in the project's decisions)
- Kotlin + Jetpack Compose, one `ComponentActivity`, UI wrapped in `ThemeMMD`.
- Design System: **MMD v1** (`com.mudita:MMD`, https://github.com/mudita/MMD). Use `*MMD` components first
  (`TextMMD`, `ButtonMMD`, `OutlinedButtonMMD`, `SwitchMMD`, `CheckboxMMD`, `TopAppBarMMD`, `LazyColumnMMD`,
  `HorizontalDividerMMD`, ...). Fall back to plain Material 3 only when MMD has no equivalent; `ThemeMMD` styles it.
- Navigation: `enum class Screen` + `rememberSaveable` + `BackHandler` in `ui/App.kt`. No navigation library.
- No new dependencies without a written justification. Forbidden: AppCompat, Google Play Services, Firebase,
  WebView, React Native/JS runtimes, analytics SDKs.
- No `INTERNET` permission unless a feature really needs it. No new permissions without a recorded reason.

Follow [Ink Shared](CONTRIBUTING.md#ink-shared) for Gradle inputs, upgrades and rollback.

## E Ink rules
- Black and white only: no grey, also not for disabled states (draw them dotted, see Ink UI and the local header and outlined controls in `components/AppButton.kt`).
  No gradients, no shadows (borders/dividers instead). A dark theme swaps black and white (`DarkColors` in
  `ui/theme/AppTheme.kt`).
- No animations, transitions, ripples, spinners or auto-refreshing content. Loading states are static.
- Prefer paging/jump scrolling over smooth scrolling; avoid state changes that redraw the whole screen.
- Do not intercept long-press Home (system screen refresh) or the control button (task manager).
- Launcher icon: `mipmap-anydpi/ic_launcher.xml` has two layers that must not share a file. `<foreground>` is the icon
  as shown on the phone. `<monochrome>` (`drawable/ic_launcher_monochrome.xml`) is used by themed icons (Android 13+),
  which take only its alpha: it must be the mark alone, without a filled frame, or the icon turns into one solid shape.
  When the launcher mark changes, change the monochrome file with it and run `python3 scripts/launcher_icon.py check`
  (also in CI). The store icon is a separate file with no frame at all (`store/`, `scripts/store_icon.py`).

## Code style
- Screens are stateless composables (state down, events up) with a `@Preview`.
- Strings in `res/values/strings.xml` (EN) and every translation folder the app ships. Run
  `python3 scripts/i18n_check.py --quiet`. No hard-coded UI text.
- Keep work off the main thread; no blocking I/O in composables.

## Localization
Steps, tools and the reasons are in `docs/i18n/LOCALIZATION.md`; this is the short form.
- Translate in the session or with subagents (5-6 languages of one script family each), using
  `python3 scripts/translate.py brief TAG` and `import`. Never an external API; a missing key is not a blocker.
  Do not wait for native reviewers: there are none, and machine translation is the final process.
- Before translating, `translate.py lint` is clean, the glossary is filled and the pseudo-locale build (en-XA, ar-XB) looks right.
- After `generate`: `scripts/i18n_check.py --quiet`, `translate.py check --quality`, a build. With a WEB repo, also its
  size budget: languages multiply CSP hashes, per-page data and the precache.
- English text change: `catalog`, `status --strict`, then translate only what `brief` lists. Never retranslate everything.
- Do not hand-edit generated `values-*/strings.xml` or WEB messages: change `docs/i18n/translations/<tag>.json` via `import`.

## Device readiness

Before authorized device work, read [docs/DEVICE.md](docs/DEVICE.md) and use `scripts/kompakt_device.py`.
Do not implement another wake/unlock fallback. The helper handles Android keyguard and Mudita NotificationShade,
selects one device, verifies the active window and captures screenshot evidence. Inspect the image or confirm a touch.
Never change security settings or screen timeouts to make tests pass. Explicit restrictions on physical-device use
still apply; an authorized install/review includes normal wake and dismissal. A real credential prompt needs the user.

## Commands (run from the repo root)
- `scripts/run.sh`: build debug, install on the connected device, launch.
- `scripts/shot.sh [name]`: screenshot to `screenshots/`. Look at it after every UI change.
- `scripts/device-info.sh`: device facts (API, screen, density).
- Releases: only through the release pull request and the Release workflow; never sign or publish an APK by hand.
  Signing keys and credentials never belong in Git. Pull request titles follow CONTRIBUTING.md.
- `scripts/bench.sh [pkg] [activity] [runs]`: cold start, PSS, APK size.
- `./gradlew :app:assembleDebug`: compile check without a device (source `scripts/env.sh` first).
- `python3 scripts/licenses.py`: regenerate runtime licence notices after a dependency change.
- `python3 scripts/uitest.py smoke`: device check of the shared screens on the `.test` app
  (build with `assembleDebug -PtestInstall`, then install the APK using `adb -s SERIAL install -r`). Never test on `.debug`, it may hold real data.
