#!/usr/bin/env python3
"""Update without data loss, on the separate .test app (the journal in .debug is never touched).

    python3 scripts/upgrade_test.py <base-ref>     (explicit reachable baseline commit in this repository)

Builds the base version in a temporary git worktree, installs it as .test, writes a journal and settings into it
(active, archived, without icon, with a retired icon; an unknown setting value), then installs the current tree over it
(adb install -r) and checks that every habit, entry and setting is still there and the app starts. Prints PASS or FAIL.
"""
import shutil, sqlite3, subprocess, sys, tempfile, time
import xml.etree.ElementTree as ET
from pathlib import Path
sys.path.insert(0, str(Path(__file__).parent))
from uitest import APP, adb, _put, kill, start, wake, find

ROOT = Path(__file__).resolve().parent.parent
if len(sys.argv) != 2:
    raise SystemExit("Usage: python3 scripts/upgrade_test.py <base-ref>; only synthetic .test data is used")
BASE = sys.argv[1]
APK_DIR = "app/build/outputs/apk/debug"  # unfurling-kompakt-<version>-debug.apk; older commits build app-debug.apk


def run(*cmd, cwd=ROOT):
    subprocess.run(cmd, cwd=cwd, check=True, capture_output=True)


def build(tree: Path) -> Path:
    run("./gradlew", "-q", ":app:assembleDebug", "-PtestInstall", cwd=tree)
    out = Path(tempfile.mkdtemp()) / "app.apk"
    shutil.copy(next((tree / APK_DIR).glob("*.apk")), out)
    return out


def journal(db_file: Path):
    db = sqlite3.connect(db_file)
    rows = (db.execute("PRAGMA user_version").fetchone(),
            db.execute("SELECT id, name, icon, position, archived, created_at, updated_at, position_updated_at FROM habit ORDER BY id").fetchall(),
            db.execute("SELECT habit_id, date, done, updated_at FROM entry ORDER BY habit_id, date").fetchall())
    clocks = db.execute("SELECT collection, last_edit, base_edit FROM clock ORDER BY collection").fetchall() if rows[0][0] >= 3 else None
    db.close()
    return (*rows, clocks)


def pull(name: str) -> Path:
    out = Path(tempfile.mkdtemp()) / name.split("/")[-1]
    out.write_bytes(adb("exec-out", "run-as", APP, "cat", name, raw=True))
    return out


def fail(message):
    print("FAIL:", message)
    adb("uninstall", APP)
    sys.exit(1)


work = Path(tempfile.mkdtemp())
base_tree = work / "base"
run("git", "worktree", "add", "--detach", str(base_tree), BASE)
try:
    # SDK/JDK come from the environment; never copy signing credentials into a test worktree.
    base_apk, new_apk = build(base_tree), build(ROOT)
finally:
    run("git", "worktree", "remove", "--force", str(base_tree))

adb("uninstall", APP)
if "Success" not in adb("install", str(base_apk)): fail("the base version did not install")
wake(); start(); kill()  # creates the database of the base version

db_file = pull("databases/habits.db")
db = sqlite3.connect(db_file)
db.execute("DELETE FROM entry"); db.execute("DELETE FROM habit")
habits = [("a1", "Odpoczynek", "crozier", 0, 0), ("a2", "Rozciąganie", "frond", 1, 0), ("a3", "Woda", "leaf-droplet", 2, 0),
          ("a4", "Czytanie", None, 3, 0), ("a5", "Spacer", "walk", 4, 1)]
for key, name, icon, position, archived in habits:
    db.execute("INSERT INTO habit (id, name, icon, position, archived, created_at, updated_at, position_updated_at) "
               "VALUES (?,?,?,?,?,1700000000000,1700000000001,1700000000002)", (key, name, icon, position, archived))
    for day in range(1, 29, 1 + position):
        db.execute("INSERT INTO entry VALUES (?,?,1,1700000000003)", (key, f"2026-10-{day:02d}"))
db.commit(); db.close()
_put(db_file, "databases/habits.db")
settings = ("<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map>\n"
            '    <string name="language">pl</string>\n    <string name="view">Week</string>\n'
            '    <boolean name="dark" value="true" />\n    <boolean name="vibration" value="false" />\n'
            '    <string name="style_layout">Sheet</string>\n    <string name="style_scale">M</string>\n'
            '    <string name="style_mark">FromTheFuture</string>\n</map>\n')
prefs_file = work / "settings.xml"; prefs_file.write_text(settings)
_put(prefs_file, "shared_prefs/settings.xml")
start(); kill()
before = journal(pull("databases/habits.db"))
if len(before[1]) != len(habits) or not before[2]: fail(f"the base version did not keep the test journal: {before[1]}")

if "Success" not in adb("install", "-r", str(new_apk)): fail("the update did not install over the base version")
wake(); start(); time.sleep(2)
if not adb("shell", "pidof", APP).strip(): fail("the updated app is not running")
if not find("Odpoczynek") or not find("Woda"): fail("the journal does not show the habits after the update")
kill()
after = journal(pull("databases/habits.db"))
if before[1:3] != after[1:3]: fail("habits or entries changed in the update")
if before[3] is None:
    expected = max([0] + [max(h[6], h[7]) for h in before[1]] + [e[3] for e in before[2]])
    if after[3] != [("habits", expected, 0), ("settings", 0, 0)]: fail(f"wrong initial clocks: {after[3]}")
elif before[3] != after[3]: fail("clocks changed in the update")
if after[0] < before[0]: fail(f"the database version went down: {before[0]} -> {after[0]}")
def preference_values(xml):
    return {node.attrib["name"]: (node.tag, node.get("value", node.text)) for node in ET.fromstring(xml)}


# SharedPreferences may reorder XML and add the first-use state on launch.
expected_preferences = preference_values(settings)
actual_preferences = preference_values(pull("shared_prefs/settings.xml").read_text())
if any(actual_preferences.get(key) != value for key, value in expected_preferences.items()):
    fail("stored settings changed in the update")
canonical = sqlite3.connect(pull("databases/habits.db"))
if after[0][0] >= 4:
    look = dict(canonical.execute("SELECT key,value FROM appearance WHERE key != '__initialized'").fetchall())
    if look != {"layout": "Sheet", "scale": "M", "mark": "FromTheFuture"}: fail(f"canonical appearance migration failed: {look}")
canonical.close()
adb("uninstall", APP)
print(f"PASS: {BASE} -> current tree; {len(after[1])} habits, {len(after[2])} entries and settings kept, database version {after[0][0]}")
