#!/usr/bin/env python3
"""Exports and checks the InkApps store icon (store/store.svg -> store/icon-100.png).

  python3 scripts/store_icon.py export   # store/store.svg -> store/icon-100.png, then check
  python3 scripts/store_icon.py check    # check store/icon-100.png only (CI)

The store draws its own border around every icon, so the upload must not have one. Export renders the SVG with
headless Chrome (CHROME=/path/to/chrome to override) and keeps its anti-aliasing: the store is a web page on ordinary
screens, and a hard black-and-white threshold leaves jagged diagonals and curves. The result is an 8-bit RGB PNG on
white. 1-bit PNGs upload to the portal but show blank, so they are refused.
Standard library only, so the check runs anywhere.
"""
import os
import shutil
import struct
import subprocess
import sys
import tempfile
import zlib
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SVG = ROOT / "store" / "store.svg"
PNG = ROOT / "store" / "icon-100.png"
SIZE = 100  # the portal accepts exactly 100 x 100
EDGE = 8  # empty band along every edge: no border, no tile background
MAX_BYTES = 1024 * 1024  # portal limit
CHROMES = [
    "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome",
    "/Applications/Chromium.app/Contents/MacOS/Chromium",
    "google-chrome",
    "chromium",
    "chromium-browser",
]


def read_png(path):
    """Returns (width, height, bit depth, colour type, rows of grey values) for non-interlaced 8-bit PNGs."""
    data = Path(path).read_bytes()
    if data[:8] != b"\x89PNG\r\n\x1a\n":
        raise ValueError("not a PNG file")
    pos, idat, header = 8, b"", None
    while pos < len(data):
        length, kind = struct.unpack(">I4s", data[pos:pos + 8])
        body = data[pos + 8:pos + 8 + length]
        if kind == b"IHDR":
            header = struct.unpack(">IIBBBBB", body)
        elif kind == b"IDAT":
            idat += body
        pos += 12 + length
    width, height, depth, colour, _, _, interlace = header
    channels = {0: 1, 2: 3, 4: 2, 6: 4}.get(colour)
    if depth != 8 or channels is None or interlace:
        return width, height, depth, colour, None
    raw, stride, rows, prev = zlib.decompress(idat), width * channels, [], bytearray(width * channels)
    for y in range(height):
        start = y * (stride + 1)
        kind, line = raw[start], bytearray(raw[start + 1:start + 1 + stride])
        for i in range(stride):
            a = line[i - channels] if i >= channels else 0
            b, c = prev[i], prev[i - channels] if i >= channels else 0
            if kind == 1:
                line[i] = (line[i] + a) & 255
            elif kind == 2:
                line[i] = (line[i] + b) & 255
            elif kind == 3:
                line[i] = (line[i] + (a + b) // 2) & 255
            elif kind == 4:
                p = a + b - c
                pa, pb, pc = abs(p - a), abs(p - b), abs(p - c)
                line[i] = (line[i] + (a if pa <= pb and pa <= pc else b if pb <= pc else c)) & 255
        prev = line
        row = []
        for x in range(width):
            px = line[x * channels:(x + 1) * channels]
            grey = px[0] if channels < 3 else round(0.299 * px[0] + 0.587 * px[1] + 0.114 * px[2])
            alpha = px[-1] if channels in (2, 4) else 255
            row.append(round(grey * alpha / 255 + 255 * (255 - alpha) / 255))  # on white
        rows.append(row)
    return width, height, depth, colour, rows


def write_png(path, rows):
    """Saves grey rows as an 8-bit RGB PNG."""
    raw = b"".join(b"\x00" + bytes(v for g in row for v in (g, g, g)) for row in rows)

    def chunk(kind, body):
        return struct.pack(">I", len(body)) + kind + body + struct.pack(">I", zlib.crc32(kind + body))

    header = struct.pack(">IIBBBBB", len(rows[0]), len(rows), 8, 2, 0, 0, 0)
    Path(path).write_bytes(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", header) + chunk(b"IDAT", zlib.compress(raw, 9))
                           + chunk(b"IEND", b""))


def check(path=PNG):
    problems = []
    if not Path(path).exists():
        return [f"{path} is missing; run: python3 scripts/store_icon.py export"]
    if Path(path).stat().st_size > MAX_BYTES:
        problems.append("larger than 1 MB")
    width, height, depth, colour, rows = read_png(path)
    if (width, height) != (SIZE, SIZE):
        problems.append(f"{width} x {height}, must be {SIZE} x {SIZE}")
    if depth != 8 or colour != 2:
        problems.append(f"bit depth {depth}, colour type {colour}: must be 8-bit RGB as exported (1-bit PNGs upload but show blank)")
    if rows:
        if not any(g < 128 for row in rows for g in row):
            problems.append("is blank")
        edge = [(x, y) for y, row in enumerate(rows) for x, g in enumerate(row)
                if g < 250 and min(x, y, width - 1 - x, height - 1 - y) < EDGE]
        if edge:
            problems.append(f"{len(edge)} non-white pixels within {EDGE} px of the edge: the store draws the border, "
                            "the icon must not have one")
    return problems


def find_chrome():
    for candidate in [os.environ.get("CHROME")] + CHROMES:
        if candidate and (Path(candidate).exists() or shutil.which(candidate)):
            return shutil.which(candidate) or candidate
    sys.exit("Chrome not found; set CHROME=/path/to/chrome")


def export(svg=SVG, png=PNG):
    with tempfile.TemporaryDirectory() as tmp:
        shot = Path(tmp) / "shot.png"
        subprocess.run([find_chrome(), "--headless=new", "--disable-gpu", "--hide-scrollbars",
                        "--force-device-scale-factor=1", f"--window-size={SIZE},{SIZE}",
                        "--default-background-color=FFFFFFFF", f"--user-data-dir={tmp}/profile",
                        f"--screenshot={shot}", Path(svg).resolve().as_uri()],
                       check=True, capture_output=True)
        width, height, _, _, rows = read_png(shot)
    if rows is None or (width, height) != (SIZE, SIZE):
        sys.exit(f"Chrome returned a {width} x {height} screenshot, expected {SIZE} x {SIZE}")
    write_png(png, rows)
    print(f"Wrote {png.relative_to(ROOT)}")


def main():
    command = sys.argv[1] if len(sys.argv) > 1 else "check"
    if command == "export":
        export()
    elif command != "check":
        sys.exit(__doc__)
    problems = check()
    if problems:
        sys.exit("store/icon-100.png: " + "; ".join(problems))
    print("store/icon-100.png: OK (100 x 100, 8-bit RGB, no border)")


if __name__ == "__main__":
    main()
