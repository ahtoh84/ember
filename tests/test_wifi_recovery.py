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

if __name__ == '__main__':
    unittest.main()
