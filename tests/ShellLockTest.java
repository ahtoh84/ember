package dev.mokomis.oppopilot.tests;

import dev.mokomis.oppopilot.core.Shell;
import java.nio.file.*;

/** Shell.lockAfterBoot: waits for a live boot owner, clears a dead one's lock, gives up in time. */
public final class ShellLockTest {
  static void check(boolean value, String what) {
    if (!value) throw new AssertionError(what);
  }

  /** Runs lockAfterBoot against a temporary state folder; returns {exit code, output}. */
  static Object[] run(Path dir, String setup, int seconds) throws Exception {
    String script =
        "fail() { echo \"$*\"; exit 1; }\n"
            + setup
            + Shell.lockAfterBoot("wifi", seconds).replace("/data/adb/oppopilot", dir.toString())
            + "echo acquired\n";
    Process p = new ProcessBuilder("sh", "-c", script).redirectErrorStream(true).start();
    String out = new String(p.getInputStream().readAllBytes()).trim();
    return new Object[] {p.waitFor(), out};
  }

  public static void main(String[] args) throws Exception {
    Path a = Files.createTempDirectory("lock");
    String dead = "mkdir -p " + a + "/wifi.lock; echo 999999 > " + a + "/wifi.lock/boot-owner\n";
    Object[] r = run(a, dead, 5);
    check((int) r[0] == 0 && r[1].toString().endsWith("acquired"), "dead owner's lock cleared: " + r[1]);

    Path b = Files.createTempDirectory("lock");
    String finishing =
        "mkdir -p " + b + "/wifi.lock\n"
            + "( sleep 2; rm -rf " + b + "/wifi.lock ) & echo $! > " + b + "/wifi.lock/boot-owner\n";
    long start = System.currentTimeMillis();
    r = run(b, finishing, 10);
    check((int) r[0] == 0 && r[1].toString().endsWith("acquired"), "waited for live owner: " + r[1]);
    check(System.currentTimeMillis() - start >= 1500, "actually waited");

    Path c = Files.createTempDirectory("lock");
    String stuck = "mkdir -p " + c + "/wifi.lock\nsleep 30 & echo $! > " + c + "/wifi.lock/boot-owner\n";
    r = run(c, stuck, 2);
    check((int) r[0] == 1 && r[1].toString().contains("still changing the driver"), "gives up: " + r[1]);
    check(Files.exists(c.resolve("wifi.lock/boot-owner")), "live owner's lock kept");

    Path d = Files.createTempDirectory("lock");
    r = run(d, "mkdir -p " + d + "/wifi.lock\n", 2);
    check((int) r[0] == 1, "an app-held lock still refuses as before");
    System.out.println("PASS: boot-held Wi-Fi lock waits for its owner, clears a dead owner's, refuses an app-held one");
  }
}
