#!/system/bin/sh
# OppoPilot managed wifi-v1
# SPDX-License-Identifier: GPL-3.0-only
# Boot-time Android toybox links can be unavailable in the service mount namespace.
# Start a fresh standalone shell so built-in BusyBox applets remain available.
if [ "${OPPOPILOT_WIFI_STANDALONE:-}" != 1 ]; then
 export ASH_STANDALONE=1 OPPOPILOT_WIFI_STANDALONE=1
 exec /data/adb/ksu/bin/busybox sh "$0" "$@"
fi
set -eu
W=/data/adb/oppopilot/wifi
umask 077
[ -f "$W/ready" ] && [ ! -f "$W/disabled" ] || exit 0
exec >> "$W/boot-log" 2>&1
[ ! -L "$W/runtime.sh" ] || exit 1
. "$W/runtime.sh"
echo $$ > "$W/pid"
held=0
trap 'result=$?; rm -f "$W/pid"; [ "$held" = 0 ] || rm -rf "$WLOCK"; [ "$result" = 0 ] || log "Wi-Fi service stopped (exit $result); inspect boot-log"' EXIT
if [ "${1:-boot}" != watch ]; then
 until [ "$(getprop sys.boot_completed)" = 1 ]; do sleep 2; done
 sleep 8
 # An incomplete prior load disables automatic retry, rather than risking a boot loop.
 [ ! -f "$W/pending" ] || { log 'Incomplete previous swap: skipped'; exit 1; }
 verify_driver || exit 1
 if [ -f "$W/driver-enabled" ]; then
  if same_boot_load patched; then
   # Soft reboot: the patched module is still loaded and verified for this kernel boot.
   log 'Patched driver already loaded in this kernel boot (soft reboot); not reloaded'
  else
   mkdir "$WLOCK" 2>/dev/null || { log 'Ember operation in progress; driver swap skipped'; exit 1; }
   held=1
   echo $$ > "$WLOCK/boot-owner"
   swap_driver patched
   rm -rf "$WLOCK"; held=0
  fi
 fi
fi
last=down
while [ ! -f "$W/disabled" ]; do
 state=$(cat /sys/class/net/wlan0/operstate 2>/dev/null || echo down)
 if [ "$state" = up ] && [ "$last" != up ]; then
  sleep 3
  if [ -f "$W/thermal-enabled" ]; then
   if thermal on; then log 'Thermal workaround command submitted (firmware readback unavailable)'; else log 'Thermal command rejected'; fi
  fi
  if [ -f "$W/keep-adb-wifi" ]; then settings put global adb_wifi_enabled 1 </dev/null >/dev/null 2>&1; fi
 fi
 last=$state
 sleep 5
done
