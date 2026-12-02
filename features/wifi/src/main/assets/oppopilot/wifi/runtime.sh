#!/system/bin/sh
# SPDX-License-Identifier: GPL-3.0-only
# Shared by foreground lifecycle operations and the boot watcher. No system partition writes.
W=/data/adb/oppopilot/wifi
STOCK=/vendor_dlkm/lib/modules/qca_cld3_wcn7750.ko
# Defaults for the build this release shipped with. When Ember works out the patch from the
# tablet's own driver (any ColorOS 17 build), it records that driver's checksums here and these
# files take over; absent, the built-in values apply (and the recovery tests use these).
STOCK_SHA=9e3f0c7da2c14e163ab406486ccf69cd647a328432898073bca2c744e6797389
PATCHED_SHA=a5e66a2c2685cc9eab987354ae857db0817c87a525f665b9d5446c44b40bf98b
[ ! -f "$W/stock.sha" ] || STOCK_SHA=$(cat "$W/stock.sha")
[ ! -f "$W/patched.sha" ] || PATCHED_SHA=$(cat "$W/patched.sha")
sha() { sha256sum "$1" | cut -d' ' -f1; }
fail() { echo "$*" >&2; exit 1; }
log() { printf '%s %s\n' "$(date '+%F %T')" "$*" >> "$W/log"; }
verify_driver() {
 [ "$(sha "$STOCK")" = "$STOCK_SHA" ] || fail 'Stock driver changed. Refusing this firmware.'
 [ "$(sha "$W/patched.ko")" = "$PATCHED_SHA" ] || fail 'Patched driver is missing or altered.'
}
no_ini_overrides() {
 if grep -E ' /(vendor|odm|mnt/vendor/persist)/[^ ]*WCNSS_qcom_cfg.ini ' /proc/mounts >/dev/null; then
  fail 'An external Wi-Fi INI bind mount exists. Review and remove it before changing the driver.'
 fi
}
# Only these two known script paths are ever stopped. Never pkill all shells or clear service.d.
stop_watchers() {
 for path in /data/adb/service.d/wifi-fix.sh /data/adb/service.d/oppopilot-wifi.sh; do
  pids=$(pgrep -f "^([^ ]*/busybox |busybox )?(/system/bin/)?sh $path( watch)?$" || true)
  for pid in $pids; do [ "$pid" = "$$" ] || kill "$pid" 2>/dev/null || true; done
 done
}
# Binder commands cannot inherit root-private log file descriptors. Android rejects
# those transactions; use pipes for queries and /dev/null for control commands.
android_svc() { /system/bin/svc "$@"; }
wifi_toggle() { android_svc wifi "$1" </dev/null >/dev/null 2>&1; }
thermal() {
 [ -e /sys/class/net/wlan0/unit_test_target ] || return 1
 if [ "$1" = on ]; then values='67 4 88 118 125 100 20 0'; else values='67 4 88 90 105 100 20 0'; fi
 printf '%s\n' "$values" > /sys/class/net/wlan0/unit_test_target
}
# Ember's Wi-Fi lock. The boot helper takes it while it swaps drivers (marking it with
# boot-owner and its pid), so app operations wait instead of interrupting a swap.
WLOCK=/data/adb/oppopilot/wifi.lock
# Whether this kernel boot already has a verified load of driver $1 that is still running. A
# KernelSU soft reboot restarts Android but keeps the kernel, its modules and the boot id.
MODULE_DIR=/sys/module/qca_cld3_wcn7750
IFACE_DIR=/sys/class/net/wlan0
BOOT_ID=/proc/sys/kernel/random/boot_id
same_boot_load() {
 [ -d "$MODULE_DIR" ] && [ -d "$IFACE_DIR" ] &&
 [ -f "$W/loaded-boot" ] && cmp -s "$W/loaded-boot" "$BOOT_ID" &&
 [ "$(cat "$W/loaded" 2>/dev/null)" = "$1" ]
}
wait_interface() {
 tries=0
 while [ ! -d /sys/class/net/wlan0 ]; do
  sleep 1; tries=$((tries+1)); [ "$tries" -lt 15 ] || return 1
 done
}
swap_driver() {
 mode=$1
 no_ini_overrides
 [ "$(sha "$STOCK")" = "$STOCK_SHA" ] || fail 'Unsupported stock driver'
 [ "$mode" != patched ] || verify_driver
 [ ! -f "$W/pending" ] || fail 'Previous driver operation is incomplete. Inspect recovery before retrying.'
 was_on=$(settings get global wifi_on </dev/null 2>&1) || fail 'Cannot read Android Wi-Fi state; driver unchanged.'
 case "$was_on" in 0|1|2|3) ;; *) fail 'Invalid Android Wi-Fi state; driver unchanged.' ;; esac
 printf '%s\n' "$mode" > "$W/pending"; sync
 if ! wifi_toggle disable; then
  rm -f "$W/pending"
  fail 'Android rejected Wi-Fi disable; driver unchanged.'
 fi
 sleep 5
 if ! rmmod qca_cld3_wcn7750; then
  [ "$was_on" = 0 ] || wifi_toggle enable
  rm -f "$W/pending"
  fail 'Could not unload the running driver; its state was left unchanged.'
 fi
 if [ "$mode" = patched ]; then target=$W/patched.ko; else target=$STOCK; fi
 if ! insmod "$target" prealloc_disabled=1; then
  log 'Requested driver failed; trying stock recovery'
  if insmod "$STOCK" prealloc_disabled=1 && wait_interface; then
   printf stock > "$W/loaded"
   [ "$was_on" = 0 ] || wifi_toggle enable
   rm -f "$W/pending"
   fail 'Requested driver failed. Stock recovered; custom apply was not successful.'
  fi
  fail 'Stock recovery also failed. Pending marker retained. Disable persistence and reboot using USB recovery.'
 fi
 if ! wait_interface; then
  # Recovery is explicit and checked. Never drop the crash marker on an uncertain state.
  rmmod qca_cld3_wcn7750 || fail 'Interface missing and driver unload failed; recovery marker retained'
  insmod "$STOCK" prealloc_disabled=1 && wait_interface || fail 'Stock interface recovery failed; reboot required'
  printf stock > "$W/loaded"
  [ "$was_on" = 0 ] || wifi_toggle enable
  rm -f "$W/pending"
  fail 'Requested interface did not recover. Stock is loaded instead.'
 fi
 printf '%s' "$mode" > "$W/loaded"
 cat /proc/sys/kernel/random/boot_id > "$W/loaded-boot"
 # Let the Wi-Fi HAL observe a settled module before asking Android to reconnect.
 sleep 3
 [ "$was_on" = 0 ] || wifi_toggle enable
 rm -f "$W/pending"
 log "$mode driver loaded; wlan0 present (association is not implied)"
}
