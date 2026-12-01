package dev.mokomis.oppopilot.audio;

import dev.mokomis.oppopilot.core.*;
import java.nio.file.*;
import java.util.*;

/**
 * LHDC allowlist: prefix validation before root, parsing of root output, the shipped helper's
 * list building on fixture files (no mounts), and that generated root scripts parse.
 */
public final class LhdcTest {
  static void check(boolean value, String what) {
    if (!value) throw new AssertionError(what);
  }

  static final Path SCRIPT = Paths.get("features/audio/src/main/assets/oppopilot/audio/lhdc.sh");

  /** Runs the helper in dry mode against a temporary stock file; returns the built list or null. */
  static String build(String stock, String prefixes) throws Exception {
    Path dir = Files.createTempDirectory("lhdc");
    Path src = dir.resolve("stock.conf");
    Path state = Files.createDirectory(dir.resolve("state"));
    Files.writeString(src, stock);
    if (prefixes != null) Files.writeString(state.resolve("prefixes"), prefixes);
    Path mounts = Files.writeString(dir.resolve("mounts"), "");
    ProcessBuilder pb = new ProcessBuilder("sh", SCRIPT.toString());
    pb.environment().put("LHDC_SRC", src.toString());
    pb.environment().put("LHDC_DIR", state.toString());
    pb.environment().put("LHDC_MOUNTS", mounts.toString());
    pb.environment().put("LHDC_DRY", "1");
    pb.redirectErrorStream(true);
    Process p = pb.start();
    String out = new String(p.getInputStream().readAllBytes());
    check(p.waitFor() == 0, "helper failed: " + out);
    check(Files.readString(src).equals(stock), "stock file must never change");
    Path built = state.resolve("bt_interop_iot_list.conf");
    return Files.exists(built) ? Files.readString(built) : null;
  }

  public static void main(String[] args) throws Exception {
    // Prefix validation happens before root and normalises case.
    check(LhdcRepository.prefix(" 40:ED:98 ").equals("40:ed:98"), "normalised");
    for (String bad : new String[] {"40:ed", "40:ed:98:11", "40:ed:9g", "40:ed:98;reboot", "", null})
      try {
        LhdcRepository.prefix(bad);
        throw new AssertionError("accepted " + bad);
      } catch (IllegalArgumentException expected) {
      }
    LhdcRepository neverRoot =
        new LhdcRepository(
            p -> new byte[0],
            new RootExecutor(
                () -> {
                  throw new AssertionError("root must not run");
                }));
    try {
      neverRoot.save(Arrays.asList("40:ed:98", "'; rm -rf / #"));
      throw new AssertionError("save accepted an injected prefix");
    } catch (IllegalArgumentException expected) {
    }

    // Root output parsing: module state, comments and junk in its list, paired device names.
    LhdcRepository.State s =
        LhdcRepository.parse(
            "@@prefixes\n40:ed:98\nbad\n@@helper\npresent\n@@mount\nours\n@@status\nactive 40:ed:98\n@@codec\nLHDC V3\n"
                + "@@module\nenabled\n@@moduleprefixes\n# comment\n40:ED:98\n12:34:5a\nzz\n"
                + "@@paired\n[12:34:5A:01:02:03]|Example Buds（測試）\n[nonsense]|x\n");
    check(s.prefixes.equals(List.of("40:ed:98")), "saved prefixes");
    check(s.active(), "active when helper, our mount and an active status agree");
    check(s.codec.equals("LHDC V3"), "codec read back");
    check(s.moduleBlocks(), "enabled module blocks writes");
    check(s.modulePrefixes.equals(List.of("12:34:5a", "40:ed:98")), "module list cleaned");
    check(s.paired.size() == 1 && s.paired.get(0).prefix.equals("12:34:5a"), "paired prefix");
    check(s.paired.get(0).name.startsWith("Example Buds"), "paired name kept");
    check(!LhdcRepository.parse("@@mount\nother\n@@helper\npresent\n@@status\nactive x\n").active(),
        "another tool's mount is not ours");

    // Bind ownership comes from mountinfo's source path, including a deleted module's file.
    String[][] binds = {
      {"", "none"},
      {"/adb/oppopilot/lhdc/bt_interop_iot_list.conf", "ours"},
      {"/adb/modules/lhdc_allowlist/bt_interop_iot_list.conf//deleted", "module"},
      {"/adb/modules/other_tool/bt_interop_iot_list.conf", "other"},
    };
    for (String[] b : binds) {
      Path info = Files.createTempFile("mountinfo", "");
      Files.writeString(
          info,
          "1 2 254:44 /x /data rw - f2fs /dev/x rw\n"
              + (b[0].isEmpty() ? "" : "463 27 254:44 " + b[0] + " " + LhdcRepository.SRC + " rw shared:54 - f2fs /dev/block/dm-44 rw\n"));
      String snippet =
          LhdcRepository.BIND.replace("/proc/1/mountinfo", info.toString()) + "echo \"$bind\"\n";
      Process p = new ProcessBuilder("sh", "-c", snippet).redirectErrorStream(true).start();
      String got = new String(p.getInputStream().readAllBytes()).trim();
      check(p.waitFor() == 0 && got.equals(b[1]), "bind " + b[0] + " → " + got);
    }

    // List building by the shipped helper.
    String stock = "[Foo]\nAddressBlacklist=00:11:22\n\n[Bar]\nName=x\n";
    String built = build(stock, "40:ed:98\n");
    check(built.startsWith(stock), "stock content kept");
    check(built.endsWith("\n[OplusA2dpEnableLhdcV3Codec]\nAddressBlacklist=40:ed:98\n"), "section appended");
    check(!built.contains("00:11:22,40"), "other sections untouched");

    String withSection = "[OplusA2dpEnableLhdcV3Codec]\r\nAddressBlacklist=aa:bb:cc\r\n[Bar]\nName=x\n";
    built = build(withSection, "40:ed:98\n");
    check(built.contains("AddressBlacklist=aa:bb:cc,40:ed:98\n[Bar]"), "merged into existing entry: " + built);
    check(built.split("OplusA2dpEnableLhdcV3Codec", -1).length == 2, "no duplicate section");

    built = build("[OplusA2dpEnableLhdcV3Codec]\nOther=1\n[Bar]\n", "40:ed:98\n");
    check(built.contains("Other=1\nAddressBlacklist=40:ed:98\n[Bar]"), "entry added inside the section");

    built = build(stock, "40:ed:98; reboot\n$(id)\nAA:BB:CC\n12:34:5a\n12:34:5a\n");
    check(built.contains("AddressBlacklist=12:34:5a\n"), "only valid, deduplicated prefixes: " + built);
    check(build(stock, null) == null, "no prefixes: nothing built");
    check(build(stock, "junk\n") == null, "no valid prefixes: nothing built");

    // The mount readback expands $S (a quoting slip once made every save roll back).
    Path mounts = Files.createTempFile("mounts", "");
    for (boolean present : new boolean[] {true, false}) {
      Files.writeString(
          mounts,
          "/dev/x /data f2fs rw 0 0\n"
              + (present ? "/dev/block/dm-44 " + LhdcRepository.SRC + " f2fs rw 0 0\n" : ""));
      String snippet =
          "S=" + LhdcRepository.SRC + "\n"
              + LhdcRepository.MOUNTED.replace("/proc/1/mounts", mounts.toString())
              + "mounted_in_init\n";
      int rc = new ProcessBuilder("sh", "-c", snippet).start().waitFor();
      check((rc == 0) == present, "mount readback, present=" + present);
    }

    // Generated root scripts parse.
    RootExecutor syntax =
        new RootExecutor(
            () -> new ProcessBuilder("sh", "-n").redirectErrorStream(true).start());
    LhdcRepository repo = new LhdcRepository(p -> Files.readAllBytes(SCRIPT), syntax);
    repo.save(Arrays.asList("40:ed:98", "12:34:5A"));
    repo.remove();
    repo.read();
    repo.restartBluetooth();
    System.out.println("LhdcTest passed");
  }
}
