# Source provenance

Ember consolidates the following Mokomis projects. Original research is preserved in its repositories; no vendor firmware/driver files or custom Punktfunk code are included here.

- [Audio Manager / audio research](https://github.com/Mokomis/opd2515-low-latency-audio), implementation commit `19a374962d3f6ba0b28132873ff75dd71342002a`: GPL-3.0-only. Policy editor and guarded audio store adapted to the shared root executor.
- [Refresh Manager](https://github.com/Mokomis/opd2515-refresh-manager), inspected at `6706783`: GPL-3.0. Hook and legacy property mapping adapted; strict device guard, method preflight and partial-install hook cleanup added.
- [Wi-Fi 7 Toggle](https://github.com/Mokomis/WiFi-7-Toggle), `f7afdb38fff4edd60447dcf1fba19e6d2425315c`: GPL-3.0. Capability behavior reimplemented with preservation of unrelated edits and staged metadata/rollback.
- [GPU Clock Floor](https://github.com/Mokomis/adreno-clock-floor), `04eb68beec4a72e533808c6191d2ffe99ed04c80`: GPL-3.0-only. Manual behavior and supported choices adapted; root-side rollback and opt-in startup helper added. The unreliable Android watcher is not used.
- [Wi-Fi research/helpers](https://github.com/Mokomis/opd2515-wifi-fix), `3b2fe9ae17f549a474f79a05a4c9548ddd3ed19a`: retained license in THIRD_PARTY_LICENSE_WIFI_RESEARCH.txt. Exact-byte patch recipe and optional wireless-debug helper adapted; lifecycle/supervisor implementation is new.
- [Rumblebridge](https://github.com/Mokomis/rumblebridge), `ee612c47cc88427c7e1931466b4f458371142d84`: MIT, retained in THIRD_PARTY_LICENSE_RUMBLEBRIDGE.txt. Native daemon adapted to root-only Ember control-token storage and atomic configuration saves; settings rollback when persistence fails. No legacy DroidDeck hook or developer probe listener is included.
- Interface icons (`op_ic_*.xml` vector drawables) are paths from Google's [Material Design icons](https://github.com/google/material-design-icons), outlined style, via the `@material-design-icons/svg` 0.14.13 package: Apache-2.0. Only the path data was converted into Android vector drawables; license retained in THIRD_PARTY_LICENSE_MATERIAL_ICONS.txt.
- Gradle wrapper scripts/JAR are the standard Gradle 8.11.1 wrapper, with notices retained in the scripts/distribution.

The binary driver hashes in source identify compatibility, not redistribution of driver content. Runtime random tokens and Android debug signing private keys are not source assets.
