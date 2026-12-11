# Product acceptance

The accepted application is a local habit journal for Mudita Kompakt. Existing hardware and regression results are retained privately; this document lists behavior, not new test results.

- Day and Week show the same persisted journal. Future dates cannot be marked. The calendar and habit details keep their selected period and return path.
- A habit can be created, renamed, assigned an icon, reordered, archived, restored and permanently deleted after confirmation. Multi-selection preserves the accepted navigation and confirmation rules.
- Appearance settings (mark, size, layout) apply consistently; theme, language and vibration remain local device choices. EN and PL are the current languages.
- The app has no INTERNET permission, accounts, ads or tracking. CAMERA is requested only upon scanning. Denial leaves file exchange available.
- File export and QR export contain the journal and its exchanged appearance. The recipient chooses the collections to load; unselected collections remain unchanged.
- Imported collections, clocks and the single safety copy are committed atomically. Undo restores only imported collections and respects newer edits. Old safety copies remain compatible.
- File picker cancellation, process recreation, incomplete QR sequences and invalid payloads do not replace the journal.
- Exported files live outside app-private storage; uninstall does not delete those files.
- About provides contact, terms, privacy and full license texts offline. Tip jar displays an address/QR for another device; tips unlock nothing.

Exact wire format, collection clocks, conflict decisions and synthetic cases: [contract](../contract/README.md). Reference implementation: `contract/reference/exchange.py`.

Release acceptance additionally requires a production signing decision, verified certificate/version, update preservation on the same key, physical device checks and explicit release approval. A `.test` build is not a release candidate.

## First use and mobile returns

- An empty journal retains the illustration and tagline and explains adding habits/marking days. “Add your first habit” is reserved for a locally new journal; existing/archived journals use “Add habit”.
- Mobile add and edit forms show the name and a compact icon/monogram preview leading to the existing full-screen picker. The draft survives picker navigation; desktop keeps its existing compact form.
- Adding from the empty journal returns to the journal after saving and to the empty state after cancelling. Adding from management returns to the habit list.
- Only a successful first local addition arms the contextual history/mark captions below the first row. Dismissal is remembered on this device and is not exchanged. Saving a second habit ends the tip for good, also for an update from 1.0.0 with two habits and an active tip. Existing habits (including archived ones) and imports do not arm it; marking a day does not dismiss it. In Week, separate lines lead from the habit icon and the day cell to their respective captions. Empty data at the first run of this version is treated as new, including installations whose old habits were already permanently deleted.
- Ordinary mobile Back: Habits, Archive and Settings → Menu → Journal. App controls, Android Back and browser history follow the same entry path. Selection/picker modes close first; completed operations retain their useful destination. Day/Week behavior is otherwise unchanged.

## Release 1.0.0 language acceptance

Offer English and Polski only, with the resolved active interface language selected and shown in Settings; no separate system-default row. Existing automatic system-language preferences remain readable, and a manual language choice stays on the device.

Validate all release flows and source content in EN/PL for Content Freeze, RC and Go/No-go. Additional-language, RTL and new-script localization acceptance belongs to 1.1.0; all other functional, quality, safety, privacy and production-readiness criteria remain unchanged.
