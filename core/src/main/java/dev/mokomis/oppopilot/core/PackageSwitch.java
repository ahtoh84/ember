// SPDX-License-Identifier: GPL-3.0-only
package dev.mokomis.oppopilot.core;

import java.util.*;

/**
 * Disables or re-enables a fixed set of system packages for the current user (pm disable-user),
 * remembering in a root-only file which packages Ember itself disabled. Packages that aren't
 * installed are skipped. Every change is read back. Nothing is uninstalled.
 */
public final class PackageSwitch {
  private final RootExecutor root;
  private final List<String> packages;
  private final String record;

  /** {@code record} is the root-only file listing the packages Ember disabled. */
  public PackageSwitch(RootExecutor root, String record, String... packages) {
    if (!record.matches("/data/adb/oppopilot/[a-z-]+/[a-z-]+"))
      throw new IllegalArgumentException("Invalid record path");
    for (String p : packages) Shell.packageName(p);
    this.root = root;
    this.record = record;
    this.packages = Collections.unmodifiableList(Arrays.asList(packages));
  }

  public List<String> packages() {
    return packages;
  }

  /** Each package's state: "enabled", "disabled" or "absent"; plus which ones Ember disabled. */
  public static final class State {
    public final Map<String, String> states;
    public final Set<String> ours;

    State(Map<String, String> states, Set<String> ours) {
      this.states = states;
      this.ours = ours;
    }

    /** Every installed package in the set is disabled (and at least one is installed). */
    public boolean allDisabled() {
      boolean any = false;
      for (String s : states.values()) {
        if (s.equals("enabled")) return false;
        any |= s.equals("disabled");
      }
      return any;
    }
  }

  public State read() throws Exception {
    return parse(root.run(Shell.guard() + readScript()));
  }

  /** Shell lines printing "pkg=state" for each package and "ours=pkg" for each recorded one. */
  public String readScript() {
    StringBuilder s = new StringBuilder();
    for (String p : packages)
      s.append("if pm list packages -e ")
          .append(p)
          .append(" | grep -qx 'package:")
          .append(p)
          .append("'; then echo ")
          .append(p)
          .append("=enabled; elif pm list packages ")
          .append(p)
          .append(" | grep -qx 'package:")
          .append(p)
          .append("'; then echo ")
          .append(p)
          .append("=disabled; else echo ")
          .append(p)
          .append("=absent; fi\n");
    s.append("[ ! -f ")
        .append(record)
        .append(" ] || grep -E '^[A-Za-z0-9_.]+$' ")
        .append(record)
        .append(" | sed 's/^/ours=/'\n");
    return s.toString();
  }

  public State parse(String out) {
    Map<String, String> states = new LinkedHashMap<>();
    Set<String> ours = new TreeSet<>();
    for (String p : packages) states.put(p, "absent");
    for (String line : out.split("\n")) {
      line = line.trim();
      if (line.startsWith("ours=")) ours.add(line.substring(5));
      int eq = line.indexOf('=');
      if (eq > 0 && states.containsKey(line.substring(0, eq)))
        states.put(line.substring(0, eq), line.substring(eq + 1));
    }
    return new State(states, ours);
  }

  /**
   * Shell lines disabling every installed, enabled package in the set and recording it. Needs
   * {@code fail} (from {@link Shell#guard()}). Already-disabled packages aren't recorded, so they
   * are never re-enabled by {@link #enableScript}.
   */
  public String disableScript() {
    String dir = record.substring(0, record.lastIndexOf('/'));
    StringBuilder s =
        new StringBuilder("mkdir -p ").append(dir).append("\nchmod 700 ").append(dir).append('\n');
    for (String p : packages)
      s.append("if pm list packages -e ")
          .append(p)
          .append(" | grep -qx 'package:")
          .append(p)
          .append("'; then\n pm disable-user --user 0 ")
          .append(p)
          .append(" >/dev/null 2>&1 || true\n pm list packages -d ")
          .append(p)
          .append(" | grep -qx 'package:")
          .append(p)
          .append("' || fail 'Android refused to disable ")
          .append(p)
          .append(".'\n grep -qx ")
          .append(p)
          .append(' ')
          .append(record)
          .append(" 2>/dev/null || echo ")
          .append(p)
          .append(" >> ")
          .append(record)
          .append("\nfi\n");
    return s.toString();
  }

  /**
   * Shell lines re-enabling packages. {@code all} false: only those Ember recorded. {@code all}
   * true: every package in the set, also ones disabled outside Ember (for an explicit "allow" by
   * the user). Each is read back; the record is cleared afterwards.
   */
  public String enableScript(boolean all) {
    StringBuilder s = new StringBuilder();
    for (String p : packages) {
      String cond =
          all
              ? "pm list packages -d " + p + " | grep -qx 'package:" + p + "'"
              : "[ -f " + record + " ] && grep -qx " + p + " " + record;
      s.append("if ")
          .append(cond)
          .append("; then\n pm enable ")
          .append(p)
          .append(" >/dev/null 2>&1 || true\n if pm list packages ")
          .append(p)
          .append(" | grep -qx 'package:")
          .append(p)
          .append("'; then pm list packages -e ")
          .append(p)
          .append(" | grep -qx 'package:")
          .append(p)
          .append("' || fail 'Android refused to re-enable ")
          .append(p)
          .append(".'; fi\nfi\n");
    }
    return s.append("rm -f ").append(record).append('\n').toString();
  }
}
