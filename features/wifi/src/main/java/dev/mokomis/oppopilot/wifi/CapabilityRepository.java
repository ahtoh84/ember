// SPDX-License-Identifier: GPL-3.0-only
package dev.mokomis.oppopilot.wifi;

import dev.mokomis.oppopilot.core.*;

/** Changes only BandCapability; unlike the old stock restore it preserves unrelated INI edits. */
public final class CapabilityRepository {
  private static final String FILE = "/mnt/vendor/persist/wlan/WCNSS_qcom_cfg.ini";
  private final RootExecutor root;

  public CapabilityRepository(RootExecutor root) {
    this.root = root;
  }

  private String prefix() {
    return Shell.guard()
        + "F="
        + FILE
        + "\n[ -f \"$F\" ] && [ ! -L \"$F\" ] || fail 'Missing or unsafe Wi-Fi configuration'\n";
  }

  public String inspect() throws Exception {
    return root.run(
        prefix()
            + "grep -E '^[[:space:]]*BandCapability=' \"$F\"\n"
            + "echo 'Changing the configured value requires a reboot; it does not prove a current 6"
            + " GHz connection.'\n"
            + "if [ -f \"$F.wifi7toggle.stock\" ] || [ -f \"$F.bak\" ]; then echo 'Legacy stock"
            + " backup is present (validated again before write)'; else echo 'Stock backup missing;"
            + " writes will be refused'; fi\n");
  }

  public String set(boolean enabled) throws Exception {
    int value = enabled ? 7 : 3;
    return root.run(
        prefix()
            + Shell.lock("wifi")
            + "[ -x /data/adb/ksu/bin/ksud ] || fail 'This build requires KernelSU for persist"
            + " metadata access'\n"
            + "/data/adb/ksu/bin/ksud sepolicy patch 'allow ksu mnt_vendor_file dir { search read"
            + " open getattr write add_name remove_name }; allow ksu mnt_vendor_file file { read"
            + " open getattr map write create setattr rename unlink };'\n"
            + "[ \"$(grep -c '^[[:space:]]*BandCapability=' \"$F\")\" = 1 ] || fail 'Ambiguous"
            + " BandCapability'\n"
            + "grep -qE '^[[:space:]]*BandCapability=[37][[:space:]]*$' \"$F\" || fail 'Unknown"
            + " BandCapability'\n"
            + "backup=$F.wifi7toggle.stock\n"
            + "[ -f \"$backup\" ] || backup=$F.bak\n"
            + "[ -f \"$backup\" ] && [ ! -L \"$backup\" ] || fail 'No safe stock backup'\n"
            + "[ \"$(grep -c '^[[:space:]]*BandCapability=' \"$backup\")\" = 1 ] && grep -qE"
            + " '^[[:space:]]*BandCapability=3[[:space:]]*$' \"$backup\" || fail 'Invalid stock"
            + " backup'\n"
            + "before=$(sha256sum \"$F\" | cut -d' ' -f1)\n"
            + "[ -f /data/adb/oppopilot/wifi-capability-original.ini ] || cp -p \"$F\""
            + " /data/adb/oppopilot/wifi-capability-original.ini\n"
            + "cp -p \"$F\" \"$LOCK/previous\"\n"
            + "T=$F.oppopilot.$$\n"
            + "sed 's/^[[:space:]]*BandCapability=[37][[:space:]]*$/BandCapability="
            + value
            + "/' \"$F\" > \"$T\"\n"
            + "ok=0\nreplaced=0\n"
            + "cleanup() {\n"
            + " if [ \"$ok\" = 0 ] && [ \"$replaced\" = 1 ] && [ -f \"$LOCK/previous\" ]; then\n"
            + "  cp -p \"$LOCK/previous\" \"$F\" && chcon u:object_r:mnt_vendor_file:s0 \"$F\" || {"
            + " echo 'Rollback failed; backup retained at lock path'; return 1; }\n"
            + " fi\n"
            + " rm -f \"$T\"; rm -rf \"$LOCK\"\n"
            + "}\n"
            + "trap cleanup EXIT\n"
            + "[ \"$(grep -c '^BandCapability="
            + value
            + "$' \"$T\")\" = 1 ] || fail 'Staged validation failed'\n"
            + "chown 1000:1010 \"$T\"\n"
            + "chmod 0666 \"$T\"\n"
            + "chcon u:object_r:mnt_vendor_file:s0 \"$T\"\n"
            + "[ \"$(sha256sum \"$F\" | cut -d' ' -f1)\" = \"$before\" ] || fail 'Wi-Fi"
            + " configuration changed during staging'\n"
            + "replaced=1\nmv -f \"$T\" \"$F\"\n"
            + "[ \"$(stat -c '%u:%g:%a' \"$F\")\" = '1000:1010:666' ] || fail 'Metadata mismatch'\n"
            + "ls -Z \"$F\" | grep -q 'u:object_r:mnt_vendor_file:s0' || fail 'Label mismatch'\n"
            + "sync\n"
            + "ok=1\n"
            + "echo 'Capability saved and verified. Reboot required; Wi-Fi has not been"
            + " restarted.'\n");
  }
}
