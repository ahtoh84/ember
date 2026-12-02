# SPDX-License-Identifier: GPL-3.0-only
[ ! -L "$W" ] || fail 'Unsafe Wi-Fi state directory'
mkdir -p "$W"; chmod 700 "$W"
[ ! -f "$W/ready" ] || fail 'Backend already installed; remove deliberately before replacing it'
[ ! -e /data/adb/service.d/oppopilot-wifi.sh ] || fail 'Manager boot path already exists; refusing overwrite'
[ ! -f "$W/installing" ] || fail 'Interrupted installation needs recovery review'
# Ember analysed the stock driver and computed the patch before this ran; no fixed-checksum gate.
no_ini_overrides
legacy_removed=0
install_ok=0
rollback_install() {
 if [ "$install_ok" = 0 ]; then
  if [ -f /data/adb/service.d/oppopilot-wifi.sh ]; then
   [ "$(sha /data/adb/service.d/oppopilot-wifi.sh)" = "$NEW_BOOT_SHA" ] || return 1
   rm /data/adb/service.d/oppopilot-wifi.sh || return 1
  fi
  if [ "$legacy_removed" = 1 ]; then
   [ "$(sha "$W/legacy-boot.sh")" = "$(cat "$W/legacy-boot.sha")" ] || return 1
   cp -p "$W/legacy-boot.sh" /data/adb/service.d/wifi-fix.sh || return 1
  fi
  rm -f "$W/ready" "$W/installing"
 fi
 rm -rf "$LOCK"
}
trap rollback_install EXIT
touch "$W/installing"
