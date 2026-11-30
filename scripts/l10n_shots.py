#!/usr/bin/env python3
"""Focused localization captures using the established reference-app preferences/UI-dump method.

--plan validates resources without ADB. Capture is opt-in, .test only, and resets synthetic data.
It supplements the full product/RC scenario matrix; it is not linguistic or optical acceptance.
"""
import argparse
import json
import os
import subprocess
import tempfile
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
APP = 'dev.dkarski.unfurling.test'
ROUTES = {
    'journal': [],
    'menu': ['menu_title'],
    'manage': ['menu_title', 'manage_title'],
    'settings': ['menu_title', 'settings_title'],
    'appearance': ['menu_title', 'settings_title', 'appearance_title'],
    'language': ['menu_title', 'settings_title', 'settings_language'],
    'data': ['menu_title', 'settings_title', 'data_title'],
    'about': ['menu_title', 'settings_title', 'settings_about'],
    'privacy': ['menu_title', 'settings_title', 'settings_about', 'about_privacy'],
    'terms': ['menu_title', 'settings_title', 'settings_about', 'about_terms'],
    'licenses': ['menu_title', 'settings_title', 'settings_about', 'about_licenses'],
}

def folder(tag):
    return {'en': 'values', 'he': 'values-iw', 'id': 'values-in', 'fil': 'values-b+fil',
            'zh-Hans': 'values-b+zh+Hans', 'zh-Hant': 'values-b+zh+Hant'}.get(tag, 'values-' + tag)

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('languages', nargs='*', default=['en', 'pl'])
    parser.add_argument('--plan', action='store_true')
    parser.add_argument('--serial', help='Explicit disposable test device/emulator serial')
    parser.add_argument('--out', type=Path, default=ROOT / 'screenshots/l10n')
    parser.add_argument('--reset-test-data', action='store_true')
    args = parser.parse_args()
    active = {x['tag'] for x in json.loads((ROOT / 'docs/i18n/languages.json').read_text()) if x.get('currentlyAvailable')}
    texts = {}
    for lang in args.languages:
        if lang not in active:
            parser.error(f'{lang}: not currently available; translations/CF require separate authorization')
        path = ROOT / 'app/src/main/res' / folder(lang) / 'strings.xml'
        texts[lang] = {s.get('name'): ''.join(s.itertext()).replace("\\'", "'").replace('\\"', '"') for s in ET.parse(path).getroot().iter('string')}
        missing = {key for route in ROUTES.values() for key in route} - texts[lang].keys()
        if missing:
            parser.error(f'{lang}: missing navigation keys {sorted(missing)}')
    if args.plan:
        print(json.dumps({'package': APP, 'languages': args.languages, 'routes': ROUTES, 'adbAccess': False}, indent=2))
        return
    if not args.serial or not args.reset_test_data:
        parser.error('Capture requires --serial and --reset-test-data; only synthetic .test data may be used')
    os.environ['ANDROID_SERIAL'] = args.serial
    import uitest as ui
    assert ui.APP == APP
    subprocess.run(['adb', '-s', args.serial, 'get-state'], check=True, capture_output=True)
    manifest = []
    for lang in args.languages:
        for name, route in ROUTES.items():
            subprocess.run(['adb', 'shell', 'pm', 'clear', APP], check=True, capture_output=True)
            # Clear/prepare only the disposable app, never change the system language or owner's app.
            with tempfile.TemporaryDirectory(prefix='unfurling-l10n-') as temp:
                prefs = Path(temp) / 'settings.xml'
                prefs.write_text(f'<?xml version="1.0" encoding="utf-8"?><map><string name="language">{lang}</string></map>')
                ui._put(prefs, 'shared_prefs/settings.xml')
            ui.wake(); ui.start()
            for key in route:
                ui.tap(texts[lang][key])
            output = args.out / lang / name
            output.parent.mkdir(parents=True, exist_ok=True)
            ui.shot(str(output))
            (output.with_suffix('.json')).write_text(json.dumps(ui.nodes(), ensure_ascii=False, indent=2) + '\n')
            manifest.append({'language': lang, 'screen': name, 'png': str(output.with_suffix('.png'))})
    (args.out / 'manifest.json').write_text(json.dumps(manifest, indent=2) + '\n')
    ui.kill()

if __name__ == '__main__':
    main()
