# Changelog

## 1.0.0 — October 20, 2026

First public release. Ember combines the earlier single-purpose OPPO Pad Mini tools (Refresh Manager, Low-latency audio, Wi-Fi 7 Toggle, GPU Clock Floor and the Wi-Fi driver fixes) and Rumblebridge into one app.

- **One app for every fix:** per-app refresh rate, low-latency audio, Wi-Fi 7 / 6 GHz access, the no-multi-link Wi-Fi driver, the Wi-Fi thermal workaround, GPU clock floor, Kishi rumble and wireless debugging after reboot.
- **Setup checklist:** on first start, Ember checks the tablet, ColorOS 16, KernelSU, root, Zygisk Next, Vector and its own hook, without changing anything. Missing items get numbered steps and buttons that open the right place, and the list checks again when you come back.
- **Explained fixes:** every fix says what goes wrong, how Ember changes the device, and what to keep in mind, next to its controls.
- **Dashboard:** what is on, off or unknown, at a glance. Nothing changes until you confirm it.
- **Dark by default**, with a light theme, a side rail on tablets and tabs on narrow screens.
- **ColorOS 16 only:** root operations refuse to run on other firmware.

Tested on one OPPO Pad Mini (OPD2515_16.0.10.500, ColorOS 16.1.0, KernelSU). See [docs/VERIFICATION.md](docs/VERIFICATION.md) for what was and wasn't checked.
