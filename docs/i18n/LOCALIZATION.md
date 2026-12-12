# Localizing an Ink app (process and tools)

This file is the single source for how an Ink app is translated. Unfurling did 61 languages this way (APK and WEB).
Rules for agents are in `AGENTS.md`; this file holds the steps and the reasons.

## Decisions (owner, 2026-12)
- Translation is done by Claude **in a session or by subagents**, never through an external API (no API key is needed,
  and a missing key is never a blocker). Results enter through `scripts/translate.py import`, which validates them.
- There are **no native-speaker reviewers**. Machine translation is the final process, so quality comes from context,
  a fixed glossary and automatic checks (below), not from review. Do not stop work waiting for a reviewer.
- English and Polish are hand-written and approved; the tool never generates them.

## The tool: `scripts/translate.py` (+ `docs/i18n/`)
`catalog` joins the English texts (APK `values/strings.xml`; WEB `en.json` if `../<app>-web` exists) into
`docs/i18n/catalog.json`; `reuse` copies approved translations of identical texts from the sibling apps and this
template (the template already ships translations of its stock strings); `brief TAG` writes the translator's brief
(rules, glossary, texts still missing or changed); `import TAG FILE.json` validates and stores the answer;
`generate` writes `values-*/strings.xml` (and WEB messages) for complete languages and registers them in
`AppLanguage.kt`, `resourceConfigurations` and the WEB routing; `check [--quality]`, `status [--strict]`, `lint`.
Data: `docs/i18n/{languages,glossary,catalog}.json`, `docs/i18n/translations/<tag>.json` (the English each text was
made from is stored as a hash, so a changed English text is the only thing translated again).

## Before the first translation (readiness)
1. `python3 scripts/translate.py lint` has no issues: placeholders numbered (`%1$s`), English and Polish in step, no
   hard-coded text, no text over 300 characters.
2. Write translatable English: no idioms or wordplay ("Room for something new"), one term per concept, no sentence
   built from pieces. These are the texts that translate worst.
3. Fill `docs/i18n/glossary.json`: `app` (name and a one-line description the translator sees), `keep` (names that stay),
   `terms` (one fixed translation per concept: the English term, the Polish anchor and the meaning), `verbatim`.
4. List the short labels (buttons, tabs, weekday initials) in `scripts/i18n_short_labels.txt`; their length is enforced.
5. Run a debug build with the pseudo-locales (en-XA is about 30% longer, ar-XB is mirrored) and fix clipping first.
6. With a WEB repo: build it with every language once (copy `en.json` into 63 files) and check the build size budget
   (CSP hashes, per-page data and the precache grow with the number of languages).
7. Declare Content Freeze for the texts, or accept that the next change costs only the changed texts.

## Translating
1. `catalog`, then `reuse`.
2. Per language group of 5-6 languages of one script family, give a subagent: `python3 scripts/translate.py brief TAG
   --out /tmp/brief-TAG.md`, "translate it into `/tmp/TAG.json`, run `translate.py import TAG /tmp/TAG.json`, fix the
   rejected ids, report one line per language". Do not translate 60 languages in the main session (cost and context).
3. `generate` (no arguments: every complete language), then `python3 scripts/i18n_check.py --quiet`,
   `translate.py check --quality`, the unit tests and a build.

## Quality without native speakers
Technical correctness is checked by machine; linguistic correctness is only made more likely.
- Automatic: placeholders, tags, plural categories (CLDR), ICU structure, short-label length (`import` rejects),
  wrong script or English left over, identical to English, length far from English (`check --quality`).
- By context: glossary terms, the app description, the approved Polish text as meaning anchor.
- Look at the risky ones: legal and privacy texts, data-loss warnings and confirmations, destructive buttons.
- Low-resource languages (rm, lo, my, km, ka, mn, si, ky, kk, ne) are the least certain: say so in the release notes.
- Screens: `scripts/l10n_shots.py` for a few languages (long, right-to-left, a different script) on the device.

## Updating
Change the English text, run `catalog`, then `status` (it lists stale and missing texts per language;
`status --strict` fails on stale ones). For each language `brief TAG` asks only for those texts. Then `import`,
`generate`, the checks above. Platform-only texts have their own ids (`web:...` or the APK name).

## Measured cost (Unfurling, 2 to 63 languages)
APK +1.6 MB (about 26 KB per language, all in `resources.arsc`), no change in start time or memory. WEB: the first
visit is unchanged (shared files plus the language in use), each further language is about 0.5 MB; the distribution
is 107 MB because every page repeats the language's messages. Details: Unfurling `ink-unfurling` TASK-1.
