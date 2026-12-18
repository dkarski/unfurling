#!/usr/bin/env python3
"""SAF process-recreation regression, .test and synthetic data only. Source scripts/env.sh first.

Start on Data > Export (where Save to file is visible), then run with --serial SERIAL and optional --out DIRECTORY.
Saves twice (the second time after killing the background app), compares the complete wire state except creation time,
and requires Data to become usable again. No camera, private .debug data or production signing key is used.
"""
import argparse
import json
import os
import re
import struct
import time
import zlib
from pathlib import Path

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument('--serial', required=True)
parser.add_argument('--out', type=Path, default=Path('screenshots/file-lifecycle'))
args = parser.parse_args()
os.environ['ANDROID_SERIAL'] = args.serial
import uitest as ui  # noqa: E402
# This authorized workflow deliberately opens Android's SAF picker.
ui.EXTERNAL_PACKAGES = ("com.android.documentsui", "com.google.android.documentsui")
from uitest import APP, adb, find, nodes, shot, tap, typ, wake  # noqa: E402

assert APP == 'dev.dkarski.unfurling.test'
args.out.mkdir(parents=True, exist_ok=True)


def ready():
    deadline = time.monotonic() + 35
    while time.monotonic() < deadline:
        for n in nodes():
            if n['t'] in ('Save to file', 'Zapisz do pliku') and n['e'] == 'true':
                return
        time.sleep(.25)
    raise AssertionError('Data did not become ready after the result; controls are still disabled')


def content(file):
    data = file.read_bytes()
    assert data[:3] == b'UF\x01' and data[7:9] == b'\x00\x01'
    body = data[9:]
    assert zlib.crc32(body) == struct.unpack('>I', data[3:7])[0]
    payload = zlib.decompress(body, -15)
    i = 1  # sender; the following varint is package creation time, not journal state
    while payload[i] & 0x80:
        i += 1
    return payload[i + 1:]


def save(name, recreate):
    ready()
    labels = [n['t'] for n in nodes()]
    tap('Zapisz do pliku' if 'Zapisz do pliku' in labels else 'Save to file')
    deadline = time.monotonic() + 35
    fields = []
    while time.monotonic() < deadline:
        fields = [n for n in nodes() if n['cls'] == 'android.widget.EditText']
        if fields:
            break
    assert fields, 'System save picker did not open'
    assert re.fullmatch(r'unfurling-\d{4}-\d{2}-\d{2}-\d{4}\.unfurling', fields[0]['t'])
    x1, y1, x2, y2 = fields[0]['b']
    adb('shell', 'input', 'tap', str((x1 + x2) // 2), str((y1 + y2) // 2))
    adb('shell', 'input', 'keyevent', '123', *['67'] * 80)
    typ(name)
    pid = adb('shell', 'pidof', APP).strip()
    if recreate:
        assert 'documentsui' in adb('shell', 'dumpsys', 'window').lower()
        adb('shell', 'am', 'kill', APP)  # background app only; never force-stop a pending picker result
        time.sleep(1)
        # pidof exits with 1 for an absent process, which the device helper reports as an error.
        processes = adb('shell', 'ps', '-A', '-o', 'NAME').splitlines()
        assert 'system_server' in processes and APP not in processes, 'Expected the test process to stop'
    labels = [n['t'] or n['d'] for n in nodes()]
    tap(next(label for label in ['SAVE', 'Save', 'ZAPISZ', 'Zapisz'] if label in labels))
    result = args.out / name
    deadline = time.monotonic() + 40
    while time.monotonic() < deadline:
        data = adb('exec-out', 'cat', '/sdcard/Download/' + name, raw=True)
        if data.startswith(b'UF'):
            result.write_bytes(data)
            break
        time.sleep(.25)
    else:
        raise AssertionError('Picker returned but the file was missing or empty')
    ready()  # the regression: a valid file alone does not prove the restored Data screen works
    result.write_bytes(adb('exec-out', 'cat', '/sdcard/Download/' + name, raw=True))
    new_pid = adb('shell', 'pidof', APP).strip()
    assert new_pid and (not recreate or new_pid != pid)
    shot(str(args.out / ('recreated' if recreate else 'baseline')))
    return result


wake()
stamp = str(time.time_ns())
baseline = save(f'unfurling-test-{stamp}-before.unfurling', False)
recreated = save(f'unfurling-test-{stamp}-recreated.unfurling', True)
assert content(baseline) == content(recreated), 'Journal/settings/clocks changed across recreation'
report = {'result': 'PASS', 'package': APP, 'processRecreated': True, 'dataScreenReady': True,
          'journalSettingsClocks': 'identical', 'baseline': baseline.name, 'recreated': recreated.name}
(args.out / 'result.json').write_text(json.dumps(report, indent=2) + '\n')
print(json.dumps(report))
