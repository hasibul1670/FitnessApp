# Watch face test report

## ZenPulse 1.5.0

All 60 previews and packages matched the signed APK catalog. The original 30 packages retained their digests. The 30 additions passed clock and sensor rendering checks, including midnight, noon and evening in 12-hour format.

The Samsung reconnected to the Band 11 CN on app launch. The initial activity sync completed and a second transfer completed 60.5 seconds later. A tap on **Sync now** completed a separate transfer.

One tap on **Install** reached the Band 11 CN. The band rejected the request during preparation with status 7, the watch face quantity limit. [Watch face preparation status definitions](https://github.com/AstralSightStudios/AstroBox-NG-Module-Pb/blob/main/protos/xiaomi/wear_common.proto)

## ZenPulse 1.4.0

All 30 generated packages passed binary identity, preview dimension, digest and packer round-trip checks. Their embedded Lua loaded with a simulated display and accepted clock, valid sensor values and out-of-range readings without rendering beyond the 212 × 520 canvas.

The original **Pure Black** package was transferred to the paired Band 11 CN (`q66cn`, firmware `4.100.179`). The band reported it active, and the user confirmed that its design and clock were visible.

On the same band, Studio opened the bundled **Stealth Pro** package in the installer. After transfer, Studio’s **Installed** tab showed **Stealth Pro** as active and **Pure Black** with the **Use face** action. On the Samsung phone the first two foreground sync transfers completed about 63 seconds apart.

## Preview and catalogue verification

On the build machine, `python watchface-studio/generators/render.py` rendered every design with 00:00, 23:59, five-digit steps, four-digit calories, three-digit heart rate, two- and three-digit SpO2, and battery at 0% and 100%. Text bounds and intersections are checked during rendering. The default renders show unavailable readings. The 30 entries render at 424 × 1040 and can be inspected at 212 × 520 and thumbnail sizes. The contact sheet was reviewed after the SpO2 label was corrected.

`python watchface-studio/tests/check_catalog.py` passed the 30-entry uniqueness, collection counts, CN target, PNG dimensions, transparent corner and SHA-256 checks. The check accepts an APK path to validate the shipped assets.

The gallery stores favourites and recently viewed items in Android SharedPreferences. Installed and active faces are derived from the authenticated device list. The Android smoke test is `tools/test-myband-emulator.ps1`.

## Android build and update

- Release and debug APKs assembled on Windows with JDK 21, Gradle 9.8.2 and Android SDK 37. Release-vital lint reported zero errors and warnings with the existing baseline enabled.
- The 12 targeted JVM tests passed. The cases cover exact mainland product IDs, shared and Global model rejection, initialized-device requirements, and rejection of unverified files at the native Band 11 resolution.
- The APK catalogue check passed for both outputs. The release APK is `com.personal.myband`, version 1.1.0, version code 10100. The release passed signature and 16 KiB alignment checks. Its signing certificate matches v1.0.0. [SHA-256 digests](../result/SHA256SUMS-v1.1.0.txt)
- On an Android 17 x86_64 emulator, the signed APK installed over v1.0.0 and retained its saved Automatic band sync setting. The UI test opened the gallery and detail, searched the catalogue and verified favourite persistence after restart with aeroplane mode enabled and Wi-Fi disabled. It also exercised the five existing tabs, the sync toggle, diagnostics, and pairing entry.

## ZenPulse 1.3.0 on physical hardware

The signed APK upgraded in place on a Samsung SM-A576B running Android 17 and reconnected to an authenticated Smart Band 11 running firmware 4.100.179. The band reported the shared regulatory model M2616B1. The China Mi Fitness record for that band identified q66cn, which was entered once in the new model confirmation dialog.

**Device → Change face** opened Installed watchfaces and returned eight visible entries from the band. **Device → Install file** opened Android Files and accepted an existing 212 × 520 Xiaomi package into the review screen, showing its image, name and install confirmation. The test ended at confirmation. Upload completion and activation of a new face remain unverified. The 30 bundled designs remain preview images.

After the user authorized removing Stealth Pro, Studio confirmed its removal. A single Install tap transferred Track Ready successfully with result 0 and the refreshed device list reported Active on band. After the daily summary correction, Home showed 594 steps at 20:38, replacing the incomplete minute sample count. A visual comparison with the physical band remains for the user.
