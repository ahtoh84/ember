// SPDX-License-Identifier: GPL-3.0-only
package dev.mokomis.oppopilot.verification;

import dev.mokomis.oppopilot.audio.AudioRepository;
import dev.mokomis.oppopilot.controller.ControllerClient;
import dev.mokomis.oppopilot.core.*;
import java.util.*;

/**
 * Root-only debug CLI, with fixed verification routines; no exported Android component/listener.
 */
public final class DeviceProbe {
  public static void main(String[] args) throws Exception {
    if (android.os.Process.myUid() != 0) throw new SecurityException("Root-only verification");
    RootExecutor root = new RootExecutor();
    if (args.length != 1) throw new IllegalArgumentException("controller or audio-read");
    if (args[0].equals("controller")) {
      ControllerClient client = new ControllerClient(root);
      String first = client.query();
      int original = value(first, "strength");
      try {
        client.set("strength", original == 60 ? 61 : 60);
      } finally {
        client.set("strength", original);
      }
      if (value(client.query(), "strength") != original)
        throw new AssertionError("Controller setting restoration failed");
      System.out.println(
          "PASS: production ControllerClient authenticated settings and original-value restore");
    } else if (args[0].equals("audio-read")) {
      AudioRepository audio = new AudioRepository(root);
      audio.load();
      if (audio.eligibility("io.unom.punktfunk") != 2
          || audio.eligibility("io.unom.punktfunk.mokomis") != 2)
        throw new AssertionError("Punktfunk eligibility changed");
      System.out.println("PASS: production AudioRepository reads both retained Punktfunk rules");
    } else throw new IllegalArgumentException("Unknown fixed verification routine");
  }

  private static int value(String reply, String key) {
    for (String field : reply.split("\\s+")) {
      if (field.startsWith(key + "=")) return Integer.parseInt(field.substring(key.length() + 1));
    }
    throw new IllegalStateException("Missing " + key);
  }
}
