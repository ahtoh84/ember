// SPDX-License-Identifier: GPL-3.0-only
package dev.mokomis.oppopilot.core;

/**
 * Outcome of a read-only {@link Requirement} check. Kept free of Android types so repositories
 * can return it and plain JVM tests can check it.
 */
public final class CheckResult {
  public enum State {
    MET,
    MISSING,
    /** The check could not decide, e.g. it needs root that isn't available yet. */
    UNKNOWN
  }

  public final State state;
  public final String detail;

  private CheckResult(State state, String detail) {
    this.state = state;
    this.detail = detail;
  }

  public static CheckResult met(String detail) {
    return new CheckResult(State.MET, detail);
  }

  public static CheckResult missing(String detail) {
    return new CheckResult(State.MISSING, detail);
  }

  public static CheckResult unknown(String detail) {
    return new CheckResult(State.UNKNOWN, detail);
  }
}
