# Changelog

## 1.5.0

- Added 30 watch faces with a 12-hour clock and larger fitness readings. The original 30 keep their designs and device IDs.
- Studio starts a bundled watch face transfer from one Install tap. The detail view can remove an inactive Studio face to free a slot if the band reaches its watch face limit.
- Home keeps Sync now available for a paired band and reconnects automatically while the app is open. Automatic sync runs on open, on reconnect and once a minute while the band is ready.

## 1.4.0

- Bundled installable watch faces for all 30 original ZenPulse Studio designs. Install a design from its card and use the Installed tab to switch between previews. The Device page focuses on band controls.
- Added automatic reconnect on foreground entry and sync on open and every minute in the foreground. **Sync now** remains available for manual sync.

## 1.3.0

- Removed Donate and About from navigation.
- Redesigned Device with direct watch face actions and grouped Settings with color modes.
- Added local Band 11 CN watch face import through the Android document picker.

## 1.2.1

- Added a Smart Band 11 pairing timeout with messages for Bluetooth connection and band setup failures.
- Added a shortcut to Mi Fitness app settings when its Nearby devices permission can let it reconnect in the background.

## 1.2.0

- Rebranded the app as ZenPulse with a new logo, local Manrope fonts, adaptive icons and an Android splash.
- Added daily activity rings fed by stored Band 11 readings, a first-run setup screen and a shared light, dark and AMOLED palette.
- Updated ZenPulse Studio with collection tabs and a full-screen view of the 30 offline previews.
- Signed with the existing release key and retained the Android application ID.

## 1.1.0

- Added the Band 11 CN watch face gallery with 30 offline previews, favourites and recent views.
- Restricted installed-face management to recognised Band 11 CN identifiers. Bundled designs have preview-only status.

## 1.0.0

- Base updated to the tagged Gadgetbridge 2026.11.1 release with Xiaomi Smart Band 11 support.
- Added MyBand Personal branding, Home, Health, Workouts, Device and Settings navigation, and the Home sync control.
- Added Android Keystore-backed Band 11 authentication, sanitized connection diagnostics and post-persistence activity acknowledgement.
- Added Band 11 CSV and JSON export, Samsung setup guidance and private release packaging.
- See the [upstream changelog](GADGETBRIDGE_CHANGELOG.md) for inherited protocol, parser and UI changes.
