# Architecture

MyBand Personal is a source fork of Gadgetbridge 2026.11.1 at upstream commit `0a56a2c2a2e9c1ceb0b80703bd35b5cb28e5647f`. The Band 11 coordinator and the inherited Xiaomi transports use the existing Protobuf message schemas, nonce/HMAC authentication and AES-CCM session handling. Bluetooth Classic is the Band 11 default, with Xiaomi BLE transport options where the firmware advertises a supported service. Band 11 groups device configuration through the matching coordinator and feature checks.

The fork retains the connection foreground service, Android companion integration, notification listener, health data fetcher, workout decoders, GreenDAO SQLite schema and migrations, and Health Connect integration. Device files are validated and parsed before the optional acknowledgement. Dashboard widgets and charts read through the same persistent sample providers. Android key storage, data export and sanitized diagnostics are integrated with those paths.

The current UI uses the existing Material 3 Views stack and Kotlin/Java interop. It adds five destinations, a band status and sync card, a capability-based health screen, and settings shortcuts. Keeping the whole fork preserves coordinated behavior between protocol, SQLite, settings, Bluetooth state and parsers. Reusing isolated protocol classes would require replacing those interfaces; a standalone implementation would also require Band 11 CN captures and independent protocol verification.

The build compiles against Android 17 API 37.0 and retains upstream target SDK 35 and minimum SDK 23. The mainline manifest removes direct Internet access. Android permissions gate optional notifications, GPS-related functions and Health Connect. The phone's system-selected file destination receives exports only after a user action.

See [Bluetooth permissions](https://developer.android.com/develop/connectivity/bluetooth/bt-permissions), [background communication](https://developer.android.com/develop/connectivity/bluetooth/ble/background) and [Android 17 runtime changes](https://developer.android.com/about/versions/17/behavior-changes-all).
