#!/bin/sh
# Explicit, mutating connected-device integration harness. Read tests/device/README.md first.
set -eu
cd "$(dirname "$0")/../.."
: "${OPPOPILOT_DEVICE_TESTS:?Set to 1 only after reading the device-test instructions}"
OUT=build/device-tests
mkdir -p "$OUT"
javac -d "$OUT" core/src/main/java/dev/mokomis/oppopilot/core/RootExecutor.java core/src/main/java/dev/mokomis/oppopilot/core/Shell.java core/src/main/java/dev/mokomis/oppopilot/core/AssetSource.java features/audio/src/main/java/dev/mokomis/oppopilot/audio/Policy.java features/audio/src/main/java/dev/mokomis/oppopilot/audio/AudioRepository.java features/gpu/src/main/java/dev/mokomis/oppopilot/gpu/GpuRepository.java features/wifi/src/main/java/dev/mokomis/oppopilot/wifi/CapabilityRepository.java features/wifi/src/main/java/dev/mokomis/oppopilot/wifi/DriverRepository.java features/controller/src/main/java/dev/mokomis/oppopilot/controller/ControllerRepository.java features/tools/src/main/java/dev/mokomis/oppopilot/tools/DeveloperRepository.java features/display/src/main/java/dev/mokomis/oppopilot/display/DisplayRepository.java features/display/src/main/java/dev/mokomis/oppopilot/display/RefreshRuleKey.java tests/device/DeviceIntegration.java
java -cp "$OUT" dev.mokomis.oppopilot.tests.DeviceIntegration "${1:?Select a documented test mode}"
