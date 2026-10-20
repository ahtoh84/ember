# Ember

**One root app that fixes what holds the OPPO Pad Mini (OPD2515) back, especially for game streaming.**

> **ColorOS 16 only, for now.** Ember has only been tested on ColorOS 16 (V16.1.0, build OPD2515_16.0.10.500) on one tablet. Its fixes target that firmware, and Ember refuses to make changes on anything else.

**Version 1.0** · [Download](https://github.com/Mokomis/ember/releases/latest) · [What was tested](docs/VERIFICATION.md) · [Recovery](docs/RECOVERY.md)

## Why Ember exists

The OPPO Pad Mini has the hardware for a great small tablet for game streaming: a 144 Hz screen, Wi-Fi 7 and a capable Adreno GPU. Out of the box, ColorOS and the stock firmware hold much of that back:

- ColorOS chooses each app's refresh rate itself, so games and streaming apps can run below 144 Hz, and there is no setting to change it.
- Only apps on two vendor allowlists may use Android's low-latency audio paths. Everything else gets extra delay.
- The Wi-Fi configuration hides the 6 GHz band, where Wi-Fi 7's widest channels live.
- On a Wi-Fi 7 network the link narrows from 320 MHz to 80 MHz whenever traffic is light, so a game stream coming back from a quiet moment arrives on a link too narrow to carry it.
- A faulty Wi-Fi temperature sensor on the tested tablet briefly pauses Wi-Fi about ten times a minute, even when the tablet is cool and idle.
- Between frames the GPU slows down and powers off, so every frame starts on a cold GPU.
- Android sees the Razer Kishi V3 Pro as a controller without motors, so games can't make it rumble.

None of these are hardware limits. Each comes down to an allowlist, a configuration value or a firmware behavior that root access can change, carefully, once you know exactly what to change. I worked them out one at a time while setting up my own tablet for game streaming, and ended up with six separate root tools. Ember replaces them with one app: one root grant, one dashboard that shows what is actually switched on, shared safety checks, and one place to undo every change.

I built Ember for my own tablet and I'm sharing it because the same problems affect every OPPO Pad Mini owner who streams games. It has been tested on one tablet, so read [what has and hasn't been tested](docs/VERIFICATION.md) before you rely on it.

## What it fixes

| Problem | What Ember does |
|---|---|
| ColorOS picks each app's refresh rate | Lets you choose Adaptive, 60, 120 or 144 Hz per app, through a small hook loaded by Vector |
| Low-latency audio only for allowlisted apps | Adds the apps you choose to both ColorOS audio allowlists, keeping every other entry |
| 6 GHz networks hidden | Turns on the 6 GHz band in the radio's configuration, keeping the rest of the file |
| Wi-Fi 7 link narrows to 80 MHz at light load | Loads a copy of the tablet's own Wi-Fi driver, changed to connect without multi-link, so the width never switches |
| Wi-Fi pauses from a faulty temperature sensor | Raises the firmware's throttle points above the false readings (only helps while the tablet is fairly cool) |
| Cold GPU at the start of every frame | Sets a minimum GPU clock and keeps the GPU from powering off between frames, while you want it |
| Razer Kishi V3 Pro can't rumble | Runs Rumblebridge, which gives games a controller that can rumble and passes the rumble to the Kishi's motors |
| Wireless debugging switches off at every boot | Optionally turns it back on after each boot |

Every fix is optional and off until you turn it on. In the app, each one explains the problem, how Ember changes the device, and what to keep in mind.

## How it treats your tablet

- **Nothing changes until you confirm it.** Opening a screen only reads the current state. Every change names what it will do and asks first.
- **Changes are checked.** Ember reads each change back and rolls it back if it doesn't match. The one exception is the Wi-Fi thermal command: the firmware can't report its thresholds, so Ember can only confirm the command was sent.
- **Originals are kept.** Files are backed up before they change, and every fix has a way back to stock in its own screen or in Recovery.
- **Exact device, exact firmware.** Root operations refuse to run unless the tablet is an OPD2515 on Android 16 and ColorOS 16. The Wi-Fi driver copy is only made if your stock driver matches the exact expected checksum, and the original is never modified.
- **No vendor files shipped.** The driver change is made on your tablet, from your tablet's own driver.
- **No tracking.** No analytics, ads, accounts or remote services. The only network use is local, between the app and its rumble service.

## What you need

- An OPPO Pad Mini (OPD2515) on ColorOS 16 / Android 16.
- Root with [KernelSU](https://kernelsu.org), which means an unlocked bootloader. Other root solutions aren't supported.
- For per-app refresh rates only: [Zygisk Next](https://github.com/Dr-TSNG/ZygiskNext) and [Vector](https://github.com/JingMatrix/Vector).

The setup checklist that opens on first start checks each of these and walks you through anything missing, step by step.

## Install

1. Download `Ember-1.0.0.apk` from the [latest release](https://github.com/Mokomis/ember/releases/latest) and install it. Unlock the tablet and approve ColorOS's install prompt if it asks.
2. In **KernelSU → Superuser**, turn on root for **Ember**.
3. Open Ember and work through the **setup checklist**, then tap **Proceed**.
4. Use the **Dashboard** to see what is on, and each feature's page to change it. **Apps** holds the per-app refresh rate and audio choices.

Ember was called **OppoPilot** before 1.0 and keeps the same package ID (`dev.mokomis.oppopilot`), so installing over it keeps its root grant, Vector scope and settings. If you used the older single-purpose tools, Ember picks up their saved refresh-rate and audio choices and recognizes their startup helpers. Keep them installed until you've switched each fix over, and never run the old Refresh Manager hook alongside Ember's.

## Features in detail

- **Setup checklist:** on first start Ember checks, without changing anything, that this is a supported tablet, that the KernelSU app is installed, that Ember has root, that KernelSU is the root provider, and that Zygisk Next, Vector and Ember's hook are in place for per-app refresh rates. Each item is ticked or marked; anything missing gets numbered steps for doing it in KernelSU or Vector, with an official download link and buttons that open KernelSU or bring up Vector's notification. The list checks again by itself when you come back to Ember; you then tap Proceed. Rerun it from Recovery.
- **Explained fixes:** every fix states the problem it addresses, how Ember changes the device to fix it, and its costs and unverified parts, right next to its controls.
- **Dashboard:** live state of every fix, grouped by feature with active/off/unknown counts, text-labeled green ON / red OFF / gray unknown pills and switches, and links to each page. Actions stay unchanged until confirmed; saved choices and observed runtime states are labeled separately.
- **Dark by default:** a modern dark theme with a remembered light-theme toggle; side-rail navigation on tablets and tabs on narrow screens.

- **Apps:** a shared searchable launcher catalogue with app icons, names and packages, a "customized only" filter, and per-app Adaptive / 60 / 120 / 144 Hz and MMAP/raw audio eligibility.
- **Wi-Fi:** persistent Wi-Fi 7/6 GHz capability, stock band restore, exact-hash guarded driver generation/install/update/apply/disable/uninstall, and separate firmware thermal-workaround controls.
- **GPU:** supported manual floors, readback/rollback, stock restore and opt-in one-shot application at startup. No unreliable Android foreground watcher is carried over.
- **Controller:** Rumblebridge native-service install/update/start/stop/uninstall, authenticated haptic settings, test requests and Razer handover. The underlying controller-forwarding daemon remains independent of the UI. You may not need it: in XInput mode the Kishi is an Xbox-style pad, but this tablet's kernel lacks `CONFIG_JOYSTICK_XPAD_FF`, so Android finds no motors. Moonlight forks (Artemis, Artemide) work around that with their own driver ("Xbox 360/One USB gamepad driver" and "Override native Xbox gamepad support" on, Auto XInput Mode off in Razer Nexus), reported by a user but not tested here. The standalone open-source [Rumblebridge](https://github.com/Mokomis/rumblebridge) (MIT) remains an alternative, with its own control panel for status and settings.
- **Developer tools:** opt-in wireless-debugging boot/reconnect recovery, preserving the existing Android pairing/network rules.
- **Recovery:** protected baselines, ownership/conflict checks, pending-operation inspection, local operation history and explicit reboot control.

Opening a screen does not change device settings or migrate services. The existing buffer experiment is recognized and remains disabled. There is no global “optimize everything” action.

## Setting up each fix

### Refresh hook

Refresh control still needs Zygisk Next and Vector/libxposed API 102. To switch the embedded hook:

1. In Vector, disable **OPD2515 Refresh Manager**.
2. Enable **Ember**, scoped only to **System Framework** (`system`).
3. Reboot deliberately and verify a foreground app at 60/120/144 Hz.

Never run both refresh hooks together. The old loaded hook can serve Ember's compatible properties before migration. The app does not silently edit Vector's database or reboot. Known launcher-package hash collisions are refused before any write; the inherited legacy hash namespace is preserved for compatibility.

### Audio

ON gives attribute `0` in both ColorOS audio lists. The client still chooses and requests its supported path. A save briefly interrupts sound. Raw changes need audioserver restart; MMAP changes require a later reboot. Existing Audio Manager backup/ownership state is reused. Restore Stock refuses to remove an override that predated that manager; Restore pre-manager backup preserves the original configuration.

### Driver and service migration

Use the visible feature tabs to navigate. Wi-Fi reads status automatically: saved access, driver installation, last successful load this boot, startup choice and connection are shown separately. **Install custom driver** appears when installation is missing; **Apply custom driver now** appears when no patched load is recorded this boot. Startup-helper maintenance is under **Advanced options** (or shown when an update is available). Installation backs up a recognized original helper; **Apply custom driver now** (Wi-Fi) or **Start** (controller) activates it. Driver application/removal disconnects Wi-Fi; keep USB ADB available. A generated driver is built from the device's own stock module; no OPPO driver binary is distributed.

The Wi-Fi no-MLO patch and firmware thermal workaround are separate choices. Adoption preserves a recognized existing thermal choice; fresh installation does not enable it. The workaround raises thresholds and has heat-dependent limitations; it is not a universal Wi-Fi optimization. GPU startup is opt-in and independent of the old app's startup setting; disable that old setting before enabling the replacement.

About the thermal workaround: one of the Wi-Fi chip's seven sensors (sensor 6) now and then reads 60–112 °C while the chip is really at 38–40 °C, and on stock thresholds (90 / 105 °C) each false reading pauses transmission for 15–100 ms, about ten times a minute. That happens at any temperature, including on an idle tablet. Raising the thresholds to 118 / 125 °C removed the pauses with the chip at 38–40 °C (a one-minute ping test found no stalls in three runs, versus 3–6 stalls of about 100 ms on stock; the shorter pauses don't show up in that test). The false readings add on top of the chip's real temperature, though: in one run with the chip at 57–62 °C after about 15 minutes of streaming, a reading of 119 °C crossed 118 °C and the pauses returned: 2 stalls of about 290 ms each in 30 seconds. Where between 40 and 60 °C it starts to fail hasn't been measured. A chip that really overheats is throttled 28 °C later than stock. All of this comes from one OPPO Pad Mini, one firmware build (OPD2515_16.0.10.500) and one router; the sensor fault may be a defect of that one unit and may not apply to other OPPO Pad Minis, let alone other OPPO, OnePlus or realme devices. Even where it happens, the pauses are short enough that you may never notice them unless you watch bandwidth while game streaming; the workaround just makes sure they aren't an issue.

Boot helpers are root-owned files under `/data/adb/oppopilot` and `/data/adb/service.d`. They continue without the UI; removing the APK does **not** uninstall root services or revert persistent configuration. Use each feature's removal/restore controls first. No unrelated service.d files are removed.

## Build and checks

Requires JDK 17, Android SDK platform 36, NDK **27.0.12077973**, and Gradle/SDK dependencies available locally or downloadable.

```sh
./gradlew assembleDebug lintDebug
./tests/run-jvm-tests.sh
python3 tests/test_wifi_recovery.py
```

Set `ANDROID_HOME` to your SDK. `ANDROID_NDK_HOME` can override the default SDK NDK location. The ARM64 controller daemon is compiled from C into generated assets; prebuilt native/vendor binaries and signing keys are not committed. Output: `app/build/outputs/apk/debug/app-debug.apk`.

Release APKs are signed with the author's own key. Android only installs an update over an app signed with the same key, so an APK you build yourself can't replace an installed release, and the other way round; uninstall first to switch (this loses Ember's root grant, Vector scope and history, but not root helpers or device settings).

## Expansion and privacy

See [architecture](docs/ARCHITECTURE.md), [adding a feature](docs/ADDING_A_FEATURE.md) and [AGENTS.md](AGENTS.md). The module registry hosts future OPPO tools without changing the root executor or navigation.

No analytics, advertisements or remote services. INTERNET permission is used for Rumblebridge's **localhost UDP** protocol; VIBRATE enables the Android gamepad test. No package-usage/background-app tracking is requested. App discovery uses scoped launcher visibility. Tokens are generated on-device and never logged or shipped. Private device backups and raw test data stay outside this repository.

## Projects Ember replaces

Ember combines these earlier tools. They are archived and no longer updated, but their source and research stay online:

- [opd2515-refresh-manager](https://github.com/Mokomis/opd2515-refresh-manager): per-app refresh rate
- [opd2515-low-latency-audio](https://github.com/Mokomis/opd2515-low-latency-audio): low-latency audio allowlists, and the research behind them
- [WiFi-7-Toggle](https://github.com/Mokomis/WiFi-7-Toggle): Wi-Fi 7 / 6 GHz access
- [adreno-clock-floor](https://github.com/Mokomis/adreno-clock-floor): GPU clock floor
- [opd2515-wifi-fix](https://github.com/Mokomis/opd2515-wifi-fix): Wi-Fi driver and thermal fixes, and the measurements behind them

[Rumblebridge](https://github.com/Mokomis/rumblebridge), which Ember's rumble service is adapted from, stays a separate open-source project with its own control app. The Punktfunk game-streaming client and host are not part of Ember.

## License and provenance

GPL-3.0-only for the manager; the adapted Rumblebridge daemon retains its MIT notice. See [third-party notices](THIRD_PARTY_NOTICES.md), [GPL license](LICENSE) and retained upstream licenses. Complete corresponding source is included in this repository and source packages.
