# Changelog

## 1.2.5 — December 6, 2026

- **Setup checklist: generic across KernelSU forks.** The "KernelSU-based root provider" check now accepts `ksud` at either `/data/adb/ksud` or `/data/adb/ksu/bin/ksud`, so forks that ship only the canonical path no longer fail it. It also no longer assumes KernelSU specifically or mentions unlocking the bootloader. It now accepts any KernelSU-based manager (KernelSU, KernelSU Next, SukiSU Ultra/Nova, BakaSU, YukiSU, FinaSU) — detected by the shared `/data/adb/ksud` when the app can't see the package — and points to Shark-en for temporary root.

## 1.2.4 — December 6, 2026

- **In-app updater, in the Updates tab.** Ember checks its GitHub releases and installs a newer one in place with root. It installs only an APK that matches the release's published SHA-256 and is signed by the same key as the running copy, so a tampered or foreign APK is refused; it never downgrades and asks first. The source is hard-locked to the project's repo (github.com only). When a newer release is detected, the dashboard shows a dismissible "Update available" banner with one-tap update. (Self-update only works between builds signed with the same key, e.g. release-to-release.)

## 1.2.3 — December 6, 2026

- **Gemini: protect it, and detect/fix if disabled.** The Google app routes the assistant/voice session through Gemini (`com.google.android.apps.bard`), so if it gets disabled the power button and Hey Google break — and re-enabling it alone doesn't recover until a soft reboot. Gemini is now in the "Protect Google apps" guard, and the Google Integrations page shows a Gemini row with a one-tap **Enable Gemini** (which flags a soft reboot) when it's disabled.

## 1.2.2 — December 2, 2026

- **Not tied to one firmware build.** Every fix runs on any ColorOS 17 (Android 17); the exact-build checklist item is informational. Tested only on OPD2515_17.0.0.103(CN01), but expected to work on newer exploitable ColorOS 17 builds. A feature that hooks an OPPO internal class (most likely per-app refresh) may stop working if a future build renames it, failing quietly rather than breaking anything.
- **The custom Wi-Fi driver now works on any ColorOS 17 build, not just the one shipped.** Ember reads the tablet's own stock driver, finds the two no-multi-link guard branches in it (`WifiDriverPatch`, a Java port of `scripts/find-wifi-offsets.py`), and patches from those offsets. It refuses, untouched, only if a guard is missing or ambiguous. The hardcoded-checksum gate is gone; the computed checksums are recorded per build and checked before every load.
- **The firmware checklist item is informational, not a blocker.** Every fix runs on ColorOS 17; only the custom Wi-Fi driver cared about the exact build, and it now adapts.

## 1.2.1 — December 1, 2026

- **Voice Match note:** the "Hey Google" explanation and confirmation now say to set up Voice Match once in the Google app.
- **"Hey Google" and the power-button assistant no longer stop working after a while.** ColorOS's background freezer (Hans) was freezing the Google app's voice process, so neither feature could respond. While either switch is on, Ember stops Hans freezing the Google app only; other apps and Android's own freezer are untouched.
- **Block system updates**, the first card on the dashboard and its own page. It disables OPPO's update app (`com.oplus.ota`) so an OTA can't replace the firmware build Ember depends on. Turning it off re-enables the app.
- **Breeno is disabled automatically** while Circle to Search, "Hey Google" or the power-button assistant is on: the assistant and its screen recognition. ColorOS's general AI engine (`com.oplus.aiunit`) is left alone because other features use it. When all three are off, Ember re-enables only the packages it disabled itself.

## 1.2.0 — December 1, 2026

- **One exact firmware.** Root operations accept ColorOS 17 on Android 17 only (ColorOS 16 dropped). A new setup-checklist item checks for the tested build `OPD2515_17.0.0.103(CN01)` and kernel `6.12.69-android16-6-g242e1a07f878-ab15865446-4k`. The Wi-Fi driver patch, thermal command and hooks were made for that build, and other builds are untested.
- **Fork of [Mokomis/ember](https://github.com/Mokomis/ember)** with the changes below.
- **Google Integrations tab**, merged from ColorCTS: Circle to Search on the gesture bar (hold time and delay; no vibration setting, since this tablet has no vibration motor), "Hey Google", power button for the assistant, and protection of Google's apps from the HeyTap store. Runs in Ember's own Vector module; ColorCTS settings can be imported. Everything starts off, and nothing can be turned on while ColorCTS is still enabled in Vector.
- **LHDC allowlist in the Audio tab**, replacing the separate `lhdc_allowlist` module: pick paired headphones or enter address prefixes, import the module's list, save and apply without a reboot.
- **Soft reboot instead of reboot.** Ember never starts a full reboot (it would lose a temporary root). Recovery's Reboot button is now a KernelSU soft reboot, a Soft reboot item is always in the side bar, and settings that need one show a dismissible banner instead of rebooting.
- Ember's Vector scope now also lists System UI, System Launcher and Google (needed only for Google Integrations).
- **Device setup steps from the ColorCTS port now run in Ember** instead of by hand over adb, each confirmed and read back:
  - **Set up Vector:** turns off ColorCTS and MiCTS, turns Ember on, and saves its scope with System UI, System Launcher and Google. Saving again also fixes Vector forgetting the scope after a re-root.
  - **Enable Google app**, **Make Google the assistant** (Android's assistant role) and **Let the assistant see the screen** ("Use text from screen" / "Use screenshot").
  - **Power-button switch** also turns on ColorOS's own "hold power for assistant" setting (`speech_assist_power_wakeup`), and turning it off puts the earlier value back.
  - **LHDC:** mounts in init's mount namespace (`nsenter -t 1 -m`), so Bluetooth sees an apply from the app. It can **restart Bluetooth**, and reads back the codec actually in use.
  - **Animation speed** (Display page): 1×, 0.5×, 0.25× or off for all three Android animation scales.
  - MiCTS now counts as a conflict, like ColorCTS.
- **Removed the vibration setting:** the tablet has no vibration motor.
- **Soft-reboot notice is a brief one-liner** that hides itself after a few seconds and appears only when a new kind of change is saved. The dot on the side bar's Soft reboot button stays as the reminder.
- **Wi-Fi: ColorOS 17 driver port carried over** from the build that was on the tablet (`ember-cos17-v2`): stock driver `9e3f0c…`, patch offsets `0x4a8e60`/`0x3e1e98`, patched `a5e66a…`, ColorOS 17 thermal command `67 4 88 …`, and `scripts/find-wifi-offsets.py`. The ColorOS 16 driver is no longer accepted by the patch. Band access records its own stock baseline instead of requiring the old WiFi-7-Toggle backup.
- **Wi-Fi: soft reboots no longer reload the driver or strand it half-changed.** After a soft reboot the startup helper keeps a patched driver that's already loaded and verified for this kernel boot. While it swaps drivers it holds Ember's Wi-Fi lock, and app operations wait for it instead of stopping it mid-swap. Before, that could leave a `pending` marker that blocked every driver control. A new *Finish the interrupted change* action on the Wi-Fi page clears such a marker when this boot's verified load matches the running driver, and otherwise reloads and checks the stock driver. Install the new startup helper with the Wi-Fi page's Update action.

## 1.1.0 — November 6, 2026

- **ColorOS 17 (Android 17) accepted.** One shared firmware rule (`core/Firmware.java`) now drives the setup checklist, every root operation, the audio guard, the refresh hook and the GPU startup helper. It accepts ColorOS 16 on Android 16 and ColorOS 17 on Android 17, and refuses mismatched pairs.
- **Not yet tested on a ColorOS 17 device.** See README, *ColorOS 17*.
- **Wi-Fi driver patch still ColorOS 16 only:** the stock-driver checksum check is unchanged, and the refusal message now says the firmware ships a different driver.
- **GPU startup helper updated** to accept ColorOS 17. If you enabled GPU startup on 1.0, turn it off and on again to install the new helper.
- New `FirmwareTest`: the Java rule, the root-shell rule and the GPU boot helper agree on supported, unsupported and mismatched firmware.

## 1.0.0 — October 20, 2026

First public release. Ember combines the earlier single-purpose OPPO Pad Mini tools (Refresh Manager, Low-latency audio, Wi-Fi 7 Toggle, GPU Clock Floor and the Wi-Fi driver fixes) and Rumblebridge into one app.

- **One app for every fix:** per-app refresh rate, low-latency audio, Wi-Fi 7 / 6 GHz access, the no-multi-link Wi-Fi driver, the Wi-Fi thermal workaround, GPU clock floor, Kishi rumble and wireless debugging after reboot.
- **Setup checklist:** on first start, Ember checks the tablet, ColorOS 16, KernelSU, root, Zygisk Next, Vector and its own hook, without changing anything. Missing items get numbered steps and buttons that open the right place, and the list checks again when you come back.
- **Explained fixes:** every fix says what goes wrong, how Ember changes the device, and what to keep in mind, next to its controls.
- **Dashboard:** what is on, off or unknown, at a glance. Nothing changes until you confirm it.
- **Dark by default**, with a light theme, a side rail on tablets and tabs on narrow screens.
- **ColorOS 16 only:** root operations refuse to run on other firmware.

Tested on one OPPO Pad Mini (OPD2515_16.0.10.500, ColorOS 16.1.0, KernelSU). See [docs/VERIFICATION.md](docs/VERIFICATION.md) for what was and wasn't checked.
