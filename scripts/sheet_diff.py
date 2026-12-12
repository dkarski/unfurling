#!/usr/bin/env python3
"""Compares printed sheets with the reference: the same case from two sources (TASK-35).

The reference is the WEB desktop printout (tests-e2e/print-reference in the WEB repo, scripts/print-reference.mjs);
the test is the PDF from APK (scripts/sheet_dump.sh) or from the mobile WEB. Both are rendered with pdftoppm and the
ink of each page is laid over the other with a tolerance of a few pixels, so a fraction of a point or another font
hinting is not a difference, but a moved or missing field is.

Usage: scripts/sheet_diff.py REF_DIR TEST_DIR [--out DIR] [--min 0.90] [--dpi 100] [--tol 3] [case ...]
Per case: pages (count and size must be equal), "ref covered" (how much of the reference ink the test has: missing
things) and "test covered" (how much of the test ink the reference has: extra things). PASS when both are >= --min.
Writes DIR/<case>-<page>.png: reference | test | difference (red = only reference, blue = only test).
Exit code 1 when any case fails. Standard library, Pillow and poppler (pdftoppm, pdfinfo) only.
"""
import argparse
import re
import subprocess
import sys
import tempfile
from pathlib import Path

from PIL import Image, ImageChops, ImageFilter


def pages(pdf: Path, dpi: int, work: Path) -> list[Image.Image]:
    prefix = work / pdf.stem
    subprocess.run(["pdftoppm", "-r", str(dpi), "-gray", "-png", str(pdf), str(prefix)], check=True)
    files = sorted(work.glob(pdf.stem + "-*.png"), key=lambda p: int(re.search(r"-(\d+)\.png$", p.name).group(1)))
    return [Image.open(f).convert("L") for f in files]


def size_pt(pdf: Path) -> tuple[float, float]:
    info = subprocess.run(["pdfinfo", str(pdf)], capture_output=True, text=True, check=True).stdout
    w, h = re.search(r"Page size:\s*([\d.]+) x ([\d.]+)", info).groups()
    return float(w), float(h)


def same_size(a: tuple[float, float], b: tuple[float, float]) -> bool:
    """Chromium writes A4 as 594.96 x 841.92 pt, Android as 595 x 842: the same paper."""
    return abs(a[0] - b[0]) <= 1.5 and abs(a[1] - b[1]) <= 1.5


def fit(image: Image.Image, size: tuple[int, int]) -> Image.Image:
    """The image on a white page of the given size (a pixel of rounding at the edge is not a difference)."""
    page = Image.new("L", size, 255)
    page.paste(image, (0, 0))
    return page


def ink(image: Image.Image) -> Image.Image:
    return image.point(lambda v: 255 if v < 170 else 0)


def covered(a: Image.Image, b: Image.Image, tol: int) -> float:
    """Share of the ink of a that lies within tol pixels of ink of b."""
    total = a.histogram()[255]
    if total == 0:
        return 1.0
    near = b.filter(ImageFilter.MaxFilter(2 * tol + 1))
    return ImageChops.multiply(a, near).histogram()[255] / total


def compare(ref: Path, test: Path, dpi: int, tol: int, out: Path | None) -> dict:
    with tempfile.TemporaryDirectory() as tmp:
        work = Path(tmp)
        (work / "r").mkdir(), (work / "t").mkdir()
        rp, tp = pages(ref, dpi, work / "r"), pages(test, dpi, work / "t")
        result = {"pages": (len(rp), len(tp)), "size": (size_pt(ref), size_pt(test)), "ref": 1.0, "test": 1.0}
        if len(rp) != len(tp):
            result["ref"] = result["test"] = 0.0
            return result
        for n, (a, b) in enumerate(zip(rp, tp), 1):
            if not same_size(result["size"][0], result["size"][1]):
                result["ref"] = result["test"] = 0.0
                return result
            b = fit(b, a.size)
            ia, ib = ink(a), ink(b)
            result["ref"] = min(result["ref"], covered(ia, ib, tol))
            result["test"] = min(result["test"], covered(ib, ia, tol))
            if out:
                out.mkdir(parents=True, exist_ok=True)
                only_a = ImageChops.subtract(ia, ib.filter(ImageFilter.MaxFilter(2 * tol + 1)))
                only_b = ImageChops.subtract(ib, ia.filter(ImageFilter.MaxFilter(2 * tol + 1)))
                diff = Image.merge("RGB", (ImageChops.invert(only_b), ImageChops.invert(ImageChops.lighter(only_a, only_b)), ImageChops.invert(only_a)))
                # Both inks in grey underneath, so the difference is readable in place.
                base = ImageChops.invert(ImageChops.lighter(ia, ib)).point(lambda v: 255 - (255 - v) // 3).convert("RGB")
                diff = ImageChops.multiply(base, diff)
                sheet = Image.new("RGB", (a.width * 3 + 20, a.height), "white")
                sheet.paste(a.convert("RGB"), (0, 0)); sheet.paste(b.convert("RGB"), (a.width + 10, 0)); sheet.paste(diff, (2 * a.width + 20, 0))
                sheet.save(out / f"{test.stem}-{n}.png")
        return result


def main() -> int:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("ref"); ap.add_argument("test")
    ap.add_argument("--out"); ap.add_argument("--min", type=float, default=0.90)
    ap.add_argument("--dpi", type=int, default=100); ap.add_argument("--tol", type=int, default=3)
    ap.add_argument("cases", nargs="*")
    a = ap.parse_args()
    ref, test = Path(a.ref), Path(a.test)
    names = a.cases or sorted(p.stem for p in ref.glob("*.pdf"))
    failed = 0
    print(f"{'case':<20} {'pages':<7} {'size':<8} {'ref covered':>11} {'test covered':>12}  result")
    for name in names:
        r, t = ref / f"{name}.pdf", test / f"{name}.pdf"
        if not t.exists():
            print(f"{name:<20} missing in {test}"); failed += 1; continue
        res = compare(r, t, a.dpi, a.tol, Path(a.out) if a.out else None)
        same_pages = res["pages"][0] == res["pages"][1]
        same_size_ = same_size(res["size"][0], res["size"][1])
        ok = same_pages and same_size_ and res["ref"] >= a.min and res["test"] >= a.min
        failed += not ok
        print(f"{name:<20} {res['pages'][0]}/{res['pages'][1]:<5} {'=' if same_size_ else '!='}{'':<6} {res['ref']:>10.1%} {res['test']:>12.1%}  {'PASS' if ok else 'FAIL'}")
    print(f"{len(names) - failed}/{len(names)} cases match (min {a.min:.0%}, tolerance {a.tol} px at {a.dpi} dpi)")
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())
