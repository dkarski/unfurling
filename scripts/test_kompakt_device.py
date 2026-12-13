"""Host-side regression tests: both lock layers, wrong app/device and invalid evidence."""
import struct
import unittest
from unittest.mock import patch
from kompakt_device import Device, DeviceError, connected_serials, window_state

PNG = b'\x89PNG\r\n\x1a\n'+b'\x00\x00\x00\x0dIHDR'+struct.pack('>II',480,800)+b'\x00'*5+b'\x00\x00\x00\x00IEND\xaeB\x60\x82'
APP = 'dev.example.app.test'
OPEN = f'mCurrentFocus=Window{{abc u0 {APP}/dev.example.MainActivity}}\nisKeyguardShowing=false'
LOCK = 'mCurrentFocus=Window{abc u0 NotificationShade}\nisKeyguardShowing=true'


class FakeDevice(Device):
    def __init__(self, locked=True, wrong=False, secure=False, png=PNG):
        self.serial='test-serial'; self.calls=[]; self.keyguard=locked;self.panel=locked
        self.wrong=wrong; self.secure=secure; self.png=png
    def select(self):return self.serial
    def run(self,*args,raw=False):
        self.calls.append(args)
        if args==('shell','wm','dismiss-keyguard') and not self.secure:self.keyguard=False
        if args==('shell','cmd','statusbar','collapse'):self.panel=False
        if args==('shell','dumpsys','window'):
            if self.keyguard or self.panel:return LOCK
            return OPEN.replace(APP,'dev.other.app') if self.wrong else OPEN
        if args==('exec-out','screencap','-p'):return self.png
        return ''


class ReadinessTest(unittest.TestCase):
    @patch('kompakt_device.time.sleep')
    def test_requires_both_layers_in_order(self,_):
        d=FakeDevice();result=d.ready(APP)
        self.assertFalse(result['blocked']);self.assertEqual((result['width'],result['height']),(480,800))
        self.assertEqual(d.calls[:3],[('shell','input','keyevent','KEYCODE_WAKEUP'),('shell','wm','dismiss-keyguard'),('shell','cmd','statusbar','collapse')])
        self.assertFalse(any('swipe' in call or 'settings' in call or 'locksettings' in call for call in d.calls))
    @patch('kompakt_device.time.sleep')
    def test_secure_lock_fails_with_bounded_retries(self,_):
        d=FakeDevice(secure=True)
        with self.assertRaises(DeviceError):d.ready(APP)
        self.assertEqual(d.calls.count(('shell','wm','dismiss-keyguard')),3)
    @patch('kompakt_device.time.sleep')
    def test_wrong_foreground_fails_without_input(self,_):
        d=FakeDevice(locked=False,wrong=True)
        with self.assertRaises(DeviceError):d.ready(APP)
        self.assertFalse(any('tap' in call for call in d.calls))
    @patch('kompakt_device.time.sleep')
    def test_invalid_screenshot_fails(self,_):
        with self.assertRaises(DeviceError):FakeDevice(png=b'').ready(APP)
    def test_visible_mudita_panel_is_blocked_even_when_keyguard_false(self):
        self.assertTrue(window_state(LOCK.replace('true','false'))['blocked'])
    def test_missing_focus_is_not_success(self):self.assertTrue(window_state('')['blocked'])
    def test_multiple_or_absent_devices_require_choice(self):
        for output in [b'List of devices attached\n',b'List of devices attached\na\tdevice\nb\tdevice\n']:
            with patch('kompakt_device.os.environ',{}),patch('kompakt_device.adb_path',return_value='adb'):
                d=Device()
                with patch.object(d,'_invoke',return_value=output),self.assertRaises(DeviceError):d.select()
    def test_no_import_side_effect_or_implicit_physical_selection(self):
        with patch('kompakt_device.os.environ',{}),patch('kompakt_device.adb_path',return_value='adb'):
            d=Device();self.assertIsNone(d.serial)
    def test_serial_parsing_ignores_offline_and_unauthorized(self):
        self.assertEqual(connected_serials('List of devices attached\na\tdevice\nb\toffline\nc\tunauthorized\n'),['a'])
    @patch('kompakt_device.time.sleep')
    def test_relocks_between_interactions_are_recovered(self,_):
        d=FakeDevice();d.ready(APP);d.keyguard=True;d.panel=True
        self.assertFalse(d.ready(APP)['blocked'])
    @patch('kompakt_device.time.sleep')
    def test_explicit_system_picker_can_be_allowed(self,_):
        d=FakeDevice(locked=False,wrong=True)
        self.assertFalse(d.ready(APP,allowed_packages=('dev.other.app',))['blocked'])
    def test_activity_must_match_package(self):
        with self.assertRaises(DeviceError):FakeDevice().ready(APP,'dev.other/.MainActivity')


if __name__=='__main__':unittest.main()
