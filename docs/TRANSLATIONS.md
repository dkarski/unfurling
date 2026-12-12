# Translations

Unfurling ships in English and Polish. English in `app/src/main/res/values/strings.xml` is the source and the
fallback; Polish is in `values-pl/strings.xml`. All texts are in the APK and work offline.

## How the language is chosen

- **System default**: the app follows the phone's language. Any phone language other than Polish falls back to
  English.
- **Settings > Language**: System default, English or Polski, saved on the phone. Each language is shown in its own
  name.

The code is in `data/AppLanguage.kt` (the list) and `data/AppLocale.kt` (applies the language to the Activity
context). It does not use AppCompat, and `LocaleManager` needs API 33.

`resourceConfigurations` in `app/build.gradle.kts` limits the APK to these languages, so library texts never appear
in a language the app does not offer.

## Adding or changing a text

1. Edit English in `values/strings.xml`, then Polish in `values-pl/strings.xml`. Keep placeholders (`%1$s`, `%1$d`)
   and escaping (`\'`, `\n`).
2. Run `python3 scripts/i18n_check.py` (0 errors) and `./gradlew :app:lintDebug`. Short labels (buttons, tabs, Day and
   Week, weekday initials) are listed in `scripts/i18n_short_labels.txt`; the check warns when their translation is
   very long.
3. Check the changed screens in both languages. `python3 scripts/l10n_shots.py --plan` validates the resources and
   navigation paths without a device; `python3 scripts/l10n_shots.py --serial SERIAL --reset-test-data` captures
   them from the `.test` app with synthetic data.

## Adding a language

1. Add `values-<code>/strings.xml` with every key. Android uses legacy or BCP 47 folder names for some languages:
   `values-iw` (Hebrew), `values-in` (Indonesian), `values-b+fil` (Filipino), `values-b+zh+Hans` and
   `values-b+zh+Hant` (Chinese), `values-nb` (Norwegian Bokmål).
2. Add the language to `AppLanguages` in `data/AppLanguage.kt` and to `resourceConfigurations`.
3. Run the checks above and look at every screen in the new language. A new script needs a rendering check on a
   Kompakt.

`docs/i18n/languages.json` lists 63 languages, each with its Android folder and web locale;
`currentlyAvailable` marks those in the app. `python3 scripts/prepare_content.py` updates those flags.

## Machine translation pipeline (all 61 languages translated by machine, unreviewed)

Process, rules and readiness checklist: `docs/i18n/LOCALIZATION.md` (copy of the template's). This section is what is specific to Unfurling.

`scripts/translate.py` keeps one source of truth for APK and WEB (`python3 scripts/translate.py --help`):
`catalog` joins the English texts of both platforms into `docs/i18n/catalog.json` (a text is shared only when its
English and its approved Polish are both identical); `reuse` copies matching approved translations from Lifepoints,
Dice Roller and the template; `brief TAG` writes the translator's brief (rules, `docs/i18n/glossary.json` and the missing or changed
texts) for a session or a subagent, whose answer `import TAG FILE.json` validates and stores; `generate TAG` writes `values-*/strings.xml` and the WEB
`src/i18n/messages/<locale>.json` once a language is complete; `check` validates placeholders, tags, writing lines
and plural categories (CLDR). Results are in `docs/i18n/translations/<tag>.json`. They are machine output and not
linguistically reviewed. English and Polish stay hand-written. No external API is used. New or changed English
texts are the only ones `brief` asks for.

## Legal texts

`docs/PRIVACY_POLICY.md` and `docs/TERMS_OF_USE.md` are generated from the English in-app texts by
`python3 scripts/prepare_content.py`; run it after changing them. The in-app Polish versions are translations for
convenience; the English versions are the reference. Full third-party license documents stay in their original
language.
