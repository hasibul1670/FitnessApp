# Watch face test report

## Preview and catalogue verification

On the build machine, `python watchface-studio/generators/render.py` rendered every design with 00:00, 23:59, five-digit steps, four-digit calories, three-digit heart rate, two- and three-digit SpO2, and battery at 0% and 100%. Text bounds and intersections are checked during rendering. The default renders show unavailable readings. The 30 entries render at 424 × 1040 and can be inspected at 212 × 520 and thumbnail sizes. The contact sheet was reviewed after the SpO2 label was corrected.

`python watchface-studio/tests/check_catalog.py` passed the 30-entry uniqueness, collection counts, CN target, PNG dimensions, transparent corner and SHA-256 checks. The check accepts an APK path to validate the shipped assets.

The gallery stores favourites and recently viewed items in Android SharedPreferences. Installed and active faces are derived from the authenticated device list. The Android smoke test is `tools/test-myband-emulator.ps1`.

## Android build and update

- Release and debug APKs assembled on Windows with JDK 21, Gradle 9.8.2 and Android SDK 37. Release-vital lint reported zero errors and warnings with the existing baseline enabled.
- The 12 targeted JVM tests passed. The cases cover exact mainland product IDs, shared and Global model rejection, initialized-device requirements, and rejection of unverified files at the native Band 11 resolution.
- The APK catalogue check passed for both outputs. The release APK is `com.personal.myband`, version 1.1.0, version code 10100. The release passed signature and 16 KiB alignment checks. Its signing certificate matches v1.0.0. [SHA-256 digests](../result/SHA256SUMS-v1.1.0.txt)
- On an Android 17 x86_64 emulator, the signed APK installed over v1.0.0 and retained its saved Automatic band sync setting. The UI test opened the gallery and detail, searched the catalogue and verified favourite persistence after restart with aeroplane mode enabled and Wi-Fi disabled. It also exercised the five existing tabs, the sync toggle, diagnostics, and pairing entry.

## Physical hardware

A Samsung phone running One UI 9 and a physical Band 11 CN were unavailable for this release. Authentication, device-reported region, switching, deletion, live metrics, storage limits, upload progress, cancellation and recovery require that hardware. The packaged designs have preview-only status. The CN allowlist intentionally requires a device-reported product identifier.
