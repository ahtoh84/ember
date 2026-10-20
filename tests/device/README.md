# Connected-device integration tests

These are explicit **mutating** tests, not CI defaults. They operate the real OPD2515 through USB ADB using the same Java repositories/scripts as the APK and an injected ADB root transport. There are no mocked kernel operations in this harness. Read the mode's source first; preserve private backups outside Git and keep recovery available. Use one connected device (or select ADB's ANDROID_SERIAL yourself), rooted Android 16, JDK 17 and a completed debug build with native assets.

Set `OPPOPILOT_DEVICE_TESTS=1` to opt in. Wi-Fi modes additionally require `OPPOPILOT_CONFIRM_DRIVER_CHANGES=1`; they disconnect Wi-Fi, adopt/replace boot helpers and can leave the new backend installed. These tests are not a generic safe rollback tool for arbitrary pre-existing experiments. They refuse other devices/Android versions; do not run destructive cycles on unknown existing root state.

Run from the repository root:

```sh
OPPOPILOT_DEVICE_TESTS=1 tests/device/run-device-tests.sh audio
```

Modes:

- `audio`: requires current override to equal the manager's original baseline, then tests two ON selections and isolated OFF, preserves both known Punktfunk entries, restores original. Does not test an active audio stream.
- `gpu`: intended for an initial stock floor -1 / IFPC 1. Applies 1025 then returns stock. Do not use to overwrite a deliberate current floor.
- `gpu-startup`: stages/disables startup at 1025 and returns stock; no reboot.
- `capability`: intended for an initial BandCapability 7. Tests 3 then 7 without reboot; independently compare private baseline bytes/metadata afterwards.
- `wifi-install`: generates and adopts/stages the backend without loading a driver.
- `wifi-cycle`: applies patch, tests thermal setting submission and disable, uninstalls to stock, reinstalls/applies patch, leaves thermal enabled. **Only use where this matches the deliberate final setup.** Preserves original loader backup outside service.d.
- `wifi-stage`: updates owned backend scripts without changing the running driver or choices.
- `wifi-update`: updates scripts and applies the driver without resetting choices.
- `controller-cycle`: adopts, starts, stops, removes, reinstalls and starts the daemon; retains existing config and a backup of the original service.
- `controller-update`: stages current binary/scripts, then restarts daemon.
- `developer-stage`: adopts/enables, removes and restages debug boot recovery; verifies that the current Android debug switch did not change. Intended where boot recovery was already selected.
- `display`: temporarily sets Ember's own refresh property to 60/144, prints observed display values, and restores the prior property. Keep Ember foreground with an active compatible hook. This does not establish the new hook loaded after reboot.

The debug APK also has a root-only fixed `DeviceProbe` CLI for authenticated controller setting/restore and retained audio-rule readback. It is not exported as an Android component, accepts no arbitrary scripts and has no listener. It is excluded from release builds. The controller routine sends real settings but restores the prior strength in a finally block. Physical haptics still require a connected controller and separate observation.

Real device logs/backups are private and must never be committed or uploaded as CI artifacts. Record only the supported verification summary and limits in docs/VERIFICATION.md.
