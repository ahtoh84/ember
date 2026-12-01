#!/system/bin/sh
# OppoPilot managed gpu-v1
# SPDX-License-Identifier: GPL-3.0-only
# Same firmware table as core/Firmware.java: ColorOS 17 on Android 17 only.
[ "$(getprop ro.product.model)" = OPD2515 ] || exit 1
case "$(getprop ro.build.version.sdk):$(getprop ro.build.version.oplusrom)" in
 37:V17|37:V17.*|37:17|37:17.*) ;;
 *) exit 1 ;;
esac
D=/data/adb/oppopilot/gpu
[ -f "$D/startup-mhz" ] || exit 0
# No foreground polling. This is an explicit, one-shot global startup choice.
until [ "$(getprop sys.boot_completed)" = 1 ]; do sleep 2; done
G=/sys/class/kgsl/kgsl-3d0
F=$G/gmu/dcvs_tunables/min_freq_mhz
I=$G/ifpc
mhz=$(cat "$D/startup-mhz")
case "$mhz" in 1025|1150|1225) ;; *) exit 1;; esac
case " $(cat "$G/freq_table_mhz") " in *" $mhz "*) ;; *) exit 1;; esac
old_f=$(cat "$F"); old_i=$(cat "$I")
ok=0
trap 'if [ "$ok" = 0 ]; then echo "$old_f" > "$F"; echo "$old_i" > "$I"; fi' EXIT
echo "$mhz" > "$F" && echo 0 > "$I" || exit 1
[ "$(cat "$F")" = "$mhz" ] && [ "$(cat "$I")" = 0 ] || exit 1
ok=1
