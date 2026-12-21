#!/usr/bin/env python3
"""Store screenshots (PNG 480x800, demo status bar, fixed clock 10:00 AM) from the separate .test app.

    python3 scripts/store_shots.py --serial SERIAL                 # all shots to screenshots/store/
    python3 scripts/store_shots.py --serial SERIAL --only 01 03    # some shots, by number prefix
    python3 scripts/store_shots.py --serial SERIAL --out store/screenshots   # write into the repo
    python3 scripts/store_shots.py --compare store/screenshots     # pixel diff of --out against a folder
    python3 scripts/store_shots.py --plan                          # list the shots, no device

Adapted from the template to accept explicit application dependencies. The app's own part is scripts/store_shots_config.py
(APP and SHOTS). The state of a screen is set only in the .test app, as in uitest.py: reset() writes settings and
data with run-as, steps tap through the UI. Nothing is added to the production app. The default output is outside
store/, so a run never overwrites the published files; compare first, then commit only what changed.
"""
import argparse
import os
import subprocess
import sys
import time
from contextlib import contextmanager
from pathlib import Path

SIZE = (480, 800)
DEMO = 'com.android.systemui.demo'
STAY_ON = 'stay_on_while_plugged_in'


def demo(ui, *commands):
    for command in commands:
        ui.adb('shell', 'am', 'broadcast', '-a', DEMO, '-e', 'command', *command)


def demo_on(ui):
    ui.adb('shell', 'settings', 'put', 'global', 'sysui_demo_allowed', '1')
    demo(ui, ['enter'])
    demo(ui, ['clock', '-e', 'hhmm', '1000'])
    demo(ui, ['battery', '-e', 'level', '100', '-e', 'plugged', 'false'])
    demo(ui, ['network', '-e', 'wifi', 'hide'], ['network', '-e', 'mobile', 'hide'])
    demo(ui, ['notifications', '-e', 'visible', 'false'])
    time.sleep(1)


def read_setting(ui, key):
    return ui.adb('shell', 'settings', 'get', 'global', key).strip()


def restore_setting(ui, key, value):
    """Puts back a global setting read by read_setting(). A setting that did not exist is deleted again."""
    if value in ('', 'null'):
        ui.adb('shell', 'settings', 'delete', 'global', key)
    else:
        ui.adb('shell', 'settings', 'put', 'global', key, value)


def set_clock_from_host(ui):
    ui.adb('shell', 'cmd', 'alarm', 'set-time', str(int(time.time() * 1000)))


def freeze_time(ui, when):
    """Sets the device clock to [when] ('YYYY-MM-DD HH:MM') so the date and AM/PM are the same on every run (the demo
    clock keeps AM/PM from the real time). Returns what restore_time() needs. Uses only adb: cmd alarm set-time."""
    import datetime
    offset = ui.adb('shell', 'date', '+%z').strip()
    zone = datetime.timezone(datetime.timedelta(hours=int(offset[:3]), minutes=int(offset[0] + offset[3:5])))
    target = datetime.datetime.strptime(when, '%Y-%m-%d %H:%M').replace(tzinfo=zone)
    auto = ui.adb('shell', 'settings', 'get', 'global', 'auto_time').strip()
    started = time.monotonic()
    ui.adb('shell', 'settings', 'put', 'global', 'auto_time', '0')
    ui.adb('shell', 'cmd', 'alarm', 'set-time', str(int(target.timestamp() * 1000)))
    return auto, started


def restore_time(ui, state):
    """Puts the clock back from the host clock and restores the automatic time setting."""
    auto, _ = state
    run_all([('device clock', lambda: set_clock_from_host(ui)),
             ('auto_time', lambda: restore_setting(ui, 'auto_time', auto))])


def demo_off(ui):
    demo(ui, ['exit'])


def run_all(actions):
    """Runs every (name, action) even when an earlier one fails, then raises the first failure.

    Each failure is printed, so none is lost. Ctrl-C during one action does not skip the others."""
    first = None
    for name, action in actions:
        try:
            action()
        except BaseException as error:
            print(f'cleanup failed: {name}: {error!r}', file=sys.stderr)
            first = first or error
    if first:
        raise first


@contextmanager
def restoring_device(ui):
    """Yields a list for cleanup actions and runs them in reverse order, however the block ends.

    Add an action BEFORE the command it undoes: a command can change the device and still fail.
    An error from the block is kept; a cleanup error is raised only when the block succeeded."""
    undo = []
    try:
        yield undo
    except BaseException:
        try:
            run_all(reversed(undo))
        except BaseException:
            pass  # already printed; the error of the block matters more
        raise
    run_all(reversed(undo))


def diff(a, b):
    """(different pixels, bounding box or None) of two PNG files; a size change counts as everything."""
    from PIL import Image, ImageChops
    one, two = Image.open(a).convert('RGBA'), Image.open(b).convert('RGBA')
    if one.size != two.size:
        return one.size[0] * one.size[1], (0, 0, *one.size)
    # getbbox() of an RGBA image looks at alpha only, so every channel is compared as its own band
    boxes, count = [], 0
    mask = None
    for x, y in zip(one.split(), two.split()):
        band = ImageChops.difference(x, y).point(lambda v: 255 if v else 0)
        mask = band if mask is None else ImageChops.lighter(mask, band)
    box = mask.getbbox()
    if box is None:
        return 0, None
    return mask.histogram()[255], box


def compare(out, reference):
    shots = sorted(p for p in out.glob('*.png'))
    different = 0
    for shot in shots:
        ref = reference / shot.name
        if not ref.exists():
            print(f'NEW   {shot.name}')
            different += 1
            continue
        pixels, box = diff(shot, ref)
        different += bool(pixels)
        print(f'{"SAME " if not pixels else "DIFF "} {shot.name}' + (f': {pixels} px, box {box}' if pixels else ''))
    for ref in sorted(reference.glob('*.png')):
        if not (out / ref.name).exists():
            print(f'GONE  {ref.name} (not in output)')
    return different


def main(root, config, load_ui):
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument('--serial', help='Explicit test device serial (adb devices)')
    parser.add_argument('--out', type=Path, default=root / 'screenshots/store')
    parser.add_argument('--only', nargs='*', help='Number prefixes of the shots to take, e.g. 01 03')
    parser.add_argument('--restore-time', action='store_true', help='Put the device clock back after an interrupted run')
    parser.add_argument('--plan', action='store_true')
    parser.add_argument('--compare', type=Path, metavar='DIR', help='Compare --out with DIR instead of taking shots')
    args = parser.parse_args()
    shots = [s for s in config.SHOTS if not args.only or s['name'][:2] in args.only]
    if args.compare:
        sys.exit(1 if compare(args.out, args.compare) else 0)
    if args.plan:
        print(config.APP)
        for s in shots:
            print(s['name'], s.get('reset', {}))
        return
    if not args.serial:
        parser.error('--serial is required; only the .test app and its data are used')
    os.environ['ANDROID_SERIAL'] = args.serial
    ui = load_ui()
    if ui.APP != config.APP or not ui.APP.endswith('.test'):
        parser.error('only the configured .test app is used')
    subprocess.run(['adb', '-s', args.serial, 'get-state'], check=True, capture_output=True)
    if 'package:' not in ui.adb('shell', 'pm', 'path', ui.APP):
        sys.exit(f'{ui.APP} is not installed: ./gradlew :app:installDebug -PtestInstall')
    if args.restore_time:
        restore_time(ui, ('1', 0))
        return
    from PIL import Image
    args.out.mkdir(parents=True, exist_ok=True)
    ui.wake()
    when = getattr(config, 'TIME', '2026-11-30 10:00')
    # Everything that will change is read before the first change.
    stay, auto, allowed = (read_setting(ui, key) for key in (STAY_ON, 'auto_time', 'sysui_demo_allowed'))
    with restoring_device(ui) as undo:  # undone from the last entry to the first
        undo.append(('stop the app', ui.kill))
        undo.append((STAY_ON, lambda: restore_setting(ui, STAY_ON, stay)))
        ui.adb('shell', 'settings', 'put', 'global', STAY_ON, '7')  # the panel must not sleep mid-run
        undo.append(('auto_time', lambda: restore_setting(ui, 'auto_time', auto)))
        undo.append(('device clock', lambda: set_clock_from_host(ui)))
        freeze_time(ui, when)
        undo.append(('sysui_demo_allowed', lambda: restore_setting(ui, 'sysui_demo_allowed', allowed)))
        undo.append(('demo mode', lambda: demo_off(ui)))
        demo_on(ui)
        for s in shots:
            ui.reset(**s.get('reset', {}))
            if 'prepare' in s:
                s['prepare'](ui)
            ui.wake()
            ui.start()
            for step in s.get('steps', []):
                step(ui)
            ui.shot(str(args.out / s['name']))
            size = Image.open(args.out / (s['name'] + '.png')).size
            if size != SIZE:
                raise ValueError(f"{s['name']}: expected {SIZE}, got {size}")
            print('shot', s['name'])
