# SPDX-License-Identifier: GPL-3.0-only
# Ember already wrote $W/patched.ko from the stock driver, with $W/stock.sha and $W/patched.sha.
verify_driver
chmod 600 "$W/patched.ko"
chmod 700 "$W/runtime.sh" "$W/boot.staged"
rm -f "$W/thermal-enabled" "$W/keep-adb-wifi" "$W/driver-enabled"
if [ -f /data/adb/service.d/wifi-fix.sh ]; then
 [ ! -L /data/adb/service.d/wifi-fix.sh ] || fail 'Legacy loader is a symlink'
 [ ! -e "$W/legacy-boot.sh" ] || fail 'Legacy backup already exists; refusing overwrite'
 cp -p /data/adb/service.d/wifi-fix.sh "$W/legacy-boot.sh"
 sha /data/adb/service.d/wifi-fix.sh > "$W/legacy-boot.sha"
 if [ ! -f /data/adb/wifi-fix/disable ]; then
  touch "$W/driver-enabled"
  if grep -q 'THERMAL="42 6 9 118 125 100 20 0"' /data/adb/service.d/wifi-fix.sh; then touch "$W/thermal-enabled"; fi
 fi
 [ ! -f /data/adb/wifi-fix/keep-adb-wifi ] || touch "$W/keep-adb-wifi"
 [ "$(sha /data/adb/service.d/wifi-fix.sh)" = "$(cat "$W/legacy-boot.sha")" ] || fail 'Legacy helper changed during adoption'
 legacy_removed=1
 rm /data/adb/service.d/wifi-fix.sh
else
 # Explicit fresh/re-install requests the patch, but never enables thermal/debug on its own.
 touch "$W/driver-enabled"
fi
mv "$W/boot.staged" /data/adb/service.d/oppopilot-wifi.sh
chmod 700 /data/adb/service.d/oppopilot-wifi.sh
sha /data/adb/service.d/oppopilot-wifi.sh > "$W/boot.sha"
rm -f "$W/disabled" "$W/installing"
touch "$W/ready"
install_ok=1
echo 'Driver generated and backend staged. Existing live helper remains until Apply now or reboot. No driver was reloaded.'
