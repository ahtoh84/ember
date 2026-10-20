// SPDX-License-Identifier: GPL-3.0-only
package dev.mokomis.oppopilot.display;

public final class RefreshRuleKey {
  private static final String PREFIX = "persist.opdrr.";

  private RefreshRuleKey() {}

  public static String propertyFor(String packageName) {
    return PREFIX + Integer.toHexString(packageName.hashCode());
  }
}
