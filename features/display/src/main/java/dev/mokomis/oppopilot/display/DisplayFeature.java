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
          "Needs Zygisk Next and Vector, with Ember enabled for System Framework, and a KernelSU"
              + " soft reboot. Never enable the old Refresh Manager hook at the same time. This sets the"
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
                + "Soft reboot when KernelSU asks, then open Ember again.",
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
                + "Soft reboot, then open Ember again. Vector has no app icon: its settings open from"
                + " the Vector notification it shows after the soft reboot.",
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
                + " settings. If there isn't one, soft reboot once after installing Vector.\n"
                + "Go to Modules → Ember, turn it on and tick System Framework (and System UI, System"
                + " Launcher and Google if you use Google Integrations).\n"
                + "If OPD2515 Refresh Manager is listed there, turn it off.\n"
                + "Do a soft reboot (Ember's side bar, or KernelSU → Reboot → Soft reboot), then open"
                + " Ember again.",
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

  private static void renderAnimation(
      LinearLayout box, Map<String, String> scales, DisplayRepository repo, FeatureHost h, Runnable reload) {
    box.removeAllViews();
    Set<String> distinct = new HashSet<>();
    for (String v : scales.values()) distinct.add(String.valueOf(Float.parseFloat(v)));
    String current = distinct.size() == 1 ? scales.values().iterator().next() : null;
    Views.statusRow(
        box,
        "Current scale",
        null,
        current == null ? "Mixed: " + String.join(" / ", scales.values()) : current + "×");
    LinearLayout row = Views.actions(box);
    for (String scale : DisplayRepository.ANIMATION_SCALES) {
      boolean on = current != null && Float.parseFloat(current) == Float.parseFloat(scale);
      String label = scale.equals("0") ? "Off" : scale + "×";
      Runnable pick =
          () ->
              h.task(
                  "Setting animation speed",
                  () -> repo.setAnimationScale(scale),
                  r -> {
                    h.message(r);
                    reload.run();
                  });
      if (on) Views.primaryButton(row, "✓ " + label, pick);
      else Views.button(row, label, pick);
    }
    Views.caption(
        box,
        "At 0.25× or lower the Circle to Search hold animation finishes early; set Hold time on"
            + " Google Integrations to match.");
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
            + "2.  Turn on Ember with System Framework in its scope (Google Integrations adds more).\n"
            + "3.  Soft reboot when convenient, then open an app you've set and check its rate.");
    Views.callout(
        setup,
        Views.Tone.WARNING,
        null,
        "Never run both refresh hooks together. Ember doesn't change Vector's settings or"
            + " reboot for you; soft reboot from the side bar when you're ready.");

    LinearLayout anim = Views.card(l);
    Views.title(anim, "Animation speed");
    Views.body(
        anim,
        "Android's window, transition and animator scales (also in Developer options). Lower is"
            + " snappier. Applies straight away, no soft reboot. ColorOS can reset them when some"
            + " display or performance settings change; check here if animations slow down again.");
    LinearLayout animState = new LinearLayout(c);
    animState.setOrientation(LinearLayout.VERTICAL);
    anim.addView(animState);
    Runnable[] readAnim = new Runnable[1];
    readAnim[0] =
        () ->
            h.task(
                "Reading animation speed",
                repo::animationScales,
                scales -> renderAnimation(animState, scales, repo, h, readAnim[0]));
    readAnim[0].run();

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
