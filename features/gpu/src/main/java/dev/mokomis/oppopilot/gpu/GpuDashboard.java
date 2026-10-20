// SPDX-License-Identifier: GPL-3.0-only
package dev.mokomis.oppopilot.gpu;

import android.content.Context;
import dev.mokomis.oppopilot.core.*;
import java.util.*;

final class GpuDashboard {
  static List<DashboardControl> read(Context c, FeatureHost h) throws Exception {
    GpuRepository repo = new GpuRepository(h.root(), new AndroidAssets(c));
    String raw =
        h.root()
            .run(
                Shell.guard()
                    + "cat /sys/class/kgsl/kgsl-3d0/gmu/dcvs_tunables/min_freq_mhz\n"
                    + "if [ -f /data/adb/service.d/oppopilot-gpu.sh ] && [ -f"
                    + " /data/adb/oppopilot/gpu/startup-mhz ]; then echo yes; else echo no; fi\n");
    String[] values = raw.trim().split("\\n");
    int floor = Integer.parseInt(values[0].trim());
    boolean startup = values.length > 1 && values[1].trim().equals("yes");
    return Arrays.asList(
        new DashboardControl(
            "GPU clock floor",
            "Minimum clock: " + (floor == -1 ? "automatic (stock)" : floor + " MHz"),
            "Uses more power and heat while on",
            floor != -1,
            "gpu",
            "Sets a 1025 MHz minimum clock for every app and turns off power collapse between"
                + " frames. Uses more power and heat. Resets at reboot unless apply-at-startup is on."
                + " Other floors are on the GPU page.",
            "The GPU goes back to automatic clocks with power collapse enabled. Apply-at-startup"
                + " is turned off too.",
            on -> repo.set(on ? 1025 : -1))
            .fixes(GpuFeature.FLOOR),
        new DashboardControl(
            "GPU floor at startup",
            "Reapply the current floor after every reboot",
            floor == -1 ? "Set a floor first" : "Uses " + floor + " MHz",
            startup,
            "gpu",
            "The current floor is reapplied to every app after future boots. Turn off the old GPU"
                + " app's startup option first. Nothing is rebooted now.",
            "Only Ember's startup helper is removed. The current GPU settings stay as they"
                + " are.",
            floor == -1 && !startup ? null : repo::configureStartup));
  }
}
