# Pair Xiaomi Smart Band 11 CN

1. Provision the band in Mi Fitness with the Xiaomi account that owns it, using its Mainland China region if required by the CN unit. Retrieve your own band key using the [authentication guide](AUTHENTICATION_SETUP.md).
2. After retrieving the key, open Android **Settings → Apps → Mi Fitness → Permissions → Nearby devices** and choose **Don't allow**. This prevents Mi Fitness from reconnecting in the background while ZenPulse uses the band. Keep the current Mi Fitness pairing and key.
3. Turn on Bluetooth and open **ZenPulse → Home → Pair Smart Band 11**, or use the add control on **Device**. Grant Nearby devices when Android prompts. Keep the band nearby and select the matching **Xiaomi Smart Band 11** entry. Compare its advertised suffix with the band or phone information before pairing.
4. Enter the authorised 32-hexadecimal-character key. Accept the Bluetooth pairing prompt if shown. The upstream Band 11 configuration defaults to Bluetooth Classic for the session.
5. In **Device**, verify the state reaches connected and initialized and that the reported battery and firmware match the band. In **Home**, select **Sync now** and wait for the progress notification to finish.
6. Open **Settings → Connection diagnostics**. Check the authentication result and the latest locally saved data time before using recorded activity.

If pairing times out before Bluetooth connects and Mi Fitness can still use Bluetooth, select **Open Mi Fitness settings** on the pairing screen, change the permission, then return and select **Retry**. To switch back to Mi Fitness, disconnect the band in ZenPulse and allow **Nearby devices** again in Mi Fitness. If the band is missing in discovery, check Bluetooth and the ZenPulse permission and keep the band awake. If ZenPulse reports an authentication error, verify the key and firmware.
