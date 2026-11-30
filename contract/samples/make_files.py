"""Pliki testowe .unfurling (EXCHANGE.md §1: jedna część paczki) do testów wydajności i pętli kodów.

  python3 -I make_files.py      # zapisuje medium.unfurling i extreme.unfurling obok

medium:  20 nawyków, 3 lata (zwykły kod: 3 kody, „Większy kod”: 7)
extreme: 50 nawyków, 10 lat (EXCHANGE.md §4: przypadek skrajny; 19 kodów, „Większy kod”: ok. 46)
Stałe ziarno i stała data, więc pliki są zawsze takie same.
"""
import random, struct, sys, uuid, zlib
from datetime import date, datetime, timedelta, timezone
from pathlib import Path

HERE = Path(__file__).parent
sys.path.insert(0, str(HERE.parent / "reference"))
import exchange as X  # noqa: E402

NAMES = ["Spacer", "Woda", "Czytanie", "Rozciąganie", "Odpoczynek", "Medytacja", "Dziennik", "Sen przed 23", "Warzywa", "Bez telefonu"]
TODAY = date(2026, 11, 27)
NOW = datetime(2026, 11, 27, 12, 0, tzinfo=timezone.utc)


def make(name: str, habits: int, days: int) -> None:
    rnd = random.Random(7)
    start = TODAY - timedelta(days=days)
    now_ms = int(NOW.timestamp() * 1000)
    rows = []
    for i in range(habits):
        p = rnd.uniform(0.3, 0.8)
        done = [(start + timedelta(days=d)).isoformat() for d in range(days + 1) if rnd.random() < p]
        rows.append({"id": str(uuid.UUID(int=rnd.getrandbits(128), version=4)), "name": f"{NAMES[i % 10]} {i // 10 + 1}",
                     "icon": None, "archived": i >= habits - habits // 10, "createdAt": int(datetime.combine(start, datetime.min.time(), timezone.utc).timestamp()),
                     "done": done})
    state = {"senderKind": "web", "createdAt": now_ms // 1000,
             "habits": {"lastEdit": now_ms, "baseEdit": 0, "list": rows},
             "settings": {"lastEdit": now_ms, "baseEdit": 0, "values": {"mark": "Fill", "scale": "L", "layout": "Boxes"}}}
    body = X.deflate(X.encode(state))
    part = X.MAGIC + bytes([X.VERSION]) + struct.pack(">I", zlib.crc32(body)) + bytes([0, 1]) + body
    (HERE / f"{name}.unfurling").write_bytes(part)
    print(f"{name}: body {len(body)} B, kody v25-L: {-(-len(body) // (1273 - 9))}, v15-L: {-(-len(body) // (520 - 9))}")


if __name__ == "__main__":
    make("medium", 20, 3 * 365)
    make("extreme", 50, 10 * 365)
