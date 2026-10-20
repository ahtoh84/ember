// SPDX-License-Identifier: GPL-3.0-only
package dev.mokomis.oppopilot;

import android.app.*;
import android.content.Context;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import dev.mokomis.oppopilot.core.*;
import dev.mokomis.oppopilot.core.R.color;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

/** Navigation and operation hosting only. Device behavior lives in feature modules. */
public final class MainActivity extends Activity implements FeatureHost {
  private final RootExecutor root = new RootExecutor();
  private final ExecutorService worker = Executors.newSingleThreadExecutor();
  private final List<Feature> features = FeatureRegistry.all();
  private final List<NavItem> navigation = new ArrayList<>();
  private FrameLayout frame, content, shield;
  private TextView operation;
  /** The setup checklist while it is on screen, so it can re-check when the user comes back. */
  private SetupChecklist setup;
  private boolean busy;
  private int selected;

  @Override
  protected void attachBaseContext(Context base) {
    super.attachBaseContext(base);
    applyOverrideConfiguration(ThemePreference.override(base));
  }

  @Override
  public void onCreate(Bundle state) {
    super.onCreate(state);
    selected = state == null ? 0 : Math.min(state.getInt("page", 0), features.size() - 1);
    frame = new FrameLayout(this);
    frame.setBackgroundColor(ink(color.op_background));
    frame.setOnApplyWindowInsetsListener(
        (v, insets) -> {
          android.graphics.Insets b =
              insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
          v.setPadding(b.left, b.top, b.right, b.bottom);
          return insets;
        });
    setContentView(frame);
    if (SetupChecklist.needed(this)) showSetup();
    else showMain();
  }

  /** Shows the read-only setup checklist; Proceed returns to the main screens. */
  void showSetup() {
    if (busy) return;
    frame.removeAllViews();
    navigation.clear();
    setup = new SetupChecklist(this, root, worker, features, this::showMain);
    frame.addView(setup.view(), new FrameLayout.LayoutParams(-1, -1));
  }

  @Override
  protected void onPause() {
    super.onPause();
    if (setup != null) setup.left();
  }

  @Override
  protected void onResume() {
    super.onResume();
    if (setup != null) setup.returned();
  }

  private void showMain() {
    setup = null;
    frame.removeAllViews();
    navigation.clear();
    boolean wide = Views.wide(this);
    LinearLayout shell = new LinearLayout(this);
    shell.setOrientation(wide ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
    content = new FrameLayout(this);
    if (wide) {
      shell.addView(rail(), new LinearLayout.LayoutParams(Views.dp(this, 100), -1));
      View edge = new View(this);
      edge.setBackgroundColor(ink(color.op_outline));
      shell.addView(edge, new LinearLayout.LayoutParams(Math.max(1, Views.dp(this, 1)), -1));
      shell.addView(content, new LinearLayout.LayoutParams(0, -1, 1));
    } else {
      shell.addView(topBar());
      shell.addView(tabs());
      shell.addView(content, new LinearLayout.LayoutParams(-1, 0, 1));
    }
    frame.addView(shell, new FrameLayout.LayoutParams(-1, -1));
    frame.addView(shield(), new FrameLayout.LayoutParams(-1, -1));
    render();
  }

  private int ink(int res) {
    return getColor(res);
  }

  // ---- Navigation ----

  private View rail() {
    LinearLayout rail = new LinearLayout(this);
    rail.setOrientation(LinearLayout.VERTICAL);
    rail.setGravity(Gravity.CENTER_HORIZONTAL);
    rail.setPadding(0, Views.dp(this, 16), 0, Views.dp(this, 12));
    ImageView logo = new ImageView(this);
    logo.setImageResource(R.drawable.ic_ember);
    logo.setContentDescription("Ember");
    LinearLayout.LayoutParams lp =
        new LinearLayout.LayoutParams(Views.dp(this, 40), Views.dp(this, 40));
    lp.setMargins(0, 0, 0, Views.dp(this, 16));
    rail.addView(logo, lp);
    LinearLayout items = new LinearLayout(this);
    items.setOrientation(LinearLayout.VERTICAL);
    for (int i = 0; i < features.size(); i++) items.addView(navItem(i, true));
    ScrollView scroll = new ScrollView(this);
    scroll.setVerticalScrollBarEnabled(false);
    scroll.addView(items);
    rail.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
    rail.addView(themeToggle());
    return rail;
  }

  private View topBar() {
    LinearLayout bar = new LinearLayout(this);
    bar.setGravity(Gravity.CENTER_VERTICAL);
    bar.setPadding(Views.dp(this, 16), Views.dp(this, 6), Views.dp(this, 4), 0);
    ImageView logo = new ImageView(this);
    logo.setImageResource(R.drawable.ic_ember);
    LinearLayout.LayoutParams lp =
        new LinearLayout.LayoutParams(Views.dp(this, 28), Views.dp(this, 28));
    lp.setMargins(0, 0, Views.dp(this, 10), 0);
    bar.addView(logo, lp);
    TextView brand = new TextView(this);
    brand.setText("Ember");
    brand.setTextSize(Views.TITLE);
    brand.setTypeface(Views.medium());
    brand.setTextColor(ink(color.op_text));
    bar.addView(brand, new LinearLayout.LayoutParams(0, -2, 1));
    bar.addView(themeToggle());
    return bar;
  }

  private View tabs() {
    HorizontalScrollView scroll = new HorizontalScrollView(this);
    scroll.setHorizontalScrollBarEnabled(false);
    LinearLayout row = new LinearLayout(this);
    row.setPadding(Views.dp(this, 12), Views.dp(this, 4), Views.dp(this, 12), Views.dp(this, 8));
    for (int i = 0; i < features.size(); i++) row.addView(navItem(i, false));
    scroll.addView(row);
    return scroll;
  }

  private View themeToggle() {
    boolean dark = ThemePreference.dark(this);
    return Views.iconButton(
        this,
        dark ? dev.mokomis.oppopilot.core.R.drawable.op_ic_light_mode : dev.mokomis.oppopilot.core.R.drawable.op_ic_dark_mode,
        dark ? "Switch to light theme" : "Switch to dark theme",
        () -> {
          if (busy) return;
          ThemePreference.setDark(this, !dark);
          recreate();
        });
  }

  /** Rail item (icon above label) on tablets, chip (icon beside label) on phones. */
  private View navItem(int page, boolean rail) {
    Feature feature = features.get(page);
    LinearLayout item = new LinearLayout(this);
    item.setOrientation(rail ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
    item.setGravity(Gravity.CENTER);
    ImageView icon = new ImageView(this);
    icon.setImageResource(feature.icon() != 0 ? feature.icon() : dev.mokomis.oppopilot.core.R.drawable.op_ic_info);
    TextView label = new TextView(this);
    label.setText(feature.title());
    label.setTextSize(rail ? 12 : 14);
    label.setGravity(Gravity.CENTER);
    label.setMaxLines(2);
    LinearLayout.LayoutParams ip;
    if (rail) {
      FrameLayout indicator = new FrameLayout(this);
      indicator.addView(
          icon,
          new FrameLayout.LayoutParams(Views.dp(this, 24), Views.dp(this, 24), Gravity.CENTER));
      item.addView(
          indicator, new LinearLayout.LayoutParams(Views.dp(this, 56), Views.dp(this, 32)));
      label.setPadding(Views.dp(this, 4), Views.dp(this, 4), Views.dp(this, 4), 0);
      item.addView(label, new LinearLayout.LayoutParams(-1, -2));
      item.setPadding(0, Views.dp(this, 6), 0, Views.dp(this, 6));
      ip = new LinearLayout.LayoutParams(-1, -2);
      ip.setMargins(0, Views.dp(this, 2), 0, Views.dp(this, 2));
      navigation.add(new NavItem(item, indicator, icon, label));
    } else {
      item.addView(icon, new LinearLayout.LayoutParams(Views.dp(this, 18), Views.dp(this, 18)));
      label.setPadding(Views.dp(this, 8), 0, 0, 0);
      item.addView(label);
      item.setPadding(Views.dp(this, 14), 0, Views.dp(this, 16), 0);
      ip = new LinearLayout.LayoutParams(-2, Views.dp(this, 40));
      ip.setMargins(0, 0, Views.dp(this, 8), 0);
      navigation.add(new NavItem(item, item, icon, label));
    }
    item.setLayoutParams(ip);
    item.setContentDescription(feature.title());
    item.setOnClickListener(
        v -> {
          if (!busy && selected != page) {
            selected = page;
            render();
          }
        });
    return item;
  }

  private static final class NavItem {
    final View item, indicator;
    final ImageView icon;
    final TextView label;

    NavItem(View item, View indicator, ImageView icon, TextView label) {
      this.item = item;
      this.indicator = indicator;
      this.icon = icon;
      this.label = label;
    }
  }

  private void render() {
    for (int i = 0; i < navigation.size(); i++) {
      NavItem nav = navigation.get(i);
      boolean on = i == selected;
      boolean chip = nav.indicator == nav.item;
      int fill =
          on ? ink(color.op_primary_container) : chip ? ink(color.op_surface_high) : 0;
      nav.indicator.setBackground(Views.rounded(this, fill, chip ? 20 : 16));
      ColorStateList ripple = ColorStateList.valueOf(ink(color.op_outline));
      if (chip)
        nav.item.setForeground(
            new android.graphics.drawable.RippleDrawable(
                ripple, null, Views.rounded(this, 0xffffffff, 20)));
      else
        nav.item.setBackground(
            new android.graphics.drawable.RippleDrawable(
                ripple, null, Views.rounded(this, 0xffffffff, 16)));
      nav.icon.setImageTintList(
          ColorStateList.valueOf(
              ink(on ? color.op_on_primary_container : color.op_text_secondary)));
      int text =
          !on ? color.op_text_secondary : chip ? color.op_on_primary_container : color.op_text;
      nav.label.setTextColor(ink(text));
      nav.label.setTypeface(on ? Views.medium() : android.graphics.Typeface.DEFAULT);
      nav.item.setSelected(on);
    }
    content.removeAllViews();
    content.addView(features.get(selected).createPage(this, this));
  }

  public void openFeature(String id) {
    if (busy) return;
    for (int i = 0; i < features.size(); i++) {
      if (features.get(i).id().equals(id)) {
        selected = i;
        render();
        return;
      }
    }
  }

  // ---- Operations ----

  private View shield() {
    shield = new FrameLayout(this);
    shield.setBackgroundColor(ink(color.op_scrim));
    shield.setClickable(true);
    shield.setFocusable(true);
    LinearLayout card = new LinearLayout(this);
    card.setOrientation(LinearLayout.VERTICAL);
    card.setGravity(Gravity.CENTER_HORIZONTAL);
    card.setBackground(Views.rounded(this, ink(color.op_surface_high), 24));
    card.setPadding(
        Views.dp(this, 28), Views.dp(this, 24), Views.dp(this, 28), Views.dp(this, 22));
    ProgressBar progress = new ProgressBar(this);
    progress.setIndeterminateTintList(ColorStateList.valueOf(ink(color.op_primary)));
    card.addView(progress, new LinearLayout.LayoutParams(Views.dp(this, 44), Views.dp(this, 44)));
    operation = new TextView(this);
    operation.setTextSize(Views.HEADING);
    operation.setTypeface(Views.medium());
    operation.setTextColor(ink(color.op_text));
    operation.setGravity(Gravity.CENTER);
    operation.setPadding(0, Views.dp(this, 16), 0, Views.dp(this, 4));
    operation.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
    card.addView(operation);
    TextView hint = new TextView(this);
    hint.setText("Keep Ember open until this finishes.");
    hint.setTextSize(Views.CAPTION);
    hint.setTextColor(ink(color.op_text_muted));
    hint.setGravity(Gravity.CENTER);
    card.addView(hint);
    shield.addView(card, new FrameLayout.LayoutParams(Views.dp(this, 300), -2, Gravity.CENTER));
    shield.setVisibility(View.GONE);
    return shield;
  }

  private void setBusy(boolean value) {
    busy = value;
    for (NavItem nav : navigation) {
      nav.item.setEnabled(!value);
      nav.item.setAlpha(value ? 0.5f : 1f);
    }
    shield.setVisibility(value ? View.VISIBLE : View.GONE);
  }

  public RootExecutor root() {
    return root;
  }

  public <T> void task(String label, Callable<T> work, Consumer<T> done) {
    if (busy) return;
    setBusy(true);
    operation.setText(label + "…");
    worker.execute(
        () -> {
          try {
            T result = work.call();
            record(label, "completed");
            runOnUiThread(
                () -> {
                  if (isDestroyed()) return;
                  setBusy(false);
                  done.accept(result);
                });
          } catch (Exception e) {
            record(label, "failed");
            runOnUiThread(
                () -> {
                  if (isDestroyed()) return;
                  setBusy(false);
                  String reason = e.getMessage() == null ? e.toString() : e.getMessage();
                  new AlertDialog.Builder(this)
                      .setTitle("Couldn't finish: " + label)
                      .setMessage(
                          reason
                              + "\n\nRefresh the page to see the current state before trying"
                              + " again. If a driver or service change was interrupted, open"
                              + " Recovery first.")
                      .setPositiveButton("OK", null)
                      .show();
                });
          }
        });
  }

  private void record(String label, String outcome) {
    android.content.SharedPreferences prefs = getSharedPreferences("operations", MODE_PRIVATE);
    String prior = prefs.getString("history", "");
    String entry =
        new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(new Date())
            + " · "
            + label
            + " · "
            + outcome
            + "\n";
    String history = entry + prior;
    prefs
        .edit()
        .putString("history", history.substring(0, Math.min(history.length(), 6000)))
        .apply();
  }

  public void confirm(String title, String message, String action, Runnable run) {
    if (!busy)
      new AlertDialog.Builder(this)
          .setTitle(title)
          .setMessage(message)
          .setNegativeButton("Cancel", null)
          .setPositiveButton(action, (d, w) -> run.run())
          .show();
  }

  public void showApp(String pkg) {
    android.content.Intent intent = getPackageManager().getLaunchIntentForPackage(pkg);
    if (intent != null) startActivity(intent);
    else message("App is not available to launch.");
  }

  public void message(String text) {
    Toast.makeText(this, text, Toast.LENGTH_LONG).show();
  }

  @Override
  protected void onSaveInstanceState(Bundle state) {
    state.putInt("page", selected);
    super.onSaveInstanceState(state);
  }

  @Override
  protected void onDestroy() {
    worker.shutdown();
    super.onDestroy();
  }
}
