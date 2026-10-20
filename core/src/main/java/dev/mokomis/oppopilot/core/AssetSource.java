// SPDX-License-Identifier: GPL-3.0-only
package dev.mokomis.oppopilot.core;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/** Injectable asset boundary: feature backends can be tested without Android or a UI. */
@FunctionalInterface
public interface AssetSource {
  byte[] read(String path) throws IOException;

  default String text(String path) throws IOException {
    return new String(read(path), StandardCharsets.UTF_8);
  }
}
