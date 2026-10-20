// SPDX-License-Identifier: GPL-3.0-only
package dev.mokomis.oppopilot.display;

import android.content.Context;
import android.view.View;
import android.widget.*;
import dev.mokomis.oppopilot.core.*;
import java.util.*;

public final class DisplayFeature implements Feature {
  public static final Fix REFRESH =
      new Fix(
          "display.refresh",
          "Per-app refresh rate",
          "ColorOS picks each app's refresh rate itself, and there's no setting to choose it per"
              + " app.",
          "The panel can run at 60, 120 or 144 Hz, but ColorOS's display service decides the rate"
              + " for each app on its own. Games and streaming apps can end up at a lower rate"
              + " than the panel supports, or switch rates unexpectedly, and ColorOS has no"
              + " per-app control.",
          "A small hook loaded into Android's system framework (through Vector) reads the rate you"
              + " pick for each app and requests that display mode while the app is in the"
              + " foreground. Choices are stored in the same system properties the older Refresh"
              + " Manager used, so existing choices carry over.",
          "Needs Zygisk Next and Vector, with Ember enabled for System Framework only, and a"
              + " reboot. Never enable the old Refresh Manager hook at the same time. This sets the"
              + " screen's refresh rate, not the frame rate the app renders.");

  public String id() {
    return "display";
  }

  public String title() {
    return "Display";
  }

  public String description() {
    return "Choose the screen refresh rate for each app.";
  }

  public int icon() {
    return R.drawable.op_ic_feature_display;
  }

  public List<Fix> fixes() {
    return Collections.singletonList(REFRESH);
  }

  public List<Requirement> requirements() {
    return Arrays.asList(
        new Requirement(
            "display.zygisknext",
            false,
            "Zygisk Next",
            "Lets modules such as Vector load code into Android's system processes. KernelSU"
                + " doesn't include this itself.",
            "Tap Download Zygisk Next and save the zip.\n"
                + "Tap Open KernelSU, go to Modules → Install from storage and pick the zip.\n"
                + "Reboot when KernelSU asks, then open Ember again.",
            "Download Zygisk Next",
            "https://github.com/Dr-TSNG/ZygiskNext/releases",
            "me.weishu.kernelsu",
            (c, root) -> Requirement.module(root, "zygisksu", "Zygisk Next")),
        new Requirement(
            "display.vector",
            false,
            "Vector",
            "The Xposed framework that loads Ember's per-app refresh rate hook into the system"
                + " framework. Formerly called LSPosed.",
            "Tap Download Vector and save the release zip.\n"
                + "Tap Open KernelSU, go to Modules → Install from storage and pick the zip.\n"
                + "Reboot, then open Ember again. Vector has no app icon: its settings open from"
                + " the Vector notification it shows after the reboot.",
            "Download Vector",
            "https://github.com/JingMatrix/Vector/releases",
            "me.weishu.kernelsu",
            (c, root) -> Requirement.module(root, "zygisk_vector", "Vector")),
        new Requirement(
            "display.hook",
            false,
            "Ember turned on in Vector",
            "Vector only loads modules you turn on, and only into the processes you choose.",
            "Tap Show Vector's notification, then tap the Vector notification to open its"
                + " settings. If there isn't one, reboot once after installing Vector.\n"
                + "Go to Modules → Ember, turn it on and tick only System Framework.\n"
                + "If OPD2515 Refresh Manager is listed there, turn it off.\n"
                + "Reboot, then open Ember again.",
            null,
            null,
            null,
            "Show Vector's notification",
            // Vector has no launcher icon; its settings only open from its notification.
            (c, root) -> root.run(Shell.guard() + "cmd statusbar expand-notifications\n"),
            (c, root) -> new DisplayRepository(root).hookStatus()));
  }

  public List<DashboardControl> dashboard(Context c, FeatureHost h) {
    return Collections.singletonList(
        DashboardControl.link(
                "Per-app refresh rate", "Adaptive, 60, 120 or 144 Hz, chosen per app.", "apps")
            .fixes(REFRESH));
  }

  public View createPage(Context c, FeatureHost h) {
    LinearLayout l = Views.page(c);
    DisplayRepository repo = new DisplayRepository(h.root());
    TextView[] status = new TextView[1];
    Runnable read =
        () -> h.task("Reading display state", repo::inspect, out -> status[0].setText(out.trim()));
    Views.header(l, title(), description(), read);
    LinearLayout card = Views.fixCard(l, REFRESH);
    Views.primaryButton(Views.actions(card), "Choose apps", () -> h.openFeature("apps"));

    LinearLayout setup = Views.card(l);
    Views.title(setup, "One-time setup");
    Views.body(
        setup,
        "1.  In Vector, turn off OPD2515 Refresh Manager if it's installed.\n"
            + "2.  Turn on Ember, with only System Framework selected as its scope.\n"
            + "3.  Reboot when convenient, then open an app you've set and check its rate.");
    Views.callout(
        setup,
        Views.Tone.WARNING,
        null,
        "Never run both refresh hooks together. Ember doesn't change Vector's settings or"
            + " reboot for you.");

    LinearLayout state = Views.card(l);
    Views.title(state, "What's running now");
    Views.body(
        state,
        "Installed modules and the display's current mode. A module being present doesn't prove"
            + " the hook loaded; compare the active rate with an app you've set.");
    status[0] = Views.output(state, "Not read yet.");
    read.run();
    return Views.scroll(l);
  }
}
