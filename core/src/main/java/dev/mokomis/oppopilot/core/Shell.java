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
        + "[ \"$(getprop ro.build.version.sdk)\" = 36 ] || fail 'Only Android 16 is"
        + " supported'\n"
        + "case \"$(getprop ro.build.version.oplusrom)\" in V16 | V16.* | 16 | 16.*) ;;"
        + " *) fail 'Only ColorOS 16 is supported' ;; esac\n";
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

  public static String packageName(String value) {
    if (!value.matches("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+"))
      throw new IllegalArgumentException("Invalid package name");
    return value;
  }
}
