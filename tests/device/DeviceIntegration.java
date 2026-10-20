package dev.mokomis.oppopilot.tests;

import dev.mokomis.oppopilot.audio.*;
import dev.mokomis.oppopilot.core.*;
import dev.mokomis.oppopilot.gpu.*;
import dev.mokomis.oppopilot.wifi.*;
import java.nio.file.*;

public class DeviceIntegration {
  static final Path PROJECT = Path.of(".");

  static void check(boolean condition, String message) {
    if (!condition) throw new AssertionError(message);
  }

  public static void main(String[] args) throws Exception {
    if (!"1".equals(System.getenv("OPPOPILOT_DEVICE_TESTS")))
      throw new IllegalStateException("Explicit opt-in required");
    RootExecutor root =
        new RootExecutor(
            () -> new ProcessBuilder("adb", "shell", "su -c sh").redirectErrorStream(true).start());
    AssetSource assets =
        path -> {
          String feature = path.split("/")[1];
          Path file = PROJECT.resolve("features/" + feature + "/src/main/assets/" + path);
          if (!Files.exists(file))
            file =
                PROJECT.resolve(
                    "features/" + feature + "/build/generated/assets/buildRumbleDaemon/" + path);
          return Files.readAllBytes(file);
        };
    String mode = args[0];
    if (mode.startsWith("wifi-") && !"1".equals(System.getenv("OPPOPILOT_CONFIRM_DRIVER_CHANGES")))
      throw new IllegalStateException(
          "Driver tests interrupt Wi-Fi and migrate boot ownership; explicit opt-in required");
    if (mode.equals("audio")) {
      root.run(
          Shell.guard()
              + "[ \"$(sha256sum /data/oplus/multimedia/Multimedia_Daemon_Online_List.xml | cut -d'"
              + " ' -f1)\" = \"$(sha256sum"
              + " /data/oplus/multimedia/opd2515-audio-manager/original.xml | cut -d' ' -f1)\" ] ||"
              + " fail 'This test requires the exact original audio baseline; do not undo user"
              + " selections'\n");
      AudioRepository repo = new AudioRepository(root);
      repo.load();
      repo.set("dev.mokomis.oppopilot", true);
      repo.set("com.coloros.calculator", true);
      repo.set("dev.mokomis.oppopilot", false);
      check(repo.eligibility("com.coloros.calculator") == 2, "other selection lost");
      check(repo.eligibility("io.unom.punktfunk") == 2, "Punktfunk lost");
      check(repo.eligibility("io.unom.punktfunk.mokomis") == 2, "Punktfunk fork lost");
      repo.set("com.coloros.calculator", false);
      repo.restoreOriginal();
      System.out.println("PASS device audio isolation and original restore");
    } else if (mode.equals("gpu")) {
      GpuRepository repo = new GpuRepository(root);
      System.out.println(repo.inspect());
      System.out.println(repo.set(1025));
      System.out.println(repo.set(-1));
      System.out.println(repo.inspect());
    } else if (mode.equals("capability")) {
      CapabilityRepository repo = new CapabilityRepository(root);
      System.out.println(repo.set(false));
      System.out.println(repo.set(true));
      System.out.println(repo.inspect());
    } else if (mode.equals("wifi-install")) {
      DriverRepository repo = new DriverRepository(assets, root);
      System.out.println(repo.install());
      System.out.println(repo.inspect());
    } else if (mode.equals("wifi-stage")) {
      System.out.println(new DriverRepository(assets, root).updateBackend());
    } else if (mode.equals("wifi-update")) {
      DriverRepository repo = new DriverRepository(assets, root);
      System.out.println(repo.updateBackend());
      System.out.println(repo.apply());
    } else if (mode.equals("wifi-cycle")) {
      DriverRepository repo = new DriverRepository(assets, root);
      System.out.println(repo.apply());
      System.out.println(repo.thermal(false));
      System.out.println(repo.thermal(true));
      System.out.println(repo.disable());
      System.out.println(repo.uninstall());
      System.out.println(repo.install());
      System.out.println(repo.apply());
      System.out.println(repo.thermal(true));
      System.out.println(repo.inspect());
    } else if (mode.equals("controller-update")) {
      dev.mokomis.oppopilot.controller.ControllerRepository repo =
          new dev.mokomis.oppopilot.controller.ControllerRepository(assets, root);
      System.out.println(repo.update());
      System.out.println(repo.start());
    } else if (mode.equals("gpu-startup")) {
      GpuRepository repo = new GpuRepository(root, assets);
      try {
        System.out.println(repo.set(1025));
        System.out.println(repo.configureStartup(true));
        System.out.println(repo.configureStartup(false));
      } finally {
        System.out.println(repo.set(-1));
      }
    } else if (mode.equals("developer-stage")) {
      String before = root.run(Shell.guard() + "settings get global adb_wifi_enabled\n");
      dev.mokomis.oppopilot.tools.DeveloperRepository repo =
          new dev.mokomis.oppopilot.tools.DeveloperRepository(assets, root);
      System.out.println(repo.configure(true));
      System.out.println(repo.configure(false));
      System.out.println(repo.configure(true));
      String after = root.run(Shell.guard() + "settings get global adb_wifi_enabled\n");
      check(before.equals(after), "Current debug switch changed during staging");
      System.out.println("PASS debug staging preserves the current switch");
    } else if (mode.equals("display")) {
      String pkg = "dev.mokomis.oppopilot",
          key = dev.mokomis.oppopilot.display.RefreshRuleKey.propertyFor(pkg);
      String before = root.run(Shell.guard() + "getprop " + key + "\n");
      dev.mokomis.oppopilot.display.DisplayRepository repo =
          new dev.mokomis.oppopilot.display.DisplayRepository(root);
      try {
        for (int rate : new int[] {2, 4}) {
          repo.set(pkg, rate, java.util.List.of(pkg));
          Thread.sleep(2000);
          System.out.println(
              root.run(
                  Shell.guard()
                      + "dumpsys display | grep -E 'mActiveModeId=|mActiveRenderFrameRate=' | head"
                      + " -6\n"));
        }
      } finally {
        root.run(
            Shell.guard()
                + "setprop "
                + key
                + " "
                + Shell.quote(before)
                + "\nservice call oplusscreenmode 12 s16 "
                + pkg
                + " i32 0 >/dev/null\n");
      }
    } else if (mode.equals("controller-cycle")) {
      dev.mokomis.oppopilot.controller.ControllerRepository repo =
          new dev.mokomis.oppopilot.controller.ControllerRepository(assets, root);
      System.out.println(repo.install());
      System.out.println(repo.start());
      System.out.println(repo.stopService());
      System.out.println(repo.uninstall());
      System.out.println(repo.install());
      System.out.println(repo.start());
      System.out.println(repo.inspect());
    } else throw new IllegalArgumentException(mode);
  }
}
