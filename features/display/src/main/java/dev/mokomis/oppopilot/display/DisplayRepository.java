// SPDX-License-Identifier: GPL-3.0-only
package dev.mokomis.oppopilot.display;

import dev.mokomis.oppopilot.core.*;
import java.util.*;
import java.util.regex.*;

public final class DisplayRepository {
  private final RootExecutor root;

  public DisplayRepository(RootExecutor root) {
    this.root = root;
  }

  public Map<String, Integer> read() throws Exception {
    String out = root.run(Shell.guard() + "getprop | grep '^\\[persist.opdrr\\.' || true\n");
    Map<String, Integer> result = new HashMap<>();
    for (String line : out.split("\n")) {
      int end = line.indexOf(']');
      int value = line.lastIndexOf('[');
      if (end > 0 && value > end)
        try {
          result.put(
              line.substring(1, end),
              Integer.parseInt(line.substring(value + 1, line.length() - 1)));
        } catch (NumberFormatException ignored) {
        }
    }
    return result;
  }

  public void set(String pkg, int mode, Collection<String> packages) throws Exception {
    Shell.packageName(pkg);
    if (mode != 0 && mode != 2 && mode != 3 && mode != 4)
      throw new IllegalArgumentException("Unsupported refresh policy");
    String key = RefreshRuleKey.propertyFor(pkg);
    for (String other : packages)
      if (!other.equals(pkg) && RefreshRuleKey.propertyFor(other).equals(key))
        throw new IllegalStateException(
            "Legacy refresh-key collision with " + other + ". No rule was changed.");
    root.run(
        Shell.guard()
            + Shell.lock("display")
            + "old=$(getprop "
            + key
            + ")\nsetprop "
            + key
            + " "
            + mode
            + "\n[ \"$(getprop "
            + key
            + ")\" = "
            + mode
            + " ] || { setprop "
            + key
            + " \"$old\"; fail 'Property write failed'; }\nservice call oplusscreenmode 12 s16 "
            + Shell.quote(pkg)
            + " i32 "
            + mode
            + " >/dev/null || echo 'Refresh request saved; service refresh unavailable'\n"
            + "echo 'Policy saved. An active Vector hook is required.'\n");
  }

  public String inspect() throws Exception {
    return root.run(
        Shell.guard()
            + "echo 'Vector/Zygisk modules (presence is not proof the hook loaded):'\n"
            + "ls /data/adb/modules 2>/dev/null || true\n"
            + "echo '\n"
            + "Observed display:'\n"
            + "dumpsys display | grep -E 'mActiveModeId=|mActiveRenderFrameRate=' | head -8\n");
  }

  /** Android's three animation scales (Developer options), in the order they are shown. */
  public static final String[] ANIMATION_KEYS = {
    "window_animation_scale", "transition_animation_scale", "animator_duration_scale"
  };

  /** Scales Ember offers: normal, half, quarter and off. */
  public static final String[] ANIMATION_SCALES = {"1.0", "0.5", "0.25", "0"};

  /** Current value of each scale ("1.0" when unset), keyed like {@link #ANIMATION_KEYS}. */
  public Map<String, String> animationScales() throws Exception {
    StringBuilder script = new StringBuilder(Shell.guard());
    for (String k : ANIMATION_KEYS)
      script.append("echo \"").append(k).append("=$(settings get global ").append(k).append(")\"\n");
    return parseScales(root.run(script.toString()));
  }

  static Map<String, String> parseScales(String out) {
    Map<String, String> result = new LinkedHashMap<>();
    for (String k : ANIMATION_KEYS) result.put(k, "1.0");
    for (String line : out.split("\n")) {
      int eq = line.indexOf('=');
      if (eq < 0) continue;
      String k = line.substring(0, eq).trim(), v = line.substring(eq + 1).trim();
      if (result.containsKey(k) && v.matches("\\d+(\\.\\d+)?")) result.put(k, v);
    }
    return result;
  }

  /** Sets all three scales to one of {@link #ANIMATION_SCALES}, each read back. */
  public String setAnimationScale(String scale) throws Exception {
    if (!Arrays.asList(ANIMATION_SCALES).contains(scale))
      throw new IllegalArgumentException("Unsupported animation scale");
    StringBuilder script = new StringBuilder(Shell.guard());
    for (String k : ANIMATION_KEYS)
      script
          .append("settings put global ").append(k).append(' ').append(scale).append('\n')
          .append("v=$(settings get global ").append(k).append(")\n")
          .append("awk -v a=\"$v\" -v b=").append(scale)
          .append(" 'BEGIN { exit !(a + 0 == b + 0) }' || fail 'Could not set ").append(k).append("'\n");
    root.run(script.append("echo ok\n").toString());
    return "Animations set to " + scale + "×.";
  }

  private static final String PACKAGE = "dev.mokomis.oppopilot";
  private static final String LEGACY_HOOK = "dev.opd2515.refreshmanager";

  /**
   * Whether Vector has Ember's hook loaded, as far as a read-only look can tell. Logcat's main
   * buffer on this tablet rolls over within a minute of boot, so Vector's own log, which lasts the
   * whole boot, is read too. Vector's settings are only asked for when the log doesn't settle it,
   * since each question starts a Java runtime.
   */
  public CheckResult hookStatus() throws Exception {
    return parseHookStatus(
        root.run(
            Shell.guard()
                + "HOOK='OppoPilotRefresh|dev\\.mokomis\\.oppopilot|refresh policy hook'\n"
                + "LC=$(logcat -d -s OppoPilotRefresh:I VectorContext:I 2>/dev/null"
                + " | grep -E \"$HOOK\" | tail -n 20 || true)\n"
                + "printf '@@logcat\\n%s\\n' \"$LC\"\n"
                // Vector's `cli` wrapper prefers /data/local/tmp/daemon.apk, which anything with
                // adb shell can write; run the module's own daemon instead.
                + "APK=/data/adb/modules/zygisk_vector/daemon.apk\n"
                + "[ -f \"$APK\" ] || exit 0\n"
                + "vcli() { /system/bin/app_process -Djava.class.path=\"$APK\" /system/bin"
                + " --nice-name=VectorCli org.matrix.vector.daemon.Cli \"$@\" 2>/dev/null || true;"
                + " }\n"
                + "VL=$(vcli log cat | grep -E \"$HOOK\" | tail -n 40 || true)\n"
                + "printf '@@vectorlog\\n%s\\n' \"$VL\"\n"
                + "case \"$LC$VL\" in\n"
                + "*'Per-app refresh policy hook installed'*) SCOPE=0 ;;\n"
                + "*'Unable to install refresh policy hook'*) exit 0 ;;\n"
                + "*) SCOPE=1 ;;\n"
                + "esac\n"
                + "echo @@modules\n"
                + "vcli --json modules ls\n"
                + "[ \"$SCOPE\" = 0 ] || { echo @@scope; vcli --json scope ls "
                + PACKAGE
                + "; }\n"));
  }

  public static CheckResult parseHookStatus(String out) {
    Map<String, List<String>> sections = new HashMap<>();
    List<String> current = null;
    for (String line : out.split("\n")) {
      line = line.trim();
      if (line.startsWith("@@")) sections.put(line.substring(2), current = new ArrayList<>());
      else if (current != null && !line.isEmpty()) current.add(line);
    }
    List<String> hookLines = new ArrayList<>();
    hookLines.addAll(sections.getOrDefault("logcat", Collections.emptyList()));
    hookLines.addAll(sections.getOrDefault("vectorlog", Collections.emptyList()));
    Map<String, String> modules = listing(sections.get("modules"), "PACKAGE", "STATUS");
    boolean legacyOn = modules != null && "enabled".equals(modules.get(LEGACY_HOOK));

    // Once installed, the hook stays for the whole boot; an earlier failed attempt with another
    // class loader doesn't undo it.
    if (anyContains(hookLines, "Per-app refresh policy hook installed"))
      return legacyOn
          ? CheckResult.missing(
              "Ember's hook is loaded, but OPD2515 Refresh Manager is also turned on in Vector."
                  + " Turn it off and soft reboot.")
          : CheckResult.met("Ember's hook loaded since the last soft reboot.");
    if (anyContains(hookLines, "Unable to install refresh policy hook"))
      return CheckResult.missing(
          "Ember's hook loaded but couldn't attach. This firmware may not be supported.");

    if (modules == null)
      return CheckResult.unknown(
          "Couldn't ask Vector, and there's no sign of Ember's hook in the recent system log. Turn"
              + " it on in Vector and soft reboot.");
    String ember = modules.get(PACKAGE);
    if (ember == null)
      return CheckResult.missing("Vector doesn't list Ember as a module. Soft reboot, then check.");
    if (!ember.equals("enabled")) return CheckResult.missing("Ember is turned off in Vector.");
    if (legacyOn)
      return CheckResult.missing(
          "OPD2515 Refresh Manager is also turned on in Vector. Turn it off and soft reboot.");
    Map<String, String> scope = listing(sections.get("scope"), "APP_PACKAGE", "USER_ID");
    if (scope == null) return CheckResult.unknown("Couldn't read Ember's scope from Vector.");
    if (!scope.containsKey("system"))
      return CheckResult.missing(
          "Ember is on in Vector, but System Framework isn't ticked in its scope.");
    if (anyContains(hookLines, "Loaded module " + PACKAGE + " successfully"))
      return CheckResult.met("Vector loaded Ember into the system framework at this boot.");
    return CheckResult.unknown(
        "Ember is on in Vector for System Framework but hasn't loaded since the last soft reboot."
            + " Soft reboot to load it.");
  }

  private static boolean anyContains(List<String> lines, String text) {
    for (String line : lines) if (line.contains(text)) return true;
    return false;
  }

  /**
   * Reads a `vector-cli --json` listing into key-field → value-field. Returns null unless the CLI
   * reported success, so an error message is never read as an empty list.
   */
  private static Map<String, String> listing(List<String> lines, String keyField, String valueField) {
    if (lines == null) return null;
    String json = String.join("\n", lines);
    if (!Pattern.compile("\"success\"\\s*:\\s*true").matcher(json).find()) return null;
    Map<String, String> rows = new HashMap<>();
    // The entries are the only objects without nested braces.
    Matcher entry = Pattern.compile("\\{[^{}]*\\}").matcher(json);
    while (entry.find()) {
      String key = field(entry.group(), keyField), value = field(entry.group(), valueField);
      if (key != null && value != null) rows.put(key, value);
    }
    return rows;
  }

  private static String field(String object, String name) {
    Matcher m =
        Pattern.compile(
                "\"" + Pattern.quote(name) + "\"\\s*:\\s*(?:\"([^\"]*)\"|([^,}\\s]+))")
            .matcher(object);
    return !m.find() ? null : m.group(1) != null ? m.group(1) : m.group(2);
  }
}
