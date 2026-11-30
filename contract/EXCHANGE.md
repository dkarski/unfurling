# Exchange contract v1

This is the standalone English technical reference for the existing shared format. It consolidates the accepted receiver semantics of 29 November 2026; it does not change the wire format. Both products implement it independently. The executable reference is [reference/exchange.py](reference/exchange.py), with synthetic [samples](samples/) and [scenarios](exchange.feature).

## Collections and clocks

A package exports both collections: ordered habits with all completed days, and journal appearance (`mark`, `scale`, `layout`). The receiver selects whole collections. Selected collections replace local collections after one confirmation; individual habits/entries are never merged. Unselected collections and their clocks remain untouched. Language, theme, view and vibration stay on the device. Missing appearance in an older package disables that selection.

Each collection has millisecond device-clock values `lastEdit` and `baseEdit`. Any local edit, including unmarking, reorder, archive, permanent deletion and an appearance change, advances `lastEdit = max(now, lastEdit + 1)`. `baseEdit` is the last imported state's `lastEdit` (initially zero). A successful import sets both clocks to the incoming `lastEdit` for each selected collection.

Unknown icon identifiers use the existing letter fallback; unknown appearance values use defaults. The filename is `unfurling-YYYY-MM-DD-HHmm.unfurling` using local time. A file contains one complete framed part (`count=1`) with the same bytes as QR framing. Version 1 is not encrypted.

## Receiver decision

Reading, part collection and validation are automatic. A valid changed selection requires one confirmation for the whole selected scope. Equal selected data makes no change and saves no new undo copy.

For local clocks L and package clocks P:

| Status | Condition |
| --- | --- |
| First | No local habits; package-level first-load state |
| Same | `P.lastEdit = L.lastEdit`; appearance additionally requires equal values |
| Newer | `P.lastEdit > L.lastEdit` and (`L.lastEdit = L.baseEdit` or `P.baseEdit = L.lastEdit`) and no suspicious clock |
| Older | `P.lastEdit < L.lastEdit` |
| Unknown | Every other case |

Aggregate selected collection states using `same < first < newer < unknown < older`. An incoming timestamp alone does not prove that it includes local changes. A package `createdAt` or `lastEdit` more than five minutes ahead of the receiver produces the existing clock warning and prevents a confident newer classification. Old files are valid; there is no generic age warning for a file.

The question names the affected collections and undo availability. Unknown/older data keeps the cautious cancel emphasis. Cancellation or invalid input changes nothing. Visible EN/PL wording is maintained in the application resources; older wording in test scenarios is not a replacement for current product copy.

## Byte format

Unsigned varints use LEB128, seven bits per byte, least-significant group first. Day dates are local-calendar day numbers since 1970-01-01, not UTC instants. Text is UTF-8 unless specified otherwise.

Uncompressed payload:

```text
senderKind  u8       1 = Kompakt, 2 = WEB
createdAt   varint   Unix seconds from the sender's clock when the package is created
sections until end:
  type u8, length varint, bytes[length]
```

Skip unknown section types.

Section 1, habits:

```text
lastEdit varint (ms), baseEdit varint (ms), count varint
repeat count times in list/position order:
  id         16 bytes  binary UUID
  name       varint length + UTF-8, cleaned name, at most 60 characters
  icon       varint length + ASCII, length 0 means no icon
  flags      u8, bit 0 = archived, all other bits zero
  createdAt  varint, Unix seconds; 0 means unknown founding date
  firstDay   varint, day number of the first bitmap bit
  dayCount   varint, bitmap day count
  done       ceil(dayCount/8) bytes, bit i (LSB first) marks firstDay+i completed
```

The bitmap covers the first through last completed day. An empty bitmap has `dayCount=0`. Missing bits mean incomplete; an unmark is not a separate exported entry state.

Section 2, appearance/settings:

```text
lastEdit varint, baseEdit varint, count varint
repeat count times:
  key (varint length + ASCII), value (varint length + UTF-8)

mark:   Check | Fill | Cross | Dot | Pencil | Hand | Icon | Date | Chain
scale:  S | M | L | Max
layout: Named | Boxes | Grid | Sheet | Band
```

Compress as raw DEFLATE, level 9 (`Deflater(9, nowrap=true)` on Android). Browser implementation uses the corresponding raw-DEFLATE stream.

Each QR byte-mode/L-level part has a nine-byte header followed by its compressed-body chunk:

```text
'U' 'F'    2 bytes, format magic
version    u8, 1
packageId  4 bytes, CRC-32 of the complete compressed body, big endian
index      u8, 0 .. count-1
count      u8, 1 .. 255
chunk      consecutive compressed body bytes
```

Both senders default to v25-L (1273 bytes including header). Larger code uses v15-L (520 bytes including header), splitting the same package into more parts. The remembered choice is device-local. A phone-specific v40-L sender profile is not part of this release.

Multipart senders loop at approximately two seconds per code. Receivers collect in any order and show static percentage/bar feedback after the first valid part. Confirmation occurs only after complete collection and CRC validation. Kompakt renders an integer number of pixels per module.

An incoming part with `index >= count` is ignored. A different package ID is ignored while collecting the current package, subject to the implemented stalled-session restart behavior. A changed count for the same package ID restarts collection. Invalid magic, unsupported newer versions and CRC failures are rejected with the existing localized errors. A file larger than 1 MB or with `count > 1` is not accepted as a journal file.

Current deterministic measurement fixtures (not limits on habit count or years):

| Fixture | Compressed body | v25-L | v15-L |
| --- | ---: | ---: | ---: |
| Medium, 20 habits / 3 years | 3342 bytes | 3 | 7 |
| Extreme, 50 habits / 10 years | 23999 bytes | 19 | 47 |

The number of parts is `ceil(bodyBytes / (capacity - 9))`. Historical v40 test fixtures are decoder/reference cases, not the current sender default.

## Persistence and undo

Initial native habits `lastEdit` takes the maximum of habit edit time, position edit time and every entry edit time, including `done=0`; an empty collection starts at zero. Imported completed entries use the incoming collection edit time so later edits remain monotonic. Export need not include uncompleted entry rows. WEB follows the same clock rules in IndexedDB.

Immediately before replacing selected collections, save one safety copy of the current state and clocks. The saved data, imported data and clocks form one atomic transaction. Another import replaces the one undo opportunity. If data or the safety copy changes after the question was displayed, reject the write. Storage failure leaves the journal unchanged.

Undo applies only to collections selected by the last import. Changes made since import warn only for that scope. Older local copies without scope retain their original full-undo behavior. Identical selected data does not overwrite the copy. Undo consumes it and is a local edit: affected `lastEdit` values advance monotonically while `baseEdit` is retained. The copy is never exported and disappears with app-local data; exported files remain outside it.

Native schema v4 keeps exchanged appearance in SQLite with the journal/clocks/copy so import and undo are crash-atomic. Device-only preferences remain separate. No cross-store transaction is claimed for theme or language, which are not imported.
