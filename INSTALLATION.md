# Install on Samsung

1. Transfer [MyBand-Personal-v1.1.0.apk](result/MyBand-Personal-v1.1.0.apk) to the phone via USB or a file transfer you control. The SHA-256 hashes are in [SHA256SUMS.txt](result/SHA256SUMS.txt).
2. Open the release APK in **My Files**. If prompted, allow installation for **My Files** in **Settings → Install unknown apps**. Follow Samsung's documented Auto Blocker procedure if the phone explicitly prevents the install. You can re-enable the protection and revoke the source permission after installation. [Samsung installation help](https://www.samsung.com/us/support/troubleshoot/TSG10001914/)
3. Open **MyBand Personal** and grant **Nearby devices** at setup. Allow app notifications to see the connection and sync status. Set up [band pairing](DEVICE_PAIRING_GUIDE.md).
4. Install future signed releases over the existing app to keep its local data. A release update needs the same release signing certificate, the same package ID and an increased version code.

The release package is `com.personal.myband`. The [debug APK](result/MyBand-Personal-Debug.apk) uses `com.personal.myband.debug` and a debug signing key. Use one package at a time when connecting to the band.

For ADB installation on an authorised testing phone, use:

```powershell
adb install -r .\result\MyBand-Personal-v1.1.0.apk
```

Open **Home → Watch faces** for the offline Band 11 CN catalogue. [Watch face guide](watchface-studio/WATCH_FACE_INSTALLATION_GUIDE.md)
