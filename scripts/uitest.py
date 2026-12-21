"""Helpers for short UI checks on the device, only in the separate .test app (build assembleDebug -PtestInstall, then install on one serial; docs/DEVICE.md).

    import sys; sys.path.insert(0, "scripts"); from uitest import *
    wake(); seed([("Odpoczynek", "crozier", 0.8), ("Rozciąganie", "frond", 0.6), ("Woda", "leaf-droplet", 0.7),
          ("Czytanie", None, 0.5), ("Spacer", "walk", 0.4)], archived=("Spacer",), polish=True)
    tap("Menu"); ok(find("Ustawienia"), "menu"); shot("menu"); sheet("out.png", "menu")

Elements are found by text or content description; "Odpoczynek, *" = starts with. Remove the app at the end: adb uninstall dev.dkarski.unfurling.test
"""
import datetime
import random
import re
import sqlite3
import subprocess
import tempfile
import time
import uuid
from pathlib import Path
from kompakt_device import Device

_device = Device()
EXTERNAL_PACKAGES = ()  # explicitly allowed only by a workflow that opens a system picker

APP = "dev.dkarski.unfurling.test"  # never .debug: that one holds a real journal


def adb(*args, raw=False):
    out = _device.run(*args, raw=True)
    return out if raw else out.decode(errors="replace")


def wake():
    _device.ready()


def start():
    adb("shell", "am", "start", "-W", "-n", APP + "/dev.dkarski.unfurling.MainActivity"); time.sleep(2)


def kill():
    adb("shell", "am", "force-stop", APP)


def nodes():
    _device.ready(package=APP, allowed_packages=EXTERNAL_PACKAGES)
    xml = ""
    for _ in range(4):
        adb("shell", "rm", "-f", "/sdcard/u.xml"); adb("shell", "uiautomator", "dump", "/sdcard/u.xml")
        xml = adb("shell", "cat", "/sdcard/u.xml")
        if "Swipe Up" in xml:
            wake()
        elif "<node" in xml:
            break
    result = []
    for node in re.findall(r"<node [^>]*>", xml):
        get = lambda key: (re.search(rf' {key}="([^"]*)"', node) or ["", ""])[1]
        result.append(dict(t=get("text"), d=get("content-desc"), c=get("checked"), e=get("enabled"), cls=get("class"), pkg=get("package"),
                           b=list(map(int, re.findall(r"\d+", get("bounds"))))))
    return result


def find(text):
    prefix = text[:-1] if text.endswith("*") else None
    for n in nodes():
        if text in (n["t"], n["d"]) or prefix and (n["t"].startswith(prefix) or n["d"].startswith(prefix)):
            return n


def _center(text):
    n = find(text)
    assert n, ("not found", text, [x["t"] or x["d"] for x in nodes() if x["t"] or x["d"]])
    x1, y1, x2, y2 = n["b"]
    return str((x1 + x2) // 2), str((y1 + y2) // 2)


def tap(text):
    adb("shell", "input", "tap", *_center(text)); time.sleep(0.9)


def hold(text):
    x, y = _center(text)
    adb("shell", "input", "swipe", x, y, x, y, "900"); time.sleep(1)


def back():
    adb("shell", "input", "keyevent", "4"); time.sleep(0.9)


def typ(text):
    adb("shell", "input", "text", text.replace(" ", "%s")); time.sleep(0.9)


def title():
    return [n["t"] for n in nodes() if n["t"] and n["b"][1] < 150 and n["pkg"] == APP]


def keyboard():
    return "mInputShown=true" in adb("shell", "dumpsys", "input_method")


def ok(condition, message):
    print("PASS" if condition else "FAIL", message)


def shot(name):
    Path(name + ".png").write_bytes(adb("exec-out", "screencap", "-p", raw=True))


def sheet(out, *names, columns=5):
    from PIL import Image
    image = Image.new("L", (columns * 330, -(-len(names) // columns) * 550), 128)
    for i, name in enumerate(names):
        image.paste(Image.open(name + ".png").convert("L").resize((324, 540)), (i % columns * 330, i // columns * 550))
    image.save(out)


def _put(local, remote):
    adb("push", str(local), "/data/local/tmp/x"); adb("shell", "chmod", "644", "/data/local/tmp/x")
    adb("shell", f"run-as {APP} sh -c 'mkdir -p shared_prefs databases; cat /data/local/tmp/x > {remote}; rm -f databases/habits.db-journal'")
    adb("shell", "rm", "/data/local/tmp/x")


def reset(language=None, vibration=None):
    """Clears the .test app and writes its settings (data/SettingsStore.kt): language tag, vibration."""
    adb("shell", "pm", "clear", APP)
    entries = []
    if language is not None:
        entries.append(f'    <string name="language">{language}</string>')
    if vibration is not None:
        entries.append(f'    <boolean name="vibration" value="{str(vibration).lower()}" />')
    if entries:
        with tempfile.TemporaryDirectory() as tmp:
            prefs = Path(tmp) / "settings.xml"
            prefs.write_text("<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map>\n" + "\n".join(entries) + "\n</map>\n")
            _put(prefs, "shared_prefs/settings.xml")


def seed(habits, archived=(), polish=False, days=60):
    """Replaces the test journal: (name, icon key or None, share of days done)."""
    start(); kill()  # creates the database of the current version
    tmp = Path(tempfile.mkdtemp())
    if polish:
        (tmp / "s.xml").write_text("<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map>\n    <string name=\"language\">pl</string>\n</map>\n")
        _put(tmp / "s.xml", "shared_prefs/settings.xml")
    (tmp / "h.db").write_bytes(adb("exec-out", "run-as", APP, "cat", "databases/habits.db", raw=True))
    db = sqlite3.connect(tmp / "h.db"); db.execute("DELETE FROM entry"); db.execute("DELETE FROM habit"); random.seed(4)
    for i, (name, icon, share) in enumerate(habits):
        key = str(uuid.uuid4())
        db.execute("INSERT INTO habit (id, name, icon, position, archived, created_at, updated_at, position_updated_at) VALUES (?,?,?,?,?,1,1,1)",
                   (key, name, icon, i, int(name in archived)))
        for d in range(days):
            if random.random() < share:
                db.execute("INSERT INTO entry VALUES (?,?,1,1)", (key, (datetime.date.today() - datetime.timedelta(d)).isoformat()))
    if db.execute("PRAGMA user_version").fetchone()[0] >= 3:
        db.execute("UPDATE clock SET last_edit = CASE collection WHEN 'habits' THEN 1 ELSE 0 END, base_edit = 0")
        db.execute("DELETE FROM last_import")
    if db.execute("PRAGMA user_version").fetchone()[0] >= 4:
        db.execute("DELETE FROM appearance")
    db.commit(); db.close()
    _put(tmp / "h.db", "databases/habits.db"); start(); time.sleep(1)
