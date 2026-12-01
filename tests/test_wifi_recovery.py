"""Exercise failure boundaries of the shipped runtime using an isolated fake radio/kernel.

This does not establish that a real driver loads. Connected-device verification is separate.
"""
import pathlib
import subprocess
import tempfile
import unittest

RUNTIME = (pathlib.Path(__file__).resolve().parents[1] /
           'features/wifi/src/main/assets/oppopilot/wifi/runtime.sh')

class DriverRecovery(unittest.TestCase):
    def scenario(self, name, pending=False):
        with tempfile.TemporaryDirectory() as directory:
            root = pathlib.Path(directory)
            if pending:
                (root / 'pending').write_text('interrupted')
            # Every operation that could touch a live device is replaced after sourcing.
            script = r'''
set -eu
. "$1"
W=$2
STOCK=$W/stock.ko
CASE=$3
sha() { if [ "$CASE" = wrong_hash ]; then echo bad; elif [ "$1" = "$STOCK" ]; then echo "$STOCK_SHA"; else echo "$PATCHED_SHA"; fi; }
no_ini_overrides() { :; }
sync() { :; }
sleep() { :; }
settings() { [ "$CASE" != settings_fail ] || return 1; if [ "$CASE" = settings_invalid ]; then echo invalid; else echo 1; fi; }
cat() { if [ "$1" = /proc/sys/kernel/random/boot_id ]; then echo test-boot; else command cat "$@"; fi; }
android_svc() { echo "svc $*" >> "$W/calls"; [ "$CASE" != disable_fail ] || [ "$2" != disable ]; }
rmmod() { echo rmmod >> "$W/calls"; [ "$CASE" != unload_fail ]; }
insmod() {
 echo "insmod $1" >> "$W/calls"
 if [ "$CASE" = both_fail ]; then return 1; fi
 if [ "$CASE" = patched_fail ] && [ "$1" != "$STOCK" ]; then return 1; fi
}
wait_interface() { :; }
swap_driver patched
'''
            result = subprocess.run(['sh', '-s', '--', str(RUNTIME), directory, name],
                                    input=script, text=True, capture_output=True)
            files = {p.name: p.read_text() for p in root.iterdir() if p.is_file()}
            return result, files

    def test_success_records_loaded_and_clears_pending(self):
        result, files = self.scenario('ok')
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertEqual(files['loaded'], 'patched')
        self.assertNotIn('pending', files)

    def test_unknown_stock_stops_before_radio_changes(self):
        result, files = self.scenario('wrong_hash')
        self.assertNotEqual(result.returncode, 0)
        self.assertNotIn('calls', files)

    def test_prior_crash_is_not_retried(self):
        result, files = self.scenario('ok', pending=True)
        self.assertNotEqual(result.returncode, 0)
        self.assertEqual(files['pending'], 'interrupted')
        self.assertNotIn('calls', files)

    def test_settings_failure_precedes_marker_and_radio_changes(self):
        for case in ('settings_fail', 'settings_invalid'):
            with self.subTest(case=case):
                result, files = self.scenario(case)
                self.assertNotEqual(result.returncode, 0)
                self.assertNotIn('pending', files)
                self.assertNotIn('calls', files)

    def test_disable_failure_never_unloads_and_clears_marker(self):
        result, files = self.scenario('disable_fail')
        self.assertNotEqual(result.returncode, 0)
        self.assertNotIn('rmmod', files.get('calls', ''))
        self.assertNotIn('pending', files)

    def test_failed_unload_never_attempts_insert(self):
        result, files = self.scenario('unload_fail')
        self.assertNotEqual(result.returncode, 0)
        self.assertNotIn('insmod', files['calls'])
        self.assertNotIn('pending', files)
        self.assertIn('svc wifi enable', files['calls'])

    def test_recovery_is_not_reported_as_successful_custom_apply(self):
        result, files = self.scenario('patched_fail')
        self.assertNotEqual(result.returncode, 0)
        self.assertEqual(files['loaded'], 'stock')
        self.assertNotIn('pending', files)
        self.assertIn('Stock recovered', result.stderr)

    def test_double_failure_retains_crash_marker(self):
        result, files = self.scenario('both_fail')
        self.assertNotEqual(result.returncode, 0)
        self.assertIn('pending', files)
        self.assertNotIn('loaded', files)
        self.assertIn('Stock recovery also failed', result.stderr)

class SoftRebootReload(unittest.TestCase):
    """A KernelSU soft reboot keeps the kernel: a verified load in this boot must not be redone."""

    def check(self, loaded, boot, module=True, iface=True, want='patched'):
        with tempfile.TemporaryDirectory() as directory:
            root = pathlib.Path(directory)
            (root / 'boot_id').write_text('this-boot\n')
            if loaded is not None:
                (root / 'loaded').write_text(loaded)
            if boot is not None:
                (root / 'loaded-boot').write_text(boot + '\n')
            if module:
                (root / 'module').mkdir()
            if iface:
                (root / 'wlan0').mkdir()
            script = r'''
. "$1"
W=$2; MODULE_DIR=$2/module; IFACE_DIR=$2/wlan0; BOOT_ID=$2/boot_id
same_boot_load "$3"
'''
            return subprocess.run(['sh', '-s', '--', str(RUNTIME), directory, want],
                                  input=script, text=True, capture_output=True).returncode == 0

    def test_same_boot_patched_is_kept(self):
        self.assertTrue(self.check('patched', 'this-boot'))

    def test_new_kernel_boot_reloads(self):
        self.assertFalse(self.check('patched', 'earlier-boot'))

    def test_other_driver_reloads(self):
        self.assertFalse(self.check('stock', 'this-boot'))

    def test_missing_module_or_interface_reloads(self):
        self.assertFalse(self.check('patched', 'this-boot', module=False))
        self.assertFalse(self.check('patched', 'this-boot', iface=False))

    def test_no_record_reloads(self):
        self.assertFalse(self.check(None, None))


if __name__ == '__main__':
    unittest.main()
