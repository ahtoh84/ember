// SPDX-License-Identifier: GPL-3.0-only
package dev.mokomis.oppopilot.wifi;

import dev.mokomis.oppopilot.core.*;

/** Owns driver lifecycle, not the independent persistent band-capability setting. */
public final class DriverRepository {
  private static final String W = "/data/adb/oppopilot/wifi",
      BOOT = "/data/adb/service.d/oppopilot-wifi.sh",
      LEGACY = "/data/adb/service.d/wifi-fix.sh";
  private final AssetSource assets;
  private final RootExecutor root;

  public DriverRepository(AssetSource assets, RootExecutor root) {
    this.assets = assets;
    this.root = root;
  }

  private String runtime() throws Exception {
    return assets.text("oppopilot/wifi/runtime.sh");
  }

  private String prefix() throws Exception {
    return Shell.guard() + Shell.lock("wifi") + runtime() + "\n";
  }

  public String inspect() throws Exception {
    return root.run(
        Shell.guard()
            + runtime()
            + "\n"
            + "echo \"Stock driver SHA: $(sha \"$STOCK\")\"\n"
            + "if [ -f \"$W/ready\" ]; then\n"
            + " echo 'Ember driver backend: installed'\n"
            + " [ ! -f \"$W/disabled\" ] || echo 'Backend disabled'\n"
            + " [ ! -f \"$W/driver-enabled\" ] || echo 'Custom driver configured for boot'\n"
            + " [ ! -f \"$W/thermal-enabled\" ] || echo 'Thermal workaround configured'\n"
            + " if [ -f \"$W/loaded-boot\" ] && cmp -s \"$W/loaded-boot\""
            + " /proc/sys/kernel/random/boot_id; then echo \"Last verified load this boot: $(cat"
            + " \"$W/loaded\")\"; else echo 'Running driver not independently fingerprinted; staged"
            + " state may need apply/reboot'; fi\n"
            + " [ ! -f \"$W/pending\" ] || echo 'INCOMPLETE OPERATION: pending marker retained'\n"
            + "else echo 'Ember driver backend: not installed'; fi\n"
            + "[ ! -f "
            + LEGACY
            + " ] || echo 'Existing legacy Wi-Fi boot helper present; adoption requires"
            + " confirmation'\n"
            + "[ ! -f /data/adb/wifi-fix/disable ] || echo 'Legacy helper is disabled'\n"
            + "[ ! -f /data/adb/wifi-fix/qca_cld3_wcn7750.nomlo.ko ] || echo \"Legacy patched SHA:"
            + " $(sha /data/adb/wifi-fix/qca_cld3_wcn7750.nomlo.ko)\"\n");
  }

  public String install() throws Exception {
    byte[] boot = assets.read("oppopilot/wifi/boot.sh");
    return root.run(
        prefix()
            + "NEW_BOOT_SHA="
            + Shell.quote(Shell.hash(boot))
            + "\n"
            + assets.text("oppopilot/wifi/install-preflight.sh")
            + "\n"
            + Shell.stage(W + "/runtime.sh", assets.read("oppopilot/wifi/runtime.sh"))
            + Shell.stage(W + "/patch-driver.sh", assets.read("oppopilot/wifi/patch-driver.sh"))
            + Shell.stage(W + "/boot.staged", boot)
            + assets.text("oppopilot/wifi/install-commit.sh"));
  }

  private String owned() {
    return "[ -f \"$W/ready\" ] || fail 'Install/adopt the backend first'\n[ -f "
        + BOOT
        + " ] && [ \"$(sha "
        + BOOT
        + ")\" = \"$(cat \"$W/boot.sha\")\" ] || fail 'Boot helper changed externally; refusing"
        + " overwrite'\n";
  }

  /** Stage an app-version update without resetting choices, baselines, or the running driver. */
  public String updateBackend() throws Exception {
    return root.run(
        prefix()
            + owned()
            + "cp -p \"$W/runtime.sh\" \"$LOCK/runtime.previous\"\ncp -p "
            + BOOT
            + " \"$LOCK/boot.previous\"\n"
            + "cp \"$W/boot.sha\" \"$LOCK/sha.previous\"\n"
            + "ok=0\n"
            + "rollback_update() { if [ \"$ok\" = 0 ]; then cp -p \"$LOCK/runtime.previous\""
            + " \"$W/runtime.sh\" && cp -p \"$LOCK/boot.previous\" "
            + BOOT
            + " && cp \"$LOCK/sha.previous\" \"$W/boot.sha\" || return 1; fi; rm -rf \"$LOCK\"; }\n"
            + "trap rollback_update EXIT\n"
            + Shell.stage(W + "/runtime.next", assets.read("oppopilot/wifi/runtime.sh"))
            + Shell.stage(W + "/boot.next", assets.read("oppopilot/wifi/boot.sh"))
            + "chmod 700 \"$W/runtime.next\" \"$W/boot.next\"\n"
            + "mv \"$W/runtime.next\" \"$W/runtime.sh\"\n"
            + "mv \"$W/boot.next\" "
            + BOOT
            + "\nsha "
            + BOOT
            + " > \"$W/boot.sha\"\n"
            + "ok=1\n"
            + "echo 'Backend updated. Choices and backups preserved; running driver unchanged.'\n");
  }

  public String apply() throws Exception {
    return root.run(
        prefix()
            + owned()
            + "verify_driver\n"
            + "no_ini_overrides\n"
            + "stop_watchers\n"
            + "rm -f \"$W/disabled\"\n"
            + "touch \"$W/driver-enabled\"\n"
            + "swap_driver patched\n"
            + "nohup sh "
            + BOOT
            + " watch > \"$W/watcher-log\" 2>&1 < /dev/null &\n"
            + "echo 'Patched driver loaded; wlan0 verified. Network association is separate."
            + " Thermal choice is preserved.'\n",
        110);
  }

  public String thermal(boolean on) throws Exception {
    return root.run(
        prefix()
            + owned()
            + "[ ! -f \"$W/disabled\" ] || fail 'Backend is disabled'\n"
            + "[ -f \"$W/loaded-boot\" ] && cmp -s \"$W/loaded-boot\""
            + " /proc/sys/kernel/random/boot_id || fail 'Apply the staged backend before changing"
            + " live thermal settings'\n"
            + (on
                ? "touch \"$W/thermal-enabled\"\nthermal on || fail 'Thermal command rejected'\n"
                : "rm -f \"$W/thermal-enabled\"\n"
                    + "thermal off || fail 'Stock thermal command rejected; reload Wi-Fi firmware"
                    + " before claiming restoration'\n")
            + "echo 'Thermal command submitted. Firmware offers no verified threshold readback;"
            + " this is not measured confirmation.'\n");
  }

  public String disable() throws Exception {
    return root.run(
        prefix()
            + owned()
            + "touch \"$W/disabled\"\n"
            + "stop_watchers\n"
            + "echo 'Boot/runtime reapplication disabled. The currently loaded driver and last"
            + " thermal values remain until stock restore or reboot.'\n");
  }

  public String uninstall() throws Exception {
    return root.run(
        prefix()
            + owned()
            + "no_ini_overrides\n"
            + "touch \"$W/disabled\"\n"
            + "stop_watchers\n"
            + "# Driver reload clears firmware-only thermal values; do not leave a reapply loop.\n"
            + "swap_driver stock\n"
            + "rm "
            + BOOT
            + "\n"
            + "rm -f \"$W/ready\" \"$W/driver-enabled\" \"$W/thermal-enabled\"\n"
            + "rm -f \"$W/patched.ko\"\n"
            + "echo 'Custom backend uninstalled. Stock driver loaded and wlan0 verified. Original"
            + " legacy loader backup is retained outside service.d and will not auto-reinstall the"
            + " patch.'\n",
        110);
  }
}
