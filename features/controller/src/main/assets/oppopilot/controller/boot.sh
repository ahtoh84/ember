#!/system/bin/sh
# OppoPilot managed controller-v1
# SPDX-License-Identifier: GPL-3.0-only
C=/data/adb/oppopilot/controller
[ -f "$C/ready" ] && [ ! -f "$C/disabled" ] || exit 0
if ! mkdir "$C/running" 2>/dev/null; then
 # A previous boot's PID/lock cannot describe a live supervisor in this boot.
 if [ -f "$C/running/boot" ] && ! cmp -s "$C/running/boot" /proc/sys/kernel/random/boot_id; then
  rm -rf "$C/running"
  mkdir "$C/running" || exit 1
 else
  # Same-boot ambiguity is fail-closed; explicit Stop/Start reviews and clears the lock.
  exit 1
 fi
fi
cat /proc/sys/kernel/random/boot_id > "$C/running/boot"
echo $$ > "$C/pid"
trap 'rm -f "$C/pid"; rm -rf "$C/running"' EXIT
while [ ! -f "$C/disabled" ]; do
 "$C/rumblebridged" >> "$C/log" 2>&1
 [ ! -f "$C/disabled" ] || break
 sleep 3
done
