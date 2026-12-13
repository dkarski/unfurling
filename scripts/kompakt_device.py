#!/usr/bin/env python3
"""Shared, non-destructive device readiness. Source: template scripts/kompakt_device.py.

No credentials, security settings, screen timeouts or background keep-alive are changed.
"""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import struct
import subprocess
import sys
import time


class DeviceError(RuntimeError):
    pass


def adb_path():
    explicit = os.environ.get('KOMPAKT_ADB')
    sdk = Path(os.environ.get('ANDROID_HOME', str(Path.home() / 'Library/Android/sdk'))) / 'platform-tools/adb'
    path = explicit or (str(sdk) if sdk.is_file() else shutil.which('adb'))
    if not path:
        raise DeviceError('adb not found; set KOMPAKT_ADB or ANDROID_HOME')
    return path


def connected_serials(output):
    return [line.split()[0] for line in output.splitlines()[1:] if len(line.split()) >= 2 and line.split()[1] == 'device']


def window_state(output):
    focus = re.search(r'mCurrentFocus=([^\n]+)', output)
    focus = focus.group(1).strip() if focus else ''
    locked = bool(re.search(r'isKeyguardShowing=true|mShowingLockscreen=true', output))
    blocked = locked or not focus or focus == 'null' or 'NotificationShade' in focus
    return {'focus': focus, 'keyguard': locked, 'blocked': blocked}


def png_size(raw):
    if not raw.startswith(b'\x89PNG\r\n\x1a\n') or len(raw) < 33 or raw[12:16] != b'IHDR' or not raw.endswith(b'\x00\x00\x00\x00IEND\xaeB\x60\x82'):
        raise DeviceError('screencap returned incomplete or invalid PNG')
    size = struct.unpack('>II', raw[16:24])
    if not all(size):
        raise DeviceError('screencap returned empty dimensions')
    return size


class Device:
    def __init__(self, serial=None):
        self.serial = serial or os.environ.get('ANDROID_SERIAL')
        self.adb = adb_path()

    def _invoke(self, args):
        try:
            return subprocess.run([self.adb, *args], capture_output=True, check=True, timeout=25).stdout
        except (subprocess.CalledProcessError, subprocess.TimeoutExpired) as exc:
            detail = getattr(exc, 'stderr', b'') or b''
            if isinstance(detail, bytes):
                detail = detail.decode(errors='replace')
            raise DeviceError(f'adb failed on {self.serial or "unselected device"}: {detail.strip() or exc}') from exc

    def select(self):
        if not self.serial:
            available = connected_serials(self._invoke(['devices']).decode())
            if len(available) != 1:
                raise DeviceError(f'Choose one device with ANDROID_SERIAL or --serial; connected: {available}')
            self.serial = available[0]
        if self._invoke(['-s', self.serial, 'get-state']).strip() != b'device':
            raise DeviceError(f'Device {self.serial} is not ready')
        return self.serial

    def run(self, *args, raw=False):
        if not self.serial:
            self.select()
        out = self._invoke(['-s', self.serial, *args])
        return out if raw else out.decode(errors='replace')

    def prepare(self):
        # Both layers, in order. Never follow collapse with speculative swipe/Back/Home.
        self.run('shell', 'input', 'keyevent', 'KEYCODE_WAKEUP')
        self.run('shell', 'wm', 'dismiss-keyguard')
        self.run('shell', 'cmd', 'statusbar', 'collapse')
        time.sleep(0.25)

    def ready(self, package=None, activity=None, screenshot=None, attempts=3, allowed_packages=()):
        self.select()
        if activity and (not package or not activity.startswith(package + '/')):
            raise DeviceError('--activity must be a full component belonging to --package')
        state = {}
        raw = b''
        for _ in range(attempts):
            self.prepare()
            if activity:
                self.run('shell', 'am', 'start', '-W', '-n', activity)
            state = window_state(self.run('shell', 'dumpsys', 'window'))
            raw = self.run('exec-out', 'screencap', '-p', raw=True)
            width, height = png_size(raw)
            # Recheck after capture: the device can lock between these operations.
            state = window_state(self.run('shell', 'dumpsys', 'window'))
            expected = not package or any(re.search(r'\b' + re.escape(name) + r'/', state['focus']) for name in (package, *allowed_packages))
            if not state['blocked'] and expected:
                if screenshot:
                    Path(screenshot).parent.mkdir(parents=True, exist_ok=True)
                    Path(screenshot).write_bytes(raw)
                return {'serial': self.serial, **state, 'width': width, 'height': height,
                        'screenshot_sha256': hashlib.sha256(raw).hexdigest(),
                        'scope': 'window focus and screenshot; inspect image or confirm a touch before claiming usable UI'}
            # A different app is not a lock to dismiss. Do not send it input.
            if not state['blocked'] and not expected:
                break
        if screenshot and raw:
            Path(screenshot).parent.mkdir(parents=True, exist_ok=True)
            Path(screenshot).write_bytes(raw)
        raise DeviceError(f'Device is not ready for {package or "interaction"}: {state}. No security settings changed; inspect evidence and continue independent work.')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--serial', '-s')
    parser.add_argument('--package')
    parser.add_argument('--activity', help='Explicitly authorized component package/activity to open')
    parser.add_argument('--screenshot', type=Path)
    parser.add_argument('--select', action='store_true', help='Resolve one connected serial without waking')
    args = parser.parse_args()
    try:
        device = Device(args.serial)
        if args.select:
            print(device.select())
        else:
            print(json.dumps(device.ready(args.package, args.activity, args.screenshot), ensure_ascii=False))
    except DeviceError as exc:
        print(str(exc), file=sys.stderr)
        return 1
    return 0


if __name__ == '__main__':
    sys.exit(main())
