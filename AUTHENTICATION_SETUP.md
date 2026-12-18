# Xiaomi authentication setup

Xiaomi server-based provisioning uses Mi Fitness for initial setup and supplies a per-device authentication key. Use the instructions for your own registered device and Xiaomi account. The app accepts a 16-byte key entered as 32 hexadecimal digits, optionally prefixed with `0x`. [Gadgetbridge Xiaomi pairing documentation](https://gadgetbridge.org/basics/pairing/huami-xiaomi-server/)

Enter the key in the pairing prompt. To replace it, open the band's settings from **Device**, then **Authentication** and the key row. Save the replacement and reconnect to start a new session. The band must be paired again with its current key after a factory reset or a vendor key change.

MyBand Personal encrypts the key using an AES-GCM wrapping key held in Android Keystore. The encrypted value stays in the app's no-backup directory. Enter the key again after restoring an app backup on a different install or phone. Keep any recovery copy in a password manager.

Use the Xiaomi / Mi Fitness method in the pairing documentation. A Zepp account export can return a UUID-shaped value that the Band 11 key prompt rejects. [Band 11 key setup report](https://codeberg.org/Freeyourgadget/Gadgetbridge/issues/7524)
