#!/system/bin/sh
# Ember: LHDC v3 allowlist for ColorOS Bluetooth.
# Adapted from the local "LHDC Allowlist (ColorOS)" KernelSU module.
#
# Rebuilds ColorOS's Bluetooth interop list from the current stock file, adds the chosen address
# prefixes to the [OplusA2dpEnableLhdcV3Codec] section, and bind-mounts the result over the stock
# file. Built from the stock file every time, so OTA changes to it are kept. Run by Ember when you
# save, and from /data/adb/post-fs-data.d at startup. With no prefixes saved it only removes the
# bind. The Bluetooth stack reads the file when it starts: toggle Bluetooth to load a change.
#
# LHDC_SRC / LHDC_DIR / LHDC_MOUNTS / LHDC_DRY exist for the JVM-side tests only.
SRC=${LHDC_SRC:-/system/etc/bluetooth/bt_interop_iot_list.conf}
D=${LHDC_DIR:-/data/adb/oppopilot/lhdc}
MOUNTS=${LHDC_MOUNTS:-/proc/mounts}
OUT=$D/bt_interop_iot_list.conf
SECTION='[OplusA2dpEnableLhdcV3Codec]'

status() { printf '%s\n' "$1" > "$D/status" 2>/dev/null; }
mounted() { grep -q " $SRC " "$MOUNTS" 2>/dev/null; }

[ -d "$D" ] && [ ! -L "$D" ] || exit 0

# Soft reboots keep mounts: drop an earlier bind so the stock file is read.
if [ -z "${LHDC_DRY:-}" ]; then
  n=0
  while mounted && [ "$n" -lt 4 ]; do umount "$SRC" 2>/dev/null || break; n=$((n + 1)); done
  if mounted; then status 'error: could not remove the earlier bind'; exit 1; fi
fi

[ -f "$D/prefixes" ] || { status off; exit 0; }
[ -f "$SRC" ] || { status 'error: stock interop list missing'; exit 0; }

# Only well-formed lowercase 3-byte prefixes; anything else is ignored.
PREFIXES=$(grep -E '^[0-9a-f]{2}:[0-9a-f]{2}:[0-9a-f]{2}$' "$D/prefixes" | sort -u | paste -sd, -)
[ -n "$PREFIXES" ] || { status off; exit 0; }

awk -v sec="$SECTION" -v add="$PREFIXES" '
  function addline() { print "AddressBlacklist=" add; done = 1 }
  { sub(/\r$/, "") }
  /^\[/ {
    if (insec && !done) addline()
    insec = ($0 == sec)
    if (insec) found = 1
  }
  insec && !done && /^AddressBlacklist=/ {
    if ($0 == "AddressBlacklist=") print $0 add; else print $0 "," add
    done = 1
    next
  }
  { print }
  END {
    if (insec && !done) addline()
    if (!found) printf "\n%s\nAddressBlacklist=%s\n", sec, add
  }' "$SRC" > "$OUT.new" || { status 'error: could not build the list'; exit 1; }

grep -qxF "$SECTION" "$OUT.new" || { rm -f "$OUT.new"; status 'error: built list incomplete'; exit 1; }
chmod 644 "$OUT.new"
if [ -z "${LHDC_DRY:-}" ]; then
  chown root:root "$OUT.new"
  chcon u:object_r:system_file:s0 "$OUT.new"
fi
mv -f "$OUT.new" "$OUT"

if [ -z "${LHDC_DRY:-}" ]; then
  mount --bind "$OUT" "$SRC" || { status 'error: bind mount failed'; exit 1; }
  cmp -s "$OUT" "$SRC" || { umount "$SRC" 2>/dev/null; status 'error: readback differs'; exit 1; }
fi
status "active $PREFIXES"
