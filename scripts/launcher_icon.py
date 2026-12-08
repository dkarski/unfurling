#!/usr/bin/env python3
"""Checks the monochrome layer of the launcher icon (themed icons).

  python3 scripts/launcher_icon.py check

Launchers with themed icons (Android 13+) take only the alpha channel of the <monochrome> layer in
app/src/main/res/mipmap-anydpi/ic_launcher.xml and tint it. A frame with an opaque fill (even a white one) has
alpha 1 over its whole area, so the mark inside it disappears and the icon becomes one solid shape. The layer
must therefore be the mark alone, without a filled frame (ink-apps doc-2, "Ikona launchera").

Two checks run on the vector drawable that <monochrome> points to:
  1. no path has a light fill (colour is ignored in this layer, so a white fill paints solid);
  2. the drawable is rendered with headless Chrome (CHROME=/path/to/chrome to override) as alpha only, and the
     covered area of the 108 x 108 dp canvas must stay between MIN_COVERAGE and MAX_COVERAGE. A solid shape
     covers far more than a line mark. This step is skipped, with a note, when Chrome is not found.
A missing <monochrome> layer is not an error: themed icons then show the normal icon.
Standard library only (it reuses read_png and find_chrome from store_icon.py).
"""
import re
import subprocess
import sys
import tempfile
import xml.etree.ElementTree as ET
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import store_icon  # noqa: E402

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "app" / "src" / "main" / "res"
ADAPTIVE = RES / "mipmap-anydpi" / "ic_launcher.xml"
ANDROID = "{http://schemas.android.com/apk/res/android}"
PX = 4  # render scale: 108 dp -> 432 px
MIN_COVERAGE = 0.004  # a mark that covers less than this is blank or too thin to see
MAX_COVERAGE = 0.20  # a solid frame covers about 0.4; line marks cover well below 0.1


def attr(node, name, default=None):
    return node.get(ANDROID + name, default)


def parse_colour(value):
    """Returns (red, green, blue, alpha 0..1) for #RGB, #RRGGBB and #AARRGGBB; None for anything else."""
    if not value or not value.startswith("#"):
        return None
    h = value[1:]
    if len(h) == 3:
        h = "".join(c * 2 for c in h)
    if len(h) == 6:
        h = "FF" + h
    if len(h) != 8:
        return None
    a, r, g, b = (int(h[i:i + 2], 16) for i in (0, 2, 4, 6))
    return r, g, b, a / 255


def monochrome_drawable():
    """Returns the vector file the <monochrome> layer points to, None when there is no such layer."""
    if not ADAPTIVE.exists():
        sys.exit(f"{ADAPTIVE.relative_to(ROOT)} is missing")
    layer = ET.parse(ADAPTIVE).getroot().find("monochrome")
    if layer is None:
        return None
    ref = attr(layer, "drawable", "")
    match = re.fullmatch(r"@drawable/([\w.]+)", ref)
    if not match:
        sys.exit(f"<monochrome> must point to @drawable/<name> (a vector drawable), found {ref!r}")
    for folder in sorted(RES.glob("drawable*")):
        path = folder / (match.group(1) + ".xml")
        if path.exists():
            return path
    sys.exit(f"drawable {match.group(1)} (the <monochrome> layer) not found in res/drawable*")


def light_fills(root):
    """Paths whose fill is not dark: only alpha counts in this layer, so such a fill paints solid."""
    found = []
    for path in root.iter("path"):
        colour = parse_colour(attr(path, "fillColor"))
        if colour and colour[3] > 0 and (0.299 * colour[0] + 0.587 * colour[1] + 0.114 * colour[2]) >= 128:
            found.append(attr(path, "fillColor"))
    return found


def to_svg(root):
    """Vector drawable -> SVG that keeps only the alpha: every fill and stroke becomes black with its opacity."""
    width, height = float(attr(root, "viewportWidth")), float(attr(root, "viewportHeight"))
    parts = [f'<svg xmlns="http://www.w3.org/2000/svg" width="{round(width * PX)}" height="{round(height * PX)}" '
             f'viewBox="0 0 {width:g} {height:g}">']

    def paint(node, name):
        colour = parse_colour(attr(node, name + "Color"))
        if not colour or colour[3] == 0:
            return "none", 0
        return "#000", colour[3] * float(attr(node, name + "Alpha", 1))

    def walk(node):
        for child in node:
            if child.tag == "group":
                px, py = float(attr(child, "pivotX", 0)), float(attr(child, "pivotY", 0))
                transform = (f'translate({float(attr(child, "translateX", 0)) + px:g} '
                             f'{float(attr(child, "translateY", 0)) + py:g}) rotate({float(attr(child, "rotation", 0)):g}) '
                             f'scale({float(attr(child, "scaleX", 1)):g} {float(attr(child, "scaleY", 1)):g}) '
                             f'translate({-px:g} {-py:g})')
                parts.append(f'<g transform="{transform}">')
                walk(child)
                parts.append("</g>")
            elif child.tag == "path":
                fill, fill_opacity = paint(child, "fill")
                stroke, stroke_opacity = paint(child, "stroke")
                rule = "evenodd" if attr(child, "fillType") == "evenOdd" else "nonzero"
                parts.append(
                    f'<path d="{attr(child, "pathData")}" fill="{fill}" fill-opacity="{fill_opacity:g}" '
                    f'fill-rule="{rule}" stroke="{stroke}" stroke-opacity="{stroke_opacity:g}" '
                    f'stroke-width="{attr(child, "strokeWidth", 0)}" '
                    f'stroke-linecap="{attr(child, "strokeLineCap", "butt")}" '
                    f'stroke-linejoin="{attr(child, "strokeLineJoin", "miter")}" '
                    f'stroke-miterlimit="{attr(child, "strokeMiterLimit", 4)}"/>')

    walk(root)
    parts.append("</svg>")
    return "".join(parts)


def coverage(root):
    """Share of the canvas covered by the layer's alpha, from a Chrome render; None when Chrome is missing."""
    try:
        chrome = store_icon.find_chrome()
    except SystemExit:
        return None
    size = round(float(attr(root, "viewportWidth")) * PX)
    with tempfile.TemporaryDirectory() as tmp:
        svg, shot = Path(tmp) / "mono.svg", Path(tmp) / "mono.png"
        svg.write_text(to_svg(root))
        subprocess.run([chrome, "--headless=new", "--disable-gpu", "--hide-scrollbars",
                        "--force-device-scale-factor=1", f"--window-size={size},{size}",
                        "--default-background-color=FFFFFFFF", f"--user-data-dir={tmp}/profile",
                        f"--screenshot={shot}", svg.as_uri()], check=True, capture_output=True)
        width, height, _, _, rows = store_icon.read_png(shot)
    if rows is None or (width, height) != (size, size):
        sys.exit(f"Chrome returned a {width} x {height} screenshot, expected {size} x {size}")
    return sum((255 - g) / 255 for row in rows for g in row) / (width * height)


def check():
    path = monochrome_drawable()
    if path is None:
        return None, [], "no <monochrome> layer (themed icons show the normal icon)"
    root = ET.parse(path).getroot()
    name = path.relative_to(ROOT)
    problems = []
    fills = light_fills(root)
    if fills:
        problems.append(f"{name} has a light fill ({', '.join(sorted(set(fills)))}): in the monochrome layer only alpha "
                        "counts, so the fill paints solid. Draw the mark alone, without a filled frame")
    share = coverage(root)
    if share is not None:
        if share > MAX_COVERAGE:
            problems.append(f"{name} covers {share:.0%} of the canvas (limit {MAX_COVERAGE:.0%}): themed icons would "
                            "show a solid shape instead of the mark")
        elif share < MIN_COVERAGE:
            problems.append(f"{name} covers only {share:.1%} of the canvas: the mark is blank or too thin")
    return share, problems, str(name)


def main():
    if len(sys.argv) > 1 and sys.argv[1] != "check":
        sys.exit(__doc__)
    share, problems, what = check()
    if problems:
        sys.exit("launcher icon: " + "; ".join(problems))
    if share is None:
        print(f"launcher icon: {what}" if what.startswith("no ") else
              f"launcher icon: {what} OK (no light fill; coverage skipped, Chrome not found)")
    else:
        print(f"launcher icon: {what} OK (alpha covers {share:.1%} of the canvas)")


if __name__ == "__main__":
    main()
