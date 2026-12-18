# Samsung Android 17 and One UI 9

1. In **Settings → Apps → MyBand Personal → Permissions**, allow **Nearby devices**. Leave location access off unless a specific feature you enable needs it, such as supplying workout GPS from the phone.
2. Enable app notifications if you want connection and sync status. For phone notifications on the band, explicitly enable **Notification access** for MyBand Personal and choose which apps may forward alerts. Review text previews before enabling sensitive apps.
3. Enable automatic reconnect for the band and turn on **Settings → Automatic band sync**. It requests a sync on reconnect and uses WorkManager to request data about once an hour during an initialized connection. Android can defer the scheduled run. Open the app after first installation and initialise the band connection.
4. If background sync stops, open **Settings → Apps → MyBand Personal → Battery** and use **Unrestricted** where available. Under **Battery → Background usage limits**, remove the app from **Sleeping apps** and **Deep sleeping apps**. Add it to **Never auto sleeping apps** if the phone offers the option. [Samsung background app management](https://developer.samsung.com/mobile/app-management.html)
5. Verify reconnection with Bluetooth cycled and after a restart. Test screen-off sync as described in the [test report](TEST_REPORT.md). Force-stopping the app is a separate Android state. Open it again after using Force stop.

The in-app shortcut is **Settings → Samsung background setup**. Samsung menu labels may vary by device and firmware.
