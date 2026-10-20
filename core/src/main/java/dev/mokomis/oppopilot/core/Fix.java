// SPDX-License-Identifier: GPL-3.0-only
package dev.mokomis.oppopilot.core;

/**
 * Plain-language explanation of one fix, owned by the feature that implements it. The dashboard
 * shows the summary; feature pages show the full problem, mechanism and caveats next to the
 * controls. Keep claims to what has been observed; say so when an effect is unmeasured.
 */
public final class Fix {
  /** Stable key, used to remember whether the explanation is expanded. */
  public final String key;

  public final String name, summary, problem, solution, caveats;

  public Fix(
      String key, String name, String summary, String problem, String solution, String caveats) {
    this.key = key;
    this.name = name;
    this.summary = summary;
    this.problem = problem;
    this.solution = solution;
    this.caveats = caveats;
  }
}
