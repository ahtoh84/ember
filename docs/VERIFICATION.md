# Verification — October 20, 2026

> The app was called **OppoPilot** until it was renamed **Ember**. Entries below keep the name in use when each check was made. The package ID (`dev.mokomis.oppopilot`), root folders (`/data/adb/oppopilot`), script markers and the Vector log tag (`OppoPilotRefresh`) are unchanged.

Current version: **1.0.0** (earlier results below began with 0.1.0-test and 0.2.0-test). One connected OPPO Pad Mini OPD2515, ColorOS V16.1.0 / Android 16, KernelSU. Initial checks were followed by user-performed reboots and a final informed ADB reboot; results are separated below. The custom Punktfunk client/host were not included or modified.

## Build and automated checks

- JDK 17 / Android SDK 36 / NDK 27.0.12077973 debug APK compiled locally, including the ARM64 daemon built from source.
- Android lint passed across the app, core and all feature modules.
- JVM policy tests passed: multiple selections, isolated OFF, unrelated XML preservation, version advancement, escaping, malformed/duplicate policy rejection and invalid package rejection.
- Root transport tests passed: shell quoting, large stdin, specific early-exit diagnostics and bounded process timeout.
- Refresh collision test passed: known colliding package names are refused before invoking root.
- Eight isolated Wi-Fi recovery tests passed: normal completion, incompatible stock refusal before radio changes, retained prior-crash marker, settings failure/invalid read before any radio change, Android disable failure without unloading, unload failure without insertion, failed custom load with stock recovery reported as failure, and double-load failure retaining the pending marker. These simulate radio/kernel commands; they do not establish real driver loading.
- All packaged shell scripts passed shell syntax checks.

## Real device checks

Root policy/scripts were exercised through the same production Java repositories with an injected ADB transport; separate UI and installed-APK probes checked the actual app path. Private backups and raw outputs are excluded from Git and deliverables.

- OppoPilot installed, KernelSU granted, and the Overview successfully read supported device/root state.
- Audio: ON for two packages, OFF for one preserving the other, both pre-existing Punktfunk entries retained, and exact original override restored. SHA-256 matched the private initial override. Installed-APK AudioRepository also read both retained entries.
- GPU: 1025 MHz / IFPC 0 applied and read back, then stock -1 / IFPC 1 restored. Startup application was staged and disabled without reboot; final startup was off.
- Wi-Fi capability: 7→3→7 writes and metadata validation passed, without rebooting between them. Final configured value is 7.
- Wi-Fi driver: generated copy matched the known patched checksum. Adoption/install, apply, separate thermal command submission, disable, uninstall with stock load/interface recovery, reinstall and patched reapply completed. Backend update preserved flags/backups. Original vendor module remained untouched.
- Driver/service checks exposed the need to match KernelSU's full busybox interpreter path and to let the Wi-Fi HAL settle before re-enable. Corrected service matching stopped the legacy watcher; only the managed watcher remained. Android subsequently reported an associated Wi-Fi connection. A driver-load/wlan0 check alone was not treated as proof of association.
- Rumblebridge: staged migration, start, stop, uninstall, reinstall, backend update and restart completed. Original supervisor was stopped; only the managed supervisor and daemon remained. The existing configuration was retained.
- Installed-APK ControllerClient queried the new daemon, authenticated a temporary strength change and restored its original value. The controller was reported as waiting/no Kishi connected; physical vibration and Razer handover were not claimed tested.
- Developer helper adoption, disable and restaging preserved the current Android wireless-debug switch. At-boot behavior is unverified without reboot.
- Refresh: with OppoPilot foreground, compatible property/service writes through the **existing loaded Refresh Manager hook** produced observed 60.000004 Hz (mode 2) and 144.00002 Hz (mode 4). The prior property was restored. This validates interoperability, not post-reboot loading of OppoPilot's embedded hook.

## First reboot and startup correction

- The controller supervisor and native daemon started automatically. The wireless-debug helper logged successful activation on its first attempt; Android reported its wireless-debug switch enabled.
- The original audio override checksum remained unchanged. GPU remained at stock power level / IFPC 1.
- Vector's module log showed the old OPD2515 Refresh Manager loaded, not OppoPilot. Embedded-hook activation remains pending user selection and another reboot.
- The Wi-Fi service failed during startup with unavailable `/system/bin/sleep` and `/system/bin/rm` utilities, retaining its interrupted-operation marker. It did not report a successful boot load. The exact underlying mount/utility timing cause has not been established.
- The Wi-Fi boot entry now re-executes with KernelSU's BusyBox standalone applets. On-device validation confirmed those applets work even with an unavailable PATH. The failure marker was preserved separately before deliberate recovery; the updated backend was staged, the patched driver reapplied, and the current boot ID recorded. The pending marker cleared, one managed watcher remained, Android reported association, and the selected thermal command was submitted. This is recovery/runtime verification; automatic execution of the corrected script still requires another reboot.
- Build, lint, JVM checks and all eight simulated Wi-Fi recovery checks passed again. The corrected APK was installed after backing up the previously installed APK.

## Second reboot and targeted diagnosis

- Vector loaded only OppoPilot, with no old Refresh Manager module in the current boot log. With OppoPilot foreground, its refresh controls produced observed 60.0 Hz / mode 2 and 144.00002 Hz / mode 4. The prior property was restored. This verifies embedded-hook loading and behavior on this device.
- Controller and wireless-debug startup succeeded again; audio override checksum and stock GPU state remained unchanged.
- The first startup correction was insufficient. A detached reproduction isolated Android Binder rejecting commands that inherit root-private log file descriptors. Commands now use a pipe for settings reads and `/dev/null` for Wi-Fi control. State reads are validated before creating an interrupted-operation marker or changing the radio.
- BusyBox standalone mode also has its own unrelated `svc` applet. Android Wi-Fi control now explicitly invokes `/system/bin/svc` to avoid that collision. Boot failures are recorded in a private boot log rather than disappearing silently. No SELinux policy was weakened.

## Corrected backend reboot check

- The revised APK was backed up/installed, then the tablet was rebooted after informing the user.
- Vector again loaded only OppoPilot. The Wi-Fi service automatically loaded the checksum-verified patch, recorded the current boot ID and cleared its pending marker. One managed Wi-Fi watcher and one controller supervisor/daemon remained.
- The audio override checksum stayed identical, GPU stayed at stock power level / IFPC 1, optional GPU startup stayed off and the rejected buffer helper stayed disabled.
- Driver startup is established. Initial Wi-Fi association was delayed; an additional disable/enable request was issued before Android subsequently reported association. The watcher then submitted the retained thermal command, and the debug helper enabled wireless debugging on its first attempt. Reliable association without an additional reconnect request remains unverified.

## Wi-Fi usability update

- Replaced the navigation dropdown with visible feature tabs. The Wi-Fi page automatically reads status without changing device configuration.
- The installed UI showed access ON (saved setting), custom driver installed, custom driver applied this boot, startup ON, and connection Connected. Saved capability is explicitly separate from the negotiated link standard; driver application is a manager load record rather than a live binary fingerprint.
- The main screen hides redundant installation/application controls, identifies an up-to-date helper and puts maintenance under Advanced options. Confirmed those states in the installed Android view hierarchy and visually inspected the screen.
- Build/lint, JVM checks and eight Wi-Fi recovery tests passed. The previous APK was backed up before installing. Independent hashes/readback confirmed audio override, band configuration, Wi-Fi boot/runtime scripts and GPU state were unchanged by page inspection. No reboot or driver reload was performed for this UI update.

## Dashboard and Apps redesign (0.2.0-test)

- The default home is a responsive dashboard with feature-owned status/actions. Green ON and red OFF are also text-labeled; unknown states remain gray. Audio and display link to per-app controls rather than introducing a global override. A GPU startup switch is unavailable until a manual floor is selected.
- Reduced the persistent header/navigation height, removed the idle operation banner, and styled feature tabs/cards and shared controls consistently. Detailed feature pages now read status automatically.
- Apps automatically loaded 33 launchable apps on the connected tablet. Search filtered the list and retained known Punktfunk audio eligibility. Each row has an audio switch and refresh-rate selector; the list occupies most of the page.
- Installed-screen checks verified audio-switch and dashboard-switch cancellation preserved their states. Independent hash/readback compared audio override, band configuration, Wi-Fi boot/runtime scripts, controller configuration, GPU state and refresh properties against the private pre-test baseline.
- A confirmed dashboard GPU toggle applied 1025 MHz / IFPC 0 and refreshed to ON; toggling back restored stock -1 / IFPC 1 and refreshed to OFF. The original state was independently verified afterwards.
- The previous APK was backed up before installation. Build/lint, JVM checks and all eight simulated driver recovery tests passed. No Wi-Fi driver reload, audio-policy write or reboot was performed for the redesign.

## Usability redesign (1.0.0)

- New design system in `core`: semantic dark (default) and light palettes, type scale and shared components; theme toggle persisted per device. Every fix now carries a plain-language explanation (problem, how it is fixed, caveats) on its page and a one-line summary on its dashboard card. Wi-Fi, GPU, audio and display explanations restate the measurements in the Wi-Fi research README and this file, and say where effects are unmeasured.
- Navigation: side rail at ≥600 dp, tabs below. Confirmations name the action; progress shows a named blocking card; failures point to refresh/Recovery. GPU now has a read-only `startupEnabled()` repository read used by its page; no root write paths or scripts changed.
- Checked in the development container: all app, core and feature Java sources type-check with `javac` against the Android 16 framework jar (Robolectric `android-all` 16) with generated R stubs (the libxposed hook entry point excluded); JVM policy/root/display tests, the eight simulated Wi-Fi recovery tests and shell syntax checks passed.
- GitHub Actions (run 16) passed the full Gradle debug build including resource linking and the native daemon, Android lint, JVM tests, Wi-Fi recovery tests and shell syntax checks.
- Viewed on the tablet in 1.0.0 (see below). Not checked: a TalkBack pass.

## Setup checklist (1.0.0)

- Added a first-start checklist (also reachable from Recovery) with read-only checks: device model, Android 16 and ColorOS 16, KernelSU app (`me.weishu.kernelsu`), root via `id -u`, `/data/adb/ksu/bin/ksud`, KernelSU modules `zygisksu` and `zygisk_vector` (present, not disabled, not pending removal), and whether Vector loaded Ember's hook (its log, its module list and Ember's scope). Download links point to the official KernelSU, Zygisk Next and Vector GitHub releases. Missing items show numbered steps; the list re-checks when the user comes back to Ember.
- Run on the tablet with root granted (see below). Not checked: a real root-denied to root-granted transition.

## 1.0.0 on the tablet (October 20, 2026)

- Built locally (JDK 17, SDK 36, NDK 27.0.12077973) and installed in place over 0.2.0-test: the installed copy and the local build share the same debug signing certificate, so KernelSU's root grant, Vector's module state and Ember's settings were kept. The 0.2.0-test APK was backed up first. Launches showed no crash-buffer entries.
- The redesign was viewed on the tablet: dark theme, side rail, Dashboard, Controller and Wi-Fi pages, and the setup checklist.
- Setup checklist: all 4 required and 3 optional items ready. "Supported tablet" reads ColorOS 16.1.0 / Android 16 (`ro.build.version.oplusrom` is labeled `exported_default_prop` and readable by the app). Leaving Ember and coming back re-ran the checks by itself.
- Hook check: logcat's 256 KiB main buffer had rolled over within about a minute of boot, so the hook's lines were lost before the checklist ran. The hook now also logs through Vector, whose module log keeps them for the whole boot. After a reboot that log showed "Per-app refresh policy hook installed", and the checklist reported "Ember's hook loaded since the last reboot". The check runs Vector's daemon from its module folder with `--json` (about 0.4 s per call; 0.7 s for the whole check) and was also run against the tablet's real JSON output.
- `Shell.guard()` now also requires ColorOS 16; it was run on the tablet and passes.
- A maximum-effort code review of the 1.0.0 changes found 15 issues; 14 were fixed and one (the ColorOS property being unreadable by apps) was disproved on the tablet.
- Not checked on the tablet: the numbered setup steps and the "Show Vector's notification" button (they only appear for items that aren't ready, and every item was ready); the "Test the service only" message when the service isn't answering; physical Kishi vibration.

## Final state and limits

The managed Wi-Fi backend and controller daemon own their boot/runtime services, with original scripts/configuration retained outside service.d for recovery. The selected patched-driver behavior and existing thermal-workaround choice were retained. Configured band capability is 7; GPU is stock with new startup disabled; the rejected buffer helper remains disabled; original audio override and Punktfunk eligibility are retained. Old helper APKs are kept for deliberate migration/recovery, including the currently loaded refresh hook.

Not yet verified: reliable automatic post-boot Wi-Fi association and optional GPU startup; active-client raw/MMAP selection after reboot; new latency, power/thermal or throughput improvements; physical Kishi haptics/handover; abrupt power loss. Ordinary native config saves are now atomic and restore prior in-memory settings on save failure, but a forced filesystem-error case was not performed on the device.

This app consolidates controls; it does not establish a new performance improvement. It is development-signed, with production signing/release-channel work separate. Do not infer production or cross-firmware compatibility from one-device testing.
