# SPDX-License-Identifier: GPL-3.0-only
[ ! -L "$C" ] || fail 'Unsafe controller directory'
mkdir -p "$C" /data/adb/rumblebridge
chmod 700 "$C"
[ ! -f "$C/ready" ] && [ ! -e /data/adb/service.d/oppopilot-controller.sh ] || fail 'Managed controller already exists'
[ ! -f "$C/installing" ] || fail 'Interrupted controller installation needs review'
legacy_removed=0
install_ok=0
rollback_controller_install() {
 if [ "$install_ok" = 0 ]; then
  if [ -f /data/adb/service.d/oppopilot-controller.sh ]; then
   [ "$(sha256sum /data/adb/service.d/oppopilot-controller.sh | cut -d' ' -f1)" = "$NEW_BOOT_SHA" ] || return 1
   rm /data/adb/service.d/oppopilot-controller.sh || return 1
  fi
  if [ "$legacy_removed" = 1 ]; then cp -p "$C/legacy-boot.sh" /data/adb/service.d/rumblebridged.sh || return 1; fi
  rm -f "$C/ready" "$C/installing"
 fi
 rm -rf "$LOCK"
}
trap rollback_controller_install EXIT
touch "$C/installing"
