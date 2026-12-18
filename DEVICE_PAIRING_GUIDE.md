# Pair Xiaomi Smart Band 11 CN

1. Provision the band in Mi Fitness with the Xiaomi account that owns it, using its Mainland China region if required by the CN unit. Retrieve your own band key using the [authentication guide](AUTHENTICATION_SETUP.md).
2. After retrieving the key, stop Mi Fitness from holding an active Bluetooth connection. Avoid unbinding or factory resetting the band during this test because it may invalidate the key and discard band history.
3. Turn on Bluetooth and open **MyBand Personal → Home → Pair Smart Band 11**, or use the add control on **Device**. Grant Nearby devices when Android prompts. Keep the band nearby and select the matching **Xiaomi Smart Band 11** entry. Compare its advertised suffix with the band or phone information before pairing.
4. Enter the authorised 32-hexadecimal-character key. Accept the Bluetooth pairing prompt if shown. The upstream Band 11 configuration defaults to Bluetooth Classic for the session.
5. In **Device**, verify the state reaches connected and initialized and that the reported battery and firmware match the band. In **Home**, select **Sync now** and wait for the progress notification to finish.
6. Open **Settings → Connection diagnostics**. Check the authentication result and the latest locally saved data time before using recorded activity.

If discovery shows no results, check Bluetooth and Nearby devices, keep the band awake, and retry with Mi Fitness stopped. If discovery finds the band but authentication fails, recheck the key and the firmware. For a manually added or previously bonded device, use the correct device type and choose Bluetooth Classic in Device connection settings if required. The [upstream Xiaomi troubleshooting page](https://gadgetbridge.org/basics/topics/xiaomi-protobuf/) covers firmware-dependent transport selection.
