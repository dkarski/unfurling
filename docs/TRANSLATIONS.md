# Localization process — preparation only

Owner decision E1 (29 November 2026): release 1.0.0 ships English and Polish only on WEB and APK. Full 63-language localization is planned for 1.1.0. Content Freeze, RC validation and Go/No-go for 1.0.0 cover EN/PL; other languages are not a publication blocker. Preserve all localization tooling and materials. Functional scope, quality, safety, privacy and production-readiness requirements remain unchanged. Report any confirmed mandatory InkApps language requirement as an exception; no such requirement is established by the existing project materials.

The expanded-language workflow below is retained for 1.1.0 and requires its own source freeze and localization authorization.

English and Polish are the accepted source languages. Content Freeze and authorization to start localization are still pending. The 1.1.0 target remains 63 languages, matching Life Points and Dice Roller. No new translations are included by this preparation.

Reuse matching common strings from the maintained app template or sibling apps only after checking meaning, placeholders and current navigation. Translate Unfurling-specific journal, selective import/undo, camera and exported-file language from the frozen EN source with PL as context. Preserve brand names and contract identifiers.

Follow the established process: AI-assisted translation; `scripts/i18n_check.py` for keys/placeholders/XML; Android lint for translation/plural coverage; all screens reviewed in the nine system languages (EN, IT, PL, CS, PT, ES, DE, FR, NL); remaining languages checked for overflow, RTL and script rendering. New scripts require a physical Kompakt rendering check. Automated checks do not establish linguistic quality. Invite native-speaker corrections.

Use Android legacy folders `values-iw` (he), `values-in` (id), BCP47 `values-b+fil`, `values-b+zh+Hans` and `values-b+zh+Hant`, and `values-nb` for Bokmal. Restore only languages with complete app resources and matching resourceConfigurations. Keep existing application-native language handling; no AppCompat.

The scope includes UI and the app's own privacy/terms texts. Full upstream license documents stay in the original language. Localized legal text is for convenience; the English reference must match the frozen in-app source.

Store preparation follows the same `store/LISTING.md`, 100x100 icon and up to five 480x800 synthetic screenshots convention. List only languages in the actual release APK. Do not promise 63 languages before they are present. Additional listing languages depend on verified portal requirements; no separate beta is planned.

For WEB, keep the same glossary and supported-language set, preserving next-intl ICU arguments rather than Android format strings. Both products implement their own localization resources.

`docs/i18n/languages.json` is the planned roster copied from the established reference-app metadata, not translated resources. `scripts/prepare_content.py` checks its63unique entries and active-language flags and extracts existing EN legal documents plus EN/PL hashes. No date or Content Freeze is invented. Compare these generated documents to the UI after any source change; source-hashes.json is only a pre-freeze snapshot.

The source extraction creates `docs/PRIVACY_POLICY.md` and `docs/TERMS_OF_USE.md` from the exact EN resource paragraphs and current app/contact substitutions, without inventing an effective date. These are draft source mirrors until the owner completes the release-content gate.

`python3 scripts/l10n_shots.py --plan` validates currently active source languages and eleven navigation paths without ADB. After localization/device authorization, use an explicit `--serial` and `--reset-test-data` for focused captures of the disposable `.test` app. This reuses the reference-app preferences/UI-dump method. Physical execution is still required; this focused tool does not cover every data confirmation, long scroll, keyboard or RC scenario. The complete scenario matrix and nine-system-language review remain mandatory after localization.
