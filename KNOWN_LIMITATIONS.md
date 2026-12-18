# Known limitations

- Band 11 CN was tested on a Samsung SM-A576B running Android 17 with firmware `4.100.179`. Mi Fitness and ZenPulse attempted to use the same Bluetooth Classic connection, and ZenPulse remained at **Waiting for reconnect**. With Mi Fitness's Nearby devices permission turned off, ZenPulse `1.2.1` reconnected after the APK upgrade, completed encrypted authentication and saved a sync with one file processed and zero file errors. [Pairing guide](DEVICE_PAIRING_GUIDE.md)
- Available sensor history, sleep stages, workout data, controls, real-time data and recovery fields depend on firmware and available parsers. Cloud-generated Mi Fitness fields, including some recovery and sleep scores, can be absent. Full parity and complete transfer coverage remain unproven.
- The engine reuses GreenDAO as the SQLite ORM and Material 3 Views for the UI. Device charts inherit the upstream date ranges and available chart types. Time display depends on the system setting where the upstream formatter supports it.
- The diagnostics screen reports file-level transfer counters. Per-record insert counts, duplicates skipped and the negotiated transport version are not available in that report.
- The CSV ZIP and JSON exports cover local Band 11 activity, daily summaries, manual measurements, sleep, available HRV and workout summaries. Use the SQLite or ZIP backup for broader restore coverage and the workout export UI for routes and workout samples.
- Initial provisioning and retrieval of the authorised key require access to the owner account. The release requires encrypted Band 11 authentication and declines a cleartext BLE authentication service.
- Firmware installation is disabled for Band 11. The current testing scope includes preserving the wearable firmware.

- Sleep summary v6 and freestyle workout summary v12 are known gaps for some firmware revisions. A daily step total can be available even when the band provides no minute-by-minute steps. In that case the app shows the total on supported screens and leaves the timeline and Health Connect coverage to the minute records it actually received. [Sleep v6](https://codeberg.org/Freeyourgadget/Gadgetbridge/issues/7375) · [Workout v12](https://codeberg.org/Freeyourgadget/Gadgetbridge/issues/7602) · [CN step totals](https://codeberg.org/Freeyourgadget/Gadgetbridge/issues/7450)

## Band 11 CN pairing timeout

ZenPulse `1.2.1` reports whether Bluetooth connection or band setup timed out. If Bluetooth times out and Mi Fitness has Bluetooth permission, the pairing screen links to that app's Android settings. [Pairing flow](app/src/main/java/nodomain/freeyourgadget/gadgetbridge/activities/pairing/DevicePairingViewModel.kt)
