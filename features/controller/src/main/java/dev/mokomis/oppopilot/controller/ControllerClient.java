// SPDX-License-Identifier: GPL-3.0-only
package dev.mokomis.oppopilot.controller;

import dev.mokomis.oppopilot.core.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.Base64;

/** The existing daemon protocol. Persisted commands carry a root/private-file token. */
public final class ControllerClient {
  private final RootExecutor root;

  public ControllerClient(RootExecutor root) {
    this.root = root;
  }

  public String query() throws Exception {
    return exchange("KQ", false);
  }

  public String set(String key, int value) throws Exception {
    Map<String, int[]> limits = new HashMap<>();
    limits.put("strength", new int[] {0, 100});
    limits.put("curve100", new int[] {30, 200});
    limits.put("heavy", new int[] {0, 100});
    limits.put("light", new int[] {0, 100});
    limits.put("heavy_freq", new int[] {0, 127});
    limits.put("light_freq", new int[] {0, 127});
    limits.put("enabled", new int[] {0, 1});
    limits.put("razer_app", new int[] {0, 1});
    int[] range = limits.get(key);
    if (range == null || value < range[0] || value > range[1])
      throw new IllegalArgumentException("Invalid controller setting");
    String reply = exchange("KC " + key + "=" + value, true);
    if (!Arrays.asList(reply.split("\\s+")).contains(key + "=" + value))
      throw new IllegalStateException("Daemon did not confirm the requested setting");
    return reply;
  }

  private String exchange(String message, boolean authenticated) throws Exception {
    byte[] text = message.getBytes(StandardCharsets.US_ASCII), out = text;
    if (authenticated) {
      String encoded =
          root.run(
              Shell.guard()
                  + "pids=$(pidof rumblebridged || true)\n"
                  + "set -- $pids\n"
                  + "[ \"$#\" = 1 ] || fail 'Expected one controller daemon; resolve"
                  + " duplicate/stopped services first'\n"
                  + "binary=$(readlink \"/proc/$1/exe\")\n"
                  + "case \"$binary\" in\n"
                  + " /data/adb/oppopilot/controller/rumblebridged*)"
                  + " F=/data/adb/oppopilot/controller/token;;\n"
                  + " /data/adb/rumblebridge/rumblebridged*)"
                  + " F=/data/user/0/com.rumblebridge/files/token;;\n"
                  + " *) fail 'Unrecognized running controller daemon';;\n"
                  + "esac\n"
                  + "[ -f \"$F\" ] && [ ! -L \"$F\" ] || fail 'Open the old Rumblebridge app once,"
                  + " or install the managed daemon, to establish its private control token'\n"
                  + "base64 \"$F\"\n");
      byte[] token = Base64.getMimeDecoder().decode(encoded);
      if (token.length != 16) throw new IllegalStateException("Invalid controller token");
      out = Arrays.copyOf(text, text.length + token.length);
      System.arraycopy(token, 0, out, text.length, token.length);
    }
    try (DatagramSocket socket = new DatagramSocket()) {
      InetAddress loopback = InetAddress.getByAddress(new byte[] {127, 0, 0, 1});
      socket.connect(loopback, 47811);
      socket.setSoTimeout(1200);
      socket.send(new DatagramPacket(out, out.length));
      byte[] in = new byte[2048];
      DatagramPacket packet = new DatagramPacket(in, in.length);
      socket.receive(packet);
      return new String(in, 0, packet.getLength(), StandardCharsets.US_ASCII);
    } catch (SocketTimeoutException e) {
      throw new IllegalStateException(
          "Rumblebridge is not answering. Check daemon status and Kishi connection.", e);
    }
  }

  public void testRumble() throws Exception {
    byte[] out = {'K', 'R', 0, (byte) 128, 0, (byte) 128, (byte) 250, 0, 0, 0};
    try (DatagramSocket socket = new DatagramSocket()) {
      socket.send(
          new DatagramPacket(
              out, out.length, InetAddress.getByAddress(new byte[] {127, 0, 0, 1}), 47811));
    }
  }
}
