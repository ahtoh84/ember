// SPDX-License-Identifier: GPL-3.0-only
package dev.mokomis.oppopilot.core;

import java.io.*;
import java.security.MessageDigest;
import java.util.Base64;

public final class Shell {
  private Shell() {}

  public static String quote(String value) {
    return "'" + value.replace("'", "'\\''") + "'";
  }

  public static String hash(byte[] bytes) throws Exception {
    StringBuilder out = new StringBuilder();
    for (byte b : MessageDigest.getInstance("SHA-256").digest(bytes))
      out.append(String.format("%02x", b & 255));
    return out.toString();
  }

  public static String stage(String path, byte[] bytes) throws Exception {
    return "base64 -d > "
        + quote(path)
        + " <<'OPPOPILOT_BYTES'\n"
        + Base64.getEncoder().encodeToString(bytes)
        + "\nOPPOPILOT_BYTES\n"
        + "[ \"$(sha256sum "
        + quote(path)
        + " | cut -d' ' -f1)\" = "
        + quote(hash(bytes))
        + " ] || fail 'Staged asset hash mismatch'\n";
  }

  public static String guard() {
    return "set -eu\n"
        + "fail() { echo \"$*\" >&2; exit 1; }\n"
        + "[ \"$(id -u)\" = 0 ] || fail 'Root required'\n"
        + "[ \"$(getprop ro.product.model)\" = OPD2515 ] || fail 'Only OPD2515 is"
        + " supported'\n"
        + Firmware.shellTest()
        + " || fail 'Only "
        + Firmware.SUPPORTED_TEXT
        + " is supported'\n";
  }

  public static String lock(String id) {
    if (!id.matches("[a-z-]+")) throw new IllegalArgumentException("Invalid lock name");
    return "[ ! -L /data/adb/oppopilot ] || fail 'Unsafe state directory'\n"
        + "mkdir -p /data/adb/oppopilot\n"
        + "chmod 700 /data/adb/oppopilot\n"
        + "LOCK=/data/adb/oppopilot/"
        + id
        + ".lock\n"
        + "mkdir \"$LOCK\" || fail 'An operation or recovery lock exists; inspect before"
        + " retrying'\n"
        + "trap 'rm -rf \"$LOCK\"' EXIT\n"
        + "umask 077\n";
  }

  /**
   * Like {@link #lock}, but first waits (up to {@code seconds}) while a boot helper holds the lock
   * for a swap, as the Wi-Fi helper does after a boot or soft reboot. A boot-held lock whose owner
   * process is gone is removed; the helper's own pending marker still records an unfinished swap.
   */
  public static String lockAfterBoot(String id, int seconds) {
    if (!id.matches("[a-z-]+")) throw new IllegalArgumentException("Invalid lock name");
    return "BL=/data/adb/oppopilot/"
        + id
        + ".lock\n"
        + "waited=0\n"
        + "while [ -f \"$BL/boot-owner\" ]; do\n"
        + " owner=$(cat \"$BL/boot-owner\" 2>/dev/null || true)\n"
        + " case \"$owner\" in ''|*[!0-9]*) break ;; esac\n"
        + " if ! kill -0 \"$owner\" 2>/dev/null; then rm -rf \"$BL\"; break; fi\n"
        + " [ \"$waited\" -lt "
        + seconds
        + " ] || fail 'The startup helper is still changing the driver; try again in a minute.'\n"
        + " sleep 1; waited=$((waited + 1))\n"
        + "done\n"
        + lock(id);
  }

  public static String packageName(String value) {
    if (!value.matches("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+"))
      throw new IllegalArgumentException("Invalid package name");
    return value;
  }

  /**
   * KernelSU soft reboot: runs only {@code ksud soft-reboot}, detached so it outlives this root
   * shell, and refuses without any fallback when this KernelSU has none. Ember never runs a full
   * reboot; on a temporary root that would lose root. {@code manual} is shown on refusal.
   */
  public static String softReboot(String manual) {
    String ksud = "/data/adb/ksud";
    String how = manual.replace("'", "");
    return guard()
        + "[ -x " + ksud + " ] || fail 'KernelSU tools not found. " + how + "'\n"
        + ksud + " help soft-reboot >/dev/null 2>&1 || fail 'This KernelSU has no soft reboot"
        + " command. " + how + "'\n"
        + "setsid sh -c 'sleep 1; exec " + ksud + " soft-reboot' </dev/null >/dev/null 2>&1 &\n"
        + "echo started\n";
  }
}
