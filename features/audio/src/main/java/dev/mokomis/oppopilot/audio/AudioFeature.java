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

  public static final Fix LHDC =
      new Fix(
          "audio.lhdc",
          "LHDC for your Bluetooth headphones",
          "ColorOS only offers the LHDC codec to headphones on its own list, so others fall back to"
              + " a lower-quality codec.",
          "ColorOS's Bluetooth stack enables LHDC v3 only for devices whose address appears in the"
              + " [OplusA2dpEnableLhdcV3Codec] section of its interop list. Headphones that"
              + " support LHDC but aren't listed connect with AAC or SBC instead.",
          "Ember rebuilds the interop list from the stock file with the address prefixes you choose"
              + " (the first three bytes, which identify the maker), and mounts it over the stock"
              + " file. Nothing on the system partition is modified. It's applied when you save,"
              + " and again at startup by a small helper.",
          "A prefix covers every device from that maker that uses it. The headphones must support"
              + " LHDC themselves. Turn Bluetooth off and on after saving; check the codec in"
              + " Developer options while connected. Audio quality hasn't been measured.");

  public String id() {
    return "audio";
  }

  public String title() {
    return "Audio";
  }

  public String description() {
    return "Low-latency audio paths for the apps you choose, and LHDC for your headphones.";
  }

  public int icon() {
    return R.drawable.op_ic_feature_audio;
  }

  public List<Fix> fixes() {
    return Arrays.asList(LOW_LATENCY, LHDC);
  }

  public List<DashboardControl> dashboard(Context c, FeatureHost h) {
    return Arrays.asList(
        DashboardControl.link(
                "Low-latency audio", "Switched on per app; there's no global override.", "apps")
            .fixes(LOW_LATENCY),
        new DashboardControl(
                "LHDC allowlist",
                "Chosen Bluetooth headphones, set on the Audio page",
                "Per-device list",
                null,
                "audio",
                "",
                "",
                null)
            .fixes(LHDC));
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

    LhdcSection.add(l, c, h);

    LinearLayout undo = Views.card(l);
    Views.title(undo, "Undo low-latency audio changes");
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
