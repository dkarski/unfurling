"""Unfurling exchange reference, version 1 (../EXCHANGE.md). Generates and validates sample packages.
Each application implements the contract independently.

  python3 -I exchange.py test                 # sprawdza reguły i format
  python3 -I exchange.py encode state.json DIR  # zapisuje payload.bin, body.bin, part-NN.bin (v25-L) i partsV40-NN.bin
  python3 -I exchange.py decode part-*.bin    # składa kody i wypisuje stan jako JSON
"""
import json, struct, sys, uuid, zlib
from datetime import date, datetime, timezone
from pathlib import Path

VERSION = 1
MAGIC = b"UF"
HEADER = 9
CAP_V25L, CAP_V40L = 1273, 2953
SETTINGS_KEYS = {"mark": {"Check", "Fill", "Cross", "Dot", "Pencil", "Hand", "Icon", "Date", "Chain"},
                 "scale": {"S", "M", "L", "Max"}, "layout": {"Named", "Boxes", "Grid", "Sheet", "Band"}}
EPOCH = date(1970, 1, 1)


class Rejected(Exception):
    """Kod odrzucony; komunikat dla użytkownika w args[0]."""


# --- varint ---------------------------------------------------------------------------------------------------------
def varint(n: int) -> bytes:
    out = bytearray()
    while True:
        b = n & 0x7F; n >>= 7
        out.append(b | (0x80 if n else 0))
        if not n:
            return bytes(out)

class Reader:
    def __init__(self, b: bytes): self.b, self.i = b, 0
    def u8(self): v = self.b[self.i]; self.i += 1; return v
    def take(self, n): v = self.b[self.i:self.i + n]; self.i += n; return v
    def varint(self):
        n = shift = 0
        while True:
            b = self.u8(); n |= (b & 0x7F) << shift; shift += 7
            if not b & 0x80:
                return n
    def text(self): return self.take(self.varint()).decode()
    def done(self): return self.i >= len(self.b)

def day(d: str) -> int: return (date.fromisoformat(d) - EPOCH).days
def iso(n: int) -> str: return date.fromordinal(EPOCH.toordinal() + n).isoformat()


# --- payload --------------------------------------------------------------------------------------------------------
# Stan (JSON): {"senderKind": "kompakt"|"web", "createdAt": s,
#   "habits": {"lastEdit": ms, "baseEdit": ms, "list": [{"id", "name", "icon", "archived", "createdAt", "done": ["RRRR-MM-DD", ...]}]},
#   "settings": {"lastEdit", "baseEdit", "values": {"mark": "Fill", ...}}}   (settings opcjonalne)

def encode(state: dict) -> bytes:
    out = bytearray([{"kompakt": 1, "web": 2}[state["senderKind"]]]) + varint(state["createdAt"])
    h = state["habits"]
    sec = bytearray(varint(h["lastEdit"]) + varint(h["baseEdit"]) + varint(len(h["list"])))
    for x in h["list"]:
        name, icon = x["name"].encode(), (x.get("icon") or "").encode("ascii")
        days = sorted(day(d) for d in set(x["done"]))
        first, count = (days[0], days[-1] - days[0] + 1) if days else (0, 0)
        bits = bytearray((count + 7) // 8)
        for d in days:
            bits[(d - first) // 8] |= 1 << ((d - first) % 8)
        sec += uuid.UUID(x["id"]).bytes + varint(len(name)) + name + varint(len(icon)) + icon
        sec += bytes([1 if x.get("archived") else 0]) + varint(x.get("createdAt") or 0) + varint(first) + varint(count) + bits
    out += b"\x01" + varint(len(sec)) + sec
    if "settings" in state:
        s = state["settings"]
        sec = bytearray(varint(s["lastEdit"]) + varint(s["baseEdit"]) + varint(len(s["values"])))
        for k, v in sorted(s["values"].items()):
            sec += varint(len(k)) + k.encode("ascii") + varint(len(v.encode())) + v.encode()
        out += b"\x02" + varint(len(sec)) + sec
    return bytes(out)

def decode(payload: bytes) -> dict:
    r = Reader(payload)
    state = {"senderKind": {1: "kompakt", 2: "web"}.get(r.u8(), "unknown"), "createdAt": r.varint()}
    while not r.done():
        kind, sec = r.u8(), Reader(r.take(r.varint()))
        if kind == 1:
            h = {"lastEdit": sec.varint(), "baseEdit": sec.varint(), "list": []}
            for _ in range(sec.varint()):
                hid = str(uuid.UUID(bytes=bytes(sec.take(16)))); name = sec.text(); icon = sec.text() or None
                flags, created, first, count = sec.u8(), sec.varint(), sec.varint(), sec.varint()
                bits = sec.take((count + 7) // 8)
                done = [iso(first + i) for i in range(count) if bits[i // 8] >> (i % 8) & 1]
                h["list"].append({"id": hid, "name": name, "icon": icon, "archived": bool(flags & 1), "createdAt": created, "done": done})
            state["habits"] = h
        elif kind == 2:
            s = {"lastEdit": sec.varint(), "baseEdit": sec.varint(), "values": {}}
            for _ in range(sec.varint()):
                k, v = sec.text(), sec.text()
                if v in SETTINGS_KEYS.get(k, ()):  # nieznany klucz albo wartość: pomijamy (domyślne)
                    s["values"][k] = v
            state["settings"] = s
        # nieznana sekcja: pominięta
    return state


# --- kody QR --------------------------------------------------------------------------------------------------------
def deflate(b: bytes) -> bytes:
    c = zlib.compressobj(9, zlib.DEFLATED, -15); return c.compress(b) + c.flush()

def split(payload: bytes, capacity: int) -> list[bytes]:
    body = deflate(payload)
    room = capacity - HEADER
    count = max(1, -(-len(body) // room))
    if count > 255:
        raise ValueError("paczka za duża")
    size = -(-len(body) // count)  # równe kawałki
    pid = struct.pack(">I", zlib.crc32(body))
    return [MAGIC + bytes([VERSION]) + pid + bytes([i, count]) + body[i * size:(i + 1) * size] for i in range(count)]

class Collector:
    """Zbiera części w dowolnej kolejności. add() zwraca payload po komplecie, wcześniej None."""
    def __init__(self): self.pid, self.parts, self.count = None, {}, 0
    def add(self, code: bytes):
        if code[:2] != MAGIC:
            raise Rejected("To nie jest kod Unfurling")
        if code[2] > VERSION:
            raise Rejected("Ten kod jest z nowszej wersji Unfurling. Zaktualizuj aplikację.")
        pid, i, n = code[3:7], code[7], code[8]
        if self.pid is None:
            self.pid, self.count = pid, n
        if pid != self.pid:
            return None  # inna paczka: ignorujemy
        self.parts[i] = code[HEADER:]
        if len(self.parts) < self.count:
            return None
        body = b"".join(self.parts[k] for k in range(self.count))
        if struct.pack(">I", zlib.crc32(body)) != self.pid:
            self.pid, self.parts = None, {}
            raise Rejected("Kod uszkodzony, zeskanuj ponownie")
        return zlib.decompress(body, -15)
    def progress(self): return len(self.parts), self.count


# --- decyzja odbiorcy -----------------------------------------------------------------------------------------------
def decide(local: dict, incoming: dict, local_nonempty: bool = True) -> dict:
    """local/incoming: {"lastEdit", "baseEdit"} jednej kolekcji. Wynik: same | newer | older | first, plus loses_local_changes."""
    if not local_nonempty:
        return {"result": "first", "loses_local_changes": False}
    if incoming["lastEdit"] == local["lastEdit"]:
        return {"result": "same", "loses_local_changes": False}
    loses = local["lastEdit"] > local["baseEdit"] and local["lastEdit"] > incoming["baseEdit"]
    return {"result": "newer" if incoming["lastEdit"] > local["lastEdit"] else "older", "loses_local_changes": loses}

ORDER = ["same", "first", "newer", "unknown", "older"]

def status(local: dict, incoming: dict, clock_ahead: bool = False, values_equal: bool | None = None) -> str:
    """Stan kolekcji wg §2 (27.11). values_equal tylko dla wyglądu."""
    if incoming["lastEdit"] == local["lastEdit"] or values_equal:
        return "same"
    if not clock_ahead and incoming["lastEdit"] > local["lastEdit"] and (
            local["lastEdit"] == local["baseEdit"] or incoming["baseEdit"] == local["lastEdit"]):
        return "newer"
    if incoming["lastEdit"] < local["lastEdit"]:
        return "older"
    return "unknown"

def package_status(local_has_habits: bool, *statuses: str) -> str:
    if not local_has_habits:
        return "first"
    return max(statuses, key=ORDER.index)

def accept(incoming: dict) -> dict:
    """Stan czasów kolekcji po wczytaniu."""
    return {"lastEdit": incoming["lastEdit"], "baseEdit": incoming["lastEdit"]}

def edit(c: dict, now: int) -> dict:
    return {"lastEdit": max(now, c["lastEdit"] + 1), "baseEdit": c["baseEdit"]}

def clock_warning(created_at_s: int, last_edit_ms: int, now_s: int) -> str | None:
    if created_at_s > now_s + 300 or last_edit_ms // 1000 > now_s + 300:
        return "ahead"
    if created_at_s < now_s - 86400:
        return "stale"
    return None


# --- testy ----------------------------------------------------------------------------------------------------------
def test():
    sample = json.loads((Path(__file__).parent.parent / "samples" / "sample.json").read_text())
    p = encode(sample)
    assert decode(p) == sample, "zapis i odczyt dają ten sam stan"
    for cap in (CAP_V25L, CAP_V40L, 200):
        parts = split(p, cap)
        assert all(len(x) <= cap for x in parts)
        c = Collector(); got = None
        for x in reversed(parts):  # dowolna kolejność
            got = c.add(x)
        assert got == p, f"składanie części ({cap} B)"
    c = Collector(); a = split(p, 200); c.add(a[0]); c.add(split(encode({**sample, "createdAt": 1}), 200)[1])
    assert c.progress() == (1, len(a)), "obca paczka nie miesza się z bieżącą"
    for bad, msg in [(b"XX" + a[0][2:], "To nie jest"), (a[0][:2] + b"\x02" + a[0][3:], "nowszej wersji")]:
        try:
            Collector().add(bad); assert False
        except Rejected as e:
            assert msg in e.args[0]
    broken = [x[:-1] + bytes([x[-1] ^ 1]) for x in split(p, CAP_V40L)]
    try:
        Collector().add(broken[0]); assert False, "uszkodzony"
    except Rejected as e:
        assert "uszkodzony" in e.args[0]

    # scenariusze z exchange.feature
    T = 1_000_000
    K, W = {"lastEdit": T, "baseEdit": 0}, {"lastEdit": 0, "baseEdit": 0}
    assert decide(W, K, local_nonempty=False)["result"] == "first"                       # U1
    W = accept(K)
    assert decide(W, K)["result"] == "same"                                              # U5
    K = edit(K, T + 10)
    assert decide(W, K) == {"result": "newer", "loses_local_changes": False}             # U2
    assert decide(K, W) == {"result": "older", "loses_local_changes": True}              # U3: starszy stan nadpisałby zmiany Kompakta
    W = accept(K); W = edit(W, T + 20)
    assert decide(K, W) == {"result": "newer", "loses_local_changes": False}             # web zmienił, Kompakt nie: bez ostrzeżenia
    K = edit(K, T + 30)
    assert decide(K, W) == {"result": "older", "loses_local_changes": True}              # U4: zmiany na obu
    assert decide(W, K) == {"result": "newer", "loses_local_changes": True}
    assert clock_warning(T + 4000, 0, T) == "ahead" and clock_warning(T - 90000, 0, T) == "stale" and clock_warning(T - 60, 0, T) is None
    # §2 z 27.11: „nowsze” tylko, gdy wynika z baseEdit
    T = 2_000_000
    K, W = {"lastEdit": T, "baseEdit": 0}, {"lastEdit": 0, "baseEdit": 0}
    assert package_status(False, status(W, K)) == "first"                                   # U1
    W = accept(K); assert status(W, K) == "same"                                            # U5
    K = edit(K, T + 10); assert status(W, K) == "newer"                                     # U2
    assert status(K, W) == "older"                                                          # U3
    W = edit(W, T + 20); assert status(K, W) == "unknown" and status(W, K) == "older"       # U4: obie strony zmienione
    assert status(accept(K), edit(accept(K), T + 30)) == "newer"                            # nadawca zbudował na tym stanie
    assert status(accept(K), edit(accept(K), T + 30), clock_ahead=True) == "unknown"         # U12
    assert package_status(True, "newer", "older") == "older" and package_status(True, "same", "newer") == "newer"
    print("PASS")


if __name__ == "__main__":
    cmd = sys.argv[1] if len(sys.argv) > 1 else "test"
    if cmd == "test":
        test()
    elif cmd == "encode":
        state, out = json.loads(Path(sys.argv[2]).read_text()), Path(sys.argv[3]); out.mkdir(parents=True, exist_ok=True)
        p = encode(state); (out / "payload.bin").write_bytes(p); (out / "body.bin").write_bytes(deflate(p))
        for name, cap in (("part", CAP_V25L), ("partV40", CAP_V40L)):
            for i, x in enumerate(split(p, cap)):
                (out / f"{name}-{i:02d}.bin").write_bytes(x)
        print(f"payload {len(p)} B, body {len(deflate(p))} B, v25-L {len(split(p, CAP_V25L))} kod(y), v40-L {len(split(p, CAP_V40L))}")
    elif cmd == "decode":
        c = Collector(); got = None
        for f in sys.argv[2:]:
            got = c.add(Path(f).read_bytes())
        print(json.dumps(decode(got), ensure_ascii=False, indent=1) if got else f"niekompletne: {c.progress()}")
