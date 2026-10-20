// SPDX-License-Identifier: GPL-3.0-only
package dev.mokomis.oppopilot.audio;

import android.content.Context;
import android.view.View;
import android.widget.*;
import dev.mokomis.oppopilot.core.*;
import java.util.*;

public final class AudioFeature implements Feature {
  public static final Fix LOW_LATENCY =
      new Fix(
          "audio.lowlatency",
          "Low-latency audio",
          "ColorOS only lets apps on its allowlists use Android's fast audio paths; everything"
              + " else gets extra delay.",
          "Android has two fast ways to play sound: the raw path (a fast mixer with small"
              + " buffers) and MMAP (the app writes almost directly to the audio hardware). On this"
              + " tablet the ColorOS audio policy only grants them to apps on two vendor"
              + " allowlists. Every other app goes through the normal buffered path, which adds"
              + " delay that you notice in game streaming and music apps.",
          "For each app you switch on, Ember adds it to both allowlists in an override of the"
              + " vendor policy. Every other entry is kept, including existing Punktfunk entries,"
              + " and the original file from before any audio manager is preserved so it can be"
              + " restored exactly.",
          "This makes an app eligible; the app still has to ask for a fast path itself. Saving"
              + " interrupts sound for a moment while audio restarts. Raw changes apply right"
              + " away; MMAP changes need a reboot.");

  public String id() {
    return "audio";
  }

  public String title() {
    return "Audio";
  }

  public String description() {
    return "Let the apps you choose use Android's low-latency audio paths.";
  }

  public int icon() {
    return R.drawable.op_ic_feature_audio;
  }

  public List<Fix> fixes() {
    return Collections.singletonList(LOW_LATENCY);
  }

  public List<DashboardControl> dashboard(Context c, FeatureHost h) {
    return Collections.singletonList(
        DashboardControl.link(
                "Low-latency audio", "Switched on per app; there's no global override.", "apps")
            .fixes(LOW_LATENCY));
  }

  public View createPage(Context c, FeatureHost h) {
    LinearLayout l = Views.page(c);
    AudioRepository repo = new AudioRepository(h.root());
    LinearLayout state = new LinearLayout(c);
    state.setOrientation(LinearLayout.VERTICAL);
    Runnable read =
        () ->
            h.task(
                "Reading audio policy",
                () -> {
                  repo.load();
                  return repo.description();
                },
                d -> {
                  state.removeAllViews();
                  boolean stock = d.startsWith("Stock");
                  Views.statusRow(
                      state, "Policy in use", null, stock ? "Stock" : "Ember override");
                  Views.caption(state, d + ".");
                });
    Views.header(l, title(), description(), read);
    LinearLayout card = Views.fixCard(l, LOW_LATENCY);
    card.addView(state);
    Views.primaryButton(Views.actions(card), "Choose apps", () -> h.openFeature("apps"));

    LinearLayout undo = Views.card(l);
    Views.title(undo, "Undo audio changes");
    Views.heading(undo, "Restore the original file");
    Views.body(
        undo,
        "Puts back the override exactly as it was before any audio manager changed it, removing"
            + " every per-app change. Refused if something else has edited the file since.");
    Views.dangerButton(
        Views.actions(undo),
        "Restore original…",
        () ->
            h.confirm(
                "Restore the original audio file?",
                "All per-app low-latency choices are undone. Sound stops for a moment while audio"
                    + " restarts; MMAP changes take effect after a reboot.",
                "Restore",
                () ->
                    h.task(
                        "Restoring original audio file",
                        () -> {
                          repo.load();
                          repo.restoreOriginal();
                          return "";
                        },
                        r -> {
                          h.message("Original restored. MMAP changes take effect after reboot.");
                          read.run();
                        })));
    Views.divider(undo);
    Views.heading(undo, "Return to stock audio");
    Views.body(
        undo,
        "Removes the override completely, but only if none existed before the first audio"
            + " manager. Your earlier Punktfunk override is protected and is never deleted.");
    Views.dangerButton(
        Views.actions(undo),
        "Return to stock…",
        () ->
            h.confirm(
                "Return to stock audio?",
                "The vendor policy is used again. Sound stops for a moment while audio restarts.",
                "Return to stock",
                () ->
                    h.task(
                        "Returning to stock audio",
                        () -> {
                          repo.load();
                          repo.restoreStock();
                          return "";
                        },
                        r -> {
                          h.message("Stock restored. MMAP changes take effect after reboot.");
                          read.run();
                        })));
    read.run();
    return Views.scroll(l);
  }
}
