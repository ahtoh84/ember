// SPDX-License-Identifier: GPL-3.0-only
package dev.mokomis.oppopilot.updates;

import android.content.Context;
import android.view.View;
import android.widget.*;
import dev.mokomis.oppopilot.core.*;
import java.util.*;

/**
 * Blocks ColorOS system (firmware) updates by disabling OPPO's update app. Ember's fixes, and a
 * temporary root, are tied to one firmware build; an OTA would replace it.
 */
public final class UpdatesFeature implements Feature {
  static final String OTA = "com.oplus.ota";
  static final String RECORD = "/data/adb/oppopilot/updates/disabled";

  static final Fix BLOCK =
      new Fix(
          "updates.block",
          "Block system updates",
          "A ColorOS update replaces the firmware build that Ember's fixes and the temporary root"
              + " depend on.",
          "Ember's Wi-Fi driver patch only fits one firmware build's driver, its hooks look for"
              + " that build's internal code, and the temporary root method may not survive an"
              + " update. ColorOS downloads and offers updates on its own.",
          "Disables OPPO's system update app (" + OTA + ") for your user with Android's package"
              + " manager, and checks it stayed disabled. Nothing is uninstalled. Turning this off"
              + " re-enables it.",
          "Security patches stop arriving while this is on. Apps from the store still update."
              + " Other OPPO updaters for apps, carrier settings and feature configs are left"
              + " alone.");

  public String id() {
    return "updates";
  }

  public String title() {
    return "System updates";
  }

  public String description() {
    return "Keep ColorOS on the firmware build Ember was made for.";
  }

  public int icon() {
    return R.drawable.op_ic_feature_updates;
  }

  public List<Fix> fixes() {
    return Collections.singletonList(BLOCK);
  }

  static PackageSwitch ota(RootExecutor root) {
    return new PackageSwitch(root, RECORD, OTA);
  }

  /** Blocks (disables the update app) or allows (re-enables it, however it was disabled). */
  static String set(RootExecutor root, boolean block) throws Exception {
    PackageSwitch s = ota(root);
    root.run(
        Shell.guard()
            + Shell.lock("updates")
            + (block ? s.disableScript() : s.enableScript(true))
            + "echo ok\n");
    return block
        ? "System updates blocked: the ColorOS update app is disabled."
        : "System updates allowed again: the ColorOS update app is enabled.";
  }

  public List<DashboardControl> dashboard(Context c, FeatureHost h) throws Exception {
    PackageSwitch.State s = ota(h.root()).read();
    String state = s.states.get(OTA);
    return Collections.singletonList(
        new DashboardControl(
                "Block system updates",
                "Keeps ColorOS on this firmware build",
                state.equals("absent") ? "Update app not found" : "ColorOS update app " + state,
                state.equals("absent") ? null : s.allDisabled(),
                "updates",
                "The ColorOS update app is disabled, so no system updates are offered or installed.",
                "The ColorOS update app is enabled again and can offer updates. Installing one would"
                    + " replace the firmware build Ember was made for.",
                on -> set(h.root(), on))
            .fixes(BLOCK));
  }

  public View createPage(Context c, FeatureHost h) {
    LinearLayout page = Views.page(c);
    LinearLayout state = new LinearLayout(c);
    state.setOrientation(LinearLayout.VERTICAL);
    Runnable[] read = new Runnable[1];
    read[0] =
        () -> h.task("Checking system updates", () -> ota(h.root()).read(), s -> render(state, s, h, read[0]));
    Views.header(page, title(), description(), read[0]);
    LinearLayout card = Views.fixCard(page, BLOCK);
    card.addView(state);
    read[0].run();
    return Views.scroll(page);
  }

  private static void render(LinearLayout box, PackageSwitch.State s, FeatureHost h, Runnable refresh) {
    box.removeAllViews();
    String state = s.states.get(OTA);
    if (state.equals("absent")) {
      Views.statusRow(box, "ColorOS update app", null, "Not installed");
      return;
    }
    boolean blocked = state.equals("disabled");
    Views.statusRow(box, "System updates", blocked ? Boolean.FALSE : Boolean.TRUE, blocked ? "Blocked" : "Allowed");
    if (blocked && !s.ours.contains(OTA))
      Views.caption(box, "The update app was disabled outside Ember. Allowing updates re-enables it.");
    Runnable change =
        () ->
            h.confirm(
                blocked ? "Allow system updates?" : "Block system updates?",
                blocked
                    ? "Re-enables the ColorOS update app. It may offer an update; installing one"
                        + " replaces the firmware build Ember's fixes and the Wi-Fi driver patch"
                        + " were made for."
                    : "Disables the ColorOS update app for your user. Security patches stop"
                        + " arriving until you allow updates again. Nothing is uninstalled.",
                blocked ? "Allow" : "Block",
                () -> h.task(blocked ? "Allowing updates" : "Blocking updates", () -> set(h.root(), !blocked), r -> {
                  h.message(r);
                  refresh.run();
                }));
    if (blocked) Views.button(Views.actions(box), "Allow updates…", change);
    else Views.primaryButton(Views.actions(box), "Block updates…", change);
  }
}
