package dev.mokomis.oppopilot.tests;

import dev.mokomis.oppopilot.core.*;
import dev.mokomis.oppopilot.display.*;
import java.util.*;

public final class DisplayTest {
  public static void main(String[] args) throws Exception {
    // Animation scale: only the offered values reach the shell; the script parses; odd reads ignored.
    DisplayRepository neverRoot =
        new DisplayRepository(new RootExecutor(() -> { throw new AssertionError("root must not run"); }));
    for (String bad : new String[] {"0.3", "1", "0.25; reboot", ""})
      try {
        neverRoot.setAnimationScale(bad);
        throw new AssertionError("accepted scale " + bad);
      } catch (IllegalArgumentException expected) {
      }
    DisplayRepository syntax =
        new DisplayRepository(new RootExecutor(() -> new ProcessBuilder("sh", "-n").redirectErrorStream(true).start()));
    for (String scale : DisplayRepository.ANIMATION_SCALES) syntax.setAnimationScale(scale);
    Map<String, String> scales = syntax.animationScales();
    if (!scales.values().stream().allMatch("1.0"::equals))
      throw new AssertionError("unset scales read as 1.0: " + scales);
    String a = "com.example.Aa", b = "com.example.BB";
    if (!RefreshRuleKey.propertyFor(a).equals(RefreshRuleKey.propertyFor(b)))
      throw new AssertionError("fixture");
    DisplayRepository repo =
        new DisplayRepository(
            new RootExecutor(
                () -> {
                  throw new AssertionError("Root must never be invoked on a collision");
                }));
    try {
      repo.set(a, 4, Arrays.asList(a, b));
      throw new AssertionError();
    } catch (IllegalStateException expected) {
    }
    System.out.println("PASS: colliding package identities stop before mutation");

    // Shaped like `vector-cli --json` output and Vector's module log on the tablet.
    String modules =
        "@@modules\n{\n  \"data\": [\n    {\n      \"PACKAGE\": \"dev.mokomis.oppopilot\",\n"
            + "      \"UID\": 10344,\n      \"STATUS\": \"enabled\"\n    },\n    {\n"
            + "      \"PACKAGE\": \"dev.opd2515.refreshmanager\",\n      \"UID\": 10050,\n"
            + "      \"STATUS\": \"disabled\"\n    }\n  ],\n  \"isFdAttached\": false,\n"
            + "  \"success\": true\n}\n";
    String legacyOn = modules.replace("\"disabled\"", "\"enabled\"");
    String scope =
        "@@scope\n{\n  \"data\": [\n    {\n      \"APP_PACKAGE\": \"system\",\n"
            + "      \"USER_ID\": 0\n    }\n  ],\n  \"isFdAttached\": false,\n"
            + "  \"success\": true\n}\n";
    String loaded =
        "@@vectorlog\n[ 2026-10-20T16:18:15.981     1000:  3544:  3544 D/VectorModuleManager ]"
            + " Loaded module dev.mokomis.oppopilot successfully.\n";
    String failed =
        "[ I/VectorContext ] dev.mokomis.oppopilot: Unable to install refresh policy hook\n";
    String installed =
        "[ I/VectorContext ] dev.mokomis.oppopilot: Per-app refresh policy hook installed\n";
    expectHook("@@logcat\n" + loaded + installed + modules, CheckResult.State.MET);
    expectHook("@@logcat\n" + modules + scope + loaded, CheckResult.State.MET);
    expectHook("@@logcat\n" + modules + scope + "@@vectorlog\n", CheckResult.State.UNKNOWN);
    expectHook("@@logcat\n" + loaded + failed, CheckResult.State.MISSING);
    // A first attempt with the wrong class loader fails, the second one installs the hook.
    expectHook("@@logcat\n" + loaded + failed + installed + modules, CheckResult.State.MET);
    // Both refresh hooks active is reported even though Ember's own hook installed fine.
    expectHook("@@logcat\n" + loaded + installed + legacyOn, CheckResult.State.MISSING);
    expectHook(
        "@@logcat\n" + modules.replace("\"STATUS\": \"enabled\"", "\"STATUS\": \"disabled\"")
            + scope
            + loaded,
        CheckResult.State.MISSING);
    expectHook("@@logcat\n" + legacyOn + scope + loaded, CheckResult.State.MISSING);
    expectHook(
        "@@logcat\n" + modules + scope.replace("\"system\"", "\"com.android.systemui\"") + loaded,
        CheckResult.State.MISSING);
    // An error printed by the CLI is not a module list.
    expectHook(
        "@@logcat\n@@vectorlog\n@@modules\nNo vector module path found\n",
        CheckResult.State.UNKNOWN);
    expectHook("@@logcat\n", CheckResult.State.UNKNOWN);
    System.out.println("PASS: hook check reads Vector, not only logcat, and flags bad setups");
  }

  private static void expectHook(String out, CheckResult.State want) {
    CheckResult got = DisplayRepository.parseHookStatus(out);
    if (got.state != want)
      throw new AssertionError("want " + want + ", got " + got.state + ": " + got.detail);
  }
}
