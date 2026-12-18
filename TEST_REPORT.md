# Test report and hardware procedure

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
