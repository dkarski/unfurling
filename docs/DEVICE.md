# Device readiness on Mudita Kompakt

Use `scripts/kompakt_device.py` before device interaction. This is the template source of the procedure; applications carry identical copies of this document, the helper and its host tests. Do not invent a separate wake implementation in an app or a temporary script.

```bash
# Pin the device when more than one device or emulator is connected.
export ANDROID_SERIAL=0123456789ABCDEF
python3 scripts/kompakt_device.py --package dev.example.app.test --screenshot /tmp/device-ready.png
# To open an app when that action is authorized:
python3 scripts/kompakt_device.py --package dev.example.app.test \
  --activity dev.example.app.test/dev.example.app.MainActivity --screenshot /tmp/device-ready.png
python3 -m unittest discover -s scripts -p 'test_kompakt_device.py'
```

A single connected device can be selected automatically. Multiple devices require a serial; no implicit preference for the physical phone. SDK adb is preferred to an unrelated adb in PATH. An unavailable or unauthorized device is an error, never an empty successful result. Do not restart the shared adb server to recover one device.

## Procedure and evidence

1. `input keyevent KEYCODE_WAKEUP`.
2. `wm dismiss-keyguard` to request dismissal of the Android keyguard.
3. `cmd statusbar collapse` to close Mudita's NotificationShade/control panel.
4. Open only the explicitly authorized activity, if requested. Check `mCurrentFocus`, keyguard state and a complete screenshot, then recheck focus after capture. A different foreground app is an error when a package was requested.
5. Inspect the screenshot or confirm a meaningful, authorized touch before reporting usable UI. Focus and an accessibility tree alone can describe the app under an overlay. A successful command or install is not evidence that the app is visible.

Both layers must be handled, in that order. Dismissing just Android's keyguard misses Mudita's panel; collapsing just the panel can leave Android's keyguard. Speculative swipes, Back and Home after collapse can open another panel or change the screen. Do not append them as an unlock fallback.

Call readiness again after inactivity or before the next interaction, not from a persistent background loop. This recovers from ordinary auto-lock without changing the configured screen timeout. UI helpers do this before reading nodes or saving a screenshot. There is no promise that an idle phone stays unlocked indefinitely.

## Authorization and limits

- Preparing an authorized test/install/review includes normal wake and dismissal; it does not require another approval for every key event. Explicit device restrictions and another user's/agent's exclusive session still apply. Permission to install does not authorize full regression or clearing another app's data.
- Never disable the lock, change a PIN/password, change security settings or timeouts, use `svc power stayon`, or bypass credential authentication. A secure keyguard that requires user credentials must remain secure.
- On failure, stop device input, retain the screenshot and error, do all independent work and request only the necessary physical connection or credential action. Report the exact failed procedure; do not make a generic lock-screen question the entire result.
- UI regression remains restricted to the disposable `.test` application. Explicitly opening `.debug` for the owner's review is allowed when requested; this is not permission for destructive tests.
- Do not use Gradle `installDebug` with several devices connected. Build with `assembleDebug`, then `adb -s SERIAL install -r APK` for one authorized device.

The helper bounds attempts and fails closed. It does not install, reset, uninstall, change an app language, collect credentials, or change device settings. Its screenshots show software layout, not physical E Ink readability or ergonomics.

A workflow that intentionally opens a system file picker may pass its exact package in the Python API `allowed_packages`; this is an explicit exception for that workflow, not permission to interact with arbitrary apps.
