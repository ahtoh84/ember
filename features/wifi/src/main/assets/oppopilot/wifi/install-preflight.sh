# SPDX-License-Identifier: GPL-3.0-only
[ ! -L "$W" ] || fail 'Unsafe Wi-Fi state directory'
mkdir -p "$W"; chmod 700 "$W"
[ ! -f "$W/ready" ] || fail 'Backend already installed; remove deliberately before replacing it'
[ ! -e /data/adb/service.d/oppopilot-wifi.sh ] || fail 'Manager boot path already exists; refusing overwrite'
[ ! -f "$W/installing" ] || fail 'Interrupted installation needs recovery review'
[ "$(sha "$STOCK")" = "$STOCK_SHA" ] || fail "Stock driver is incompatible: the no-multi-link patch was made for the Wi-Fi driver of OPD2515_17.0.0.103(CN01), kernel 6.12.69-android16-6-g242e1a07f878-ab15865446-4k. This tablet runs $(getprop ro.build.display.id), kernel $(uname -r). Recompute the offsets with scripts/find-wifi-offsets.py."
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
