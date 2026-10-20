#!/bin/sh
set -eu
cd "$(dirname "$0")/.."
OUT=build/jvm-tests
mkdir -p "$OUT"
javac -d "$OUT" core/src/main/java/dev/mokomis/oppopilot/core/RootExecutor.java core/src/main/java/dev/mokomis/oppopilot/core/Shell.java core/src/main/java/dev/mokomis/oppopilot/core/CheckResult.java features/audio/src/main/java/dev/mokomis/oppopilot/audio/Policy.java features/display/src/main/java/dev/mokomis/oppopilot/display/RefreshRuleKey.java features/display/src/main/java/dev/mokomis/oppopilot/display/DisplayRepository.java tests/PolicyTest.java tests/RootExecutorTest.java tests/DisplayTest.java
java -cp "$OUT" dev.mokomis.oppopilot.audio.PolicyTest
java -cp "$OUT" dev.mokomis.oppopilot.tests.RootExecutorTest
java -cp "$OUT" dev.mokomis.oppopilot.tests.DisplayTest
