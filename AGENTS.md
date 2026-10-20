# Ember engineering rules

- Keep Android navigation in `app`, shared platform boundaries in `core`, and device behavior in its owning `features/*` module. Features depend on core, never on one another. Cross-feature app screens compose public repository APIs.
- Adding a normal feature should require a module plus one registry entry, not edits to MainActivity or RootExecutor. See docs/ARCHITECTURE.md.
- Screen creation and inspection are read-only. Root writes require a deliberate control/confirmation. Preserve existing settings on migration; do not silently enable optional performance/debug controls.
- Route root work through RootExecutor. Use AssetSource for backend assets so repositories are testable without Android. Keep nontrivial boot/install logic in readable `.sh` assets. Validate identifiers before shell interpolation; quote all external text.
- Every writer needs explicit compatibility checks, ownership/conflict detection, a bounded operation, baseline/recovery behavior and independent readback. A saved setting is not proof of a hardware path, association or thermal threshold.
- Do not overwrite unknown service.d files, remove other modules, disable thermal protections globally, bundle proprietary vendor drivers, add unrestricted downloadable root scripts, or include custom Punktfunk client/host code.
- Keep native controller configuration atomic and private control tokens generated on-device. No tokens, local paths, device inventories, raw policy files, logs or signing keys in Git.
- Validate new failure paths with tests; do not add tests that merely repeat the implementation. Run `tests/run-jvm-tests.sh`, `python3 tests/test_wifi_recovery.py`, and `./gradlew assembleDebug lintDebug`. Run targeted device checks for changed device behavior, preserving unrelated state. Never claim a reboot, physical haptic, latency measurement or hook activation was verified without evidence.
- Build the ARM64 native daemon from source. Keep provenance/license notices when copying or updating upstream helpers. Record limitations honestly in docs/VERIFICATION.md.
