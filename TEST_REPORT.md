# Test report and hardware procedure

## Build and APK verification

The Windows build used JDK 21, Gradle 9.8.2, Android Gradle Plugin 9.4.1 and Android SDK 37.0. Gradle assembled the debug app, release app and debug instrumentation APK. Packaged application source is at Git commit `25f3b68`.

| APK | Verified package | Size | Signing schemes verified |
| --- | --- | ---: | --- |
| MyBand-Personal-v1.0.0.apk | `com.personal.myband` | 23,944,835 bytes | v1, v2, v3 |
| MyBand-Personal-Debug.apk | `com.personal.myband.debug` | 57,886,638 bytes | v1, v2 |

Both APKs passed signature verification and 16 KiB native-library alignment checks. The APKs contain ARM64 and x86_64 native libraries and declare Nearby devices permissions. The packaged manifests omit the Internet permission. Full file digests are in [SHA256SUMS.txt](result/SHA256SUMS-v1.0.0.txt). Release-vital lint reported zero errors and warnings with the upstream baseline enabled.

## Android 17 emulator

- The x86_64 Android 17 emulator installed the debug and signed release APKs, opened the app, switched among all five tabs, toggled automatic sync, displayed connection diagnostics, opened pairing setup and relaunched the app.
- A dedicated Android instrumentation APK tested the Keystore-backed store with synthetic credentials. The round trip, replacement, tamper rejection and deletion checks passed.
- The Android Nearby devices denial flow returned to the pairing requirements screen with both Bluetooth permissions denied.
- Granting Nearby devices opened Bluetooth discovery with system Location disabled and the app's location permissions denied. This was verified in the updated debug build and checked again in the updated signed release.
- Installing the updated signed APK over the previous test build retained a saved automatic-sync preference. The release signing certificate matched across both builds.

The full debug lint pass did not produce a report on this Windows host. Android Gradle Plugin's whole-project `JoinEffectDetector` was still running after eight minutes. The resumed invocation started the same analysis again and was stopped. Release-vital lint completed for the APK build.

## Automated JVM suite

The final run executed 2,572 tests. There were 2,528 passes, 42 skips and two failures. The Xiaomi suites had 253 passes and two skips. This included the Band 11 key format and the file acknowledgement regression cases. The mainline logging test confirmed that attempts to enable raw logs leave the file appender absent and the root logger off.

Both failures were in `HgtTileLibraryTest`, which covers replacing and deleting terrain elevation files. Windows held the memory-mapped file open during those operations. The Gradle HTML report is at `app/build/reports/tests/testMainlineDebugUnitTest/index.html`.

The Windows rerun used a local Robolectric SDK directory without spaces and LF line separators for fixture comparisons. The temporary Gradle init file also set the test timezone to UTC. These settings applied to the test JVM only.

## Physical validation

No physical Samsung phone or Xiaomi band was connected to the build machine. The emulator can exercise Android installation, startup, permission and navigation flows. It cannot confirm this wearable's connection, firmware capabilities or synchronization coverage.

| Test | How to run on the Samsung phone | Expected result |
| --- | --- | --- |
| Fresh installation | Install the signed release, launch it, and open the five top-level tabs | Correct app name and package, working navigation and empty states before pairing |
| Permission denial | Deny Nearby devices, open the pairing screen, then enable Nearby devices and retry | Scan stays gated until permission is granted |
| First pairing | Follow the [pairing guide](DEVICE_PAIRING_GUIDE.md) with Mi Fitness disconnected | The detected model matches Band 11, the authorised key authenticates, and the band initializes |
| Identity and battery | Compare Device status with the wearable's battery and firmware | Values agree within expected battery refresh timing |
| Current and historical activity | Walk, record a spot reading and save a workout. Include an overnight session for sleep. Sync in the app. | Supported readings appear with the correct day and times. Values can be compared with existing Mi Fitness history. |
| Repeat and interrupted transfer | Note the displayed totals, sync twice and then toggle Bluetooth mid-transfer and retry | Stored history persists and repeats do not inflate totals |
| Screen-off background | Leave an initialized session active, turn off the screen, record new activity and wait for the configured sync interval | New local data appears without opening Mi Fitness |
| Bluetooth recovery and restart | Cycle Bluetooth and restart the phone with auto reconnect enabled | The connection recovers and can save additional data. Check the [Samsung settings](SAMSUNG_SETUP.md) if it stalls. |
| Notification permissions | Enable notification access manually. Select one app and send a test alert. Repeat with it deselected and with previews disabled. | Only allowed apps forward alerts and previews follow the chosen setting |
| Backup, export and restore | Export JSON, CSV ZIP and a full data backup to a device folder you control. Restore the backup on a test installation. | Health export contains only known records. Backup restores stored history. The band asks for its key separately. |
| Upgrade | Back up data and install a higher-version APK signed by the same release key | Local history and the current band credential remain available |

Record phone model, Android version, One UI version, band firmware, expected and observed behavior, and sanitized diagnostics for each failure. Keep key material and health exports private.
