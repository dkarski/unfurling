#!/usr/bin/env python3
"""Check installed Ink Tools against the committed delivery manifest, offline."""
import hashlib
import json
from pathlib import Path
import re

root = Path(__file__).resolve().parent.parent
lock = json.loads((root / 'scripts/ink_tools.lock.json').read_text())
version = lock['version']
files = lock['files']
expected = {'scripts/store_shots.py', 'scripts/ink_tools/__init__.py', 'scripts/ink_tools/store_shots.py'}
if version != '0.1.1' and version != '0.1.0':
    expected.add('scripts/ink_tools/acceptance.py')
if not re.fullmatch(r'\d+\.\d+\.\d+(?:-[a-zA-Z0-9.-]+)?', version) or set(files) != expected:
    raise SystemExit('Invalid Ink Tools manifest')
for name in sorted(expected):
    path = root / name
    if path.is_symlink() or not path.is_file() or hashlib.sha256(path.read_bytes()).hexdigest() != files[name]:
        raise SystemExit(f'Ink Tools integrity failure: {name}')
print(f'Ink Tools {version}: {len(files)} files verified')
