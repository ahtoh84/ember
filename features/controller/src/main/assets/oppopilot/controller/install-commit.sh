# SPDX-License-Identifier: GPL-3.0-only
chmod 700 "$C/rumblebridged" "$C/boot.staged"
[ -f "$C/token" ] || dd if=/dev/urandom of="$C/token" bs=16 count=1 2>/dev/null
[ "$(wc -c < "$C/token" | tr -d ' ')" = 16 ] || fail 'Invalid daemon token length'
chmod 600 "$C/token"
if [ -f /data/adb/service.d/rumblebridged.sh ]; then
 [ ! -L /data/adb/service.d/rumblebridged.sh ] || fail 'Unsafe legacy boot file'
 if [ -f "$C/legacy-boot.sh" ]; then
  cmp -s /data/adb/service.d/rumblebridged.sh "$C/legacy-boot.sh" || fail 'A different legacy backup already exists'
 else
  cp -p /data/adb/service.d/rumblebridged.sh "$C/legacy-boot.sh"
 fi
 old_hash=$(sha256sum /data/adb/service.d/rumblebridged.sh | cut -d' ' -f1)
 [ "$old_hash" = "$(sha256sum "$C/legacy-boot.sh" | cut -d' ' -f1)" ] || fail 'Legacy helper changed during adoption'
fi
if [ -f /data/adb/rumblebridge/config ] && [ ! -f "$C/original-config" ]; then cp -p /data/adb/rumblebridge/config "$C/original-config"; fi
mv "$C/boot.staged" /data/adb/service.d/oppopilot-controller.sh
sha256sum /data/adb/service.d/oppopilot-controller.sh | cut -d' ' -f1 > "$C/boot.sha"
sha256sum "$C/rumblebridged" | cut -d' ' -f1 > "$C/daemon.sha"
if [ -f /data/adb/service.d/rumblebridged.sh ]; then
 [ "$(sha256sum /data/adb/service.d/rumblebridged.sh | cut -d' ' -f1)" = "$old_hash" ] || fail 'Legacy helper changed'
 legacy_removed=1
 rm /data/adb/service.d/rumblebridged.sh
fi
rm -f "$C/installing" "$C/disabled"
touch "$C/ready"
install_ok=1
echo 'Managed controller staged. Config retained; the running daemon has not been replaced. Start explicitly or reboot.'
