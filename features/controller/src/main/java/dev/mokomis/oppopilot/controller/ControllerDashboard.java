// SPDX-License-Identifier: GPL-3.0-only
package dev.mokomis.oppopilot.controller;

import android.content.Context;
import dev.mokomis.oppopilot.core.*;
import java.util.*;

final class ControllerDashboard {
  static List<DashboardControl> read(Context c, FeatureHost h) throws Exception {
    ControllerRepository repo = new ControllerRepository(new AndroidAssets(c), h.root());
    String raw =
        h.root()
            .run(
                Shell.guard()
                    + "if [ -f /data/adb/oppopilot/controller/ready ]; then echo installed; else"
                    + " echo absent; fi\n"
                    + "count=0; foreign=0\n"
                    + "for p in $(pidof rumblebridged || true); do\n"
                    + "if [ \"$(readlink /proc/$p/exe)\" ="
                    + " /data/adb/oppopilot/controller/rumblebridged ]; then count=$((count+1));"
                    + " else foreign=1; fi\n"
                    + "done\n"
                    + "echo $count; echo $foreign\n");
    String[] v = raw.trim().split("\\n");
    boolean installed = v[0].equals("installed");
    Boolean running = v[2].equals("1") || Integer.parseInt(v[1]) > 1 ? null : v[1].equals("1");
    return Collections.singletonList(
        new DashboardControl(
            "Kishi rumble service",
            "Rumblebridge · running doesn't mean a Kishi is connected",
            installed ? "Installed" : "Not installed",
            running,
            "controller",
            "Ember's Rumblebridge service is installed if needed and started. Your settings are"
                + " kept. Reopen games if they lose the virtual controller.",
            "The Kishi is released, rumble stops and the service won't start at boot.",
            on -> {
              if (on) {
                if (!installed) repo.install();
                return repo.start();
              }
              return repo.stopService();
            })
            .fixes(ControllerFeature.RUMBLE));
  }
}
