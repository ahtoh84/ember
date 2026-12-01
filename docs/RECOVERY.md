# Recovery and migration

Keep USB ADB available during Wi-Fi/controller lifecycle tests. Inspect current state and backups before any manual repair. Do not delete another project's service.d files or clear all KernelSU modules.

## Wi-Fi

The manager stores the pre-migration boot helper at `/data/adb/oppopilot/wifi/legacy-boot.sh` with its recorded hash. Generated driver and backend files are separate from the untouched vendor module.

- Disable stops reapplication; it does not unload a running patched driver or prove thermal thresholds reverted.
- Uninstall stops known watchers, reloads the stock vendor driver, checks for wlan0, and removes only the manager boot entry/generated driver. It keeps the original loader backup outside service.d so it cannot reinstall the patch at the next boot.
- A `pending` marker means a driver operation did not reach a known completion. Automatic boot retry is skipped. Use the Wi-Fi page's *Finish the interrupted change*: it holds the Wi-Fi lock (so no swap can be running), clears the marker only when this kernel boot's verified load record matches the interrupted target and that module and wlan0 are present, and otherwise reloads and checks the stock driver. Don't remove the marker by hand. On a temporary root, never reboot fully to clear it.
- After a KernelSU soft reboot the kernel, its modules and the boot id stay. The startup helper keeps a patched driver already verified for this boot; it takes `/data/adb/oppopilot/wifi.lock` (with `boot-owner`) while it swaps, and app operations wait up to 60 s for it. A boot-held lock whose owner has died is removed.
- Unknown INI bind mounts block driver operations. This manager adds none. A third-party override must be reviewed/removed before a stock fallback can be called stock.
- If both requested and stock loads fail, keep the recovery marker and use USB recovery. The stock vendor module is never patched in place; reboot without the enabled custom loader provides the original driver path.
- Thermal changes must send all fields. The stock documented command is `42 6 9 90 105 100 20 0`, while the old workaround is `42 6 9 118 125 100 20 0`. Reloading Wi-Fi firmware clears firmware-only state. There is no verified threshold-readback claim.

BandCapability changes preserve a private original file and use the validated old stock backup before changing the single setting. An unexpected failure after replacement attempts to restore the preceding bytes and label; failure retains the lock backup. Do not reboot after an unresolved persist write error.

## Audio

The original Audio Manager root store is reused. Restore pre-manager backup restores that exact original override; Restore Stock deliberately refuses if an override existed before the original manager. External policy/firmware changes or an incomplete transaction block writes. Keep the baseline and lock transaction files for inspection. MMAP changes are not complete until reboot, even after policy readback/audio restart.

## Controller

Original boot and config backups are retained under `/data/adb/oppopilot/controller`. Stop disables the managed supervisor and releases the virtual controller; uninstall removes its boot entry/native asset but preserves config/backup. The legacy root service is not automatically re-enabled. Keep only one supervisor. A staging update takes effect on Start/reboot; it does not replace an already running process in place.

The supervisor's running marker records boot identity, avoiding a previous boot's stale lock preventing future startup. Same-boot ambiguity stops automatic startup; an explicit Stop/Start clears the owned lock after stopping known supervisors/daemon.

Razer ownership is a daemon setting. Handover/take-back should be tested with a real Kishi; replug if the device's haptics interface remains silent. Do not install the unused legacy DroidDeck hook alongside the virtual-pad path.

## Refresh

Keep the old Refresh Manager hook until deliberately switching to Ember in Vector. Disable the old module, enable the new module only for System Framework, reboot, and verify an active foreground application. Keep only one hook. If startup is affected, disable the module through Vector/KernelSU recovery. Persistent properties are inert without a hook.

## GPU and optional debugging

Restore stock GPU clears Ember's known startup application and sets floor -1 / IFPC 1. Old GPU app startup/watcher preferences are separate; turn them off before handing ownership over. No UI-based foreground watcher is carried over.

Developer tools explicitly back up/adopt the old wireless-debug boot entry. Staging or removing boot recovery does not change the current Android switch. Reconnect recovery is another independent opt-in. Keep the original Android pairing/approved-network protections.

## Removing Ember itself

Use feature-specific uninstall/restore actions first. Removing the APK alone does not remove root services, reset persistent Wi-Fi/audio choices or disable a loaded Vector hook. Keep original helper APKs until this migration and reboot verification are complete. The custom Punktfunk client and host are outside this app's installation/removal scope.
