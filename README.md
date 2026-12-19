# ZenPulse

ZenPulse is a fitness companion for the **Xiaomi Smart Band 11 CN**. It brings daily activity, health readings, workout history, and a customizable watch face studio into one Android app. Your synced fitness history is stored on your phone.

**Hasibul Islam** · [hasibul.dcc@gmail.com](mailto:hasibul.dcc@gmail.com) · [Portfolio](https://hasibul-islam365.netlify.app/)

## Fitness at a glance

- **Home** shows today's steps, active calories, heart rate, and SpO₂. Readings appear as the band sends them or when sync retrieves a new measurement.
- **Health and Workouts** give you a place to explore your recorded measurements and review past sessions.
- **Band sync** runs when you open ZenPulse and every minute while the app is open and the band is ready. Tap **Sync now** to refresh manually.
- **Themes** include light, dark, minimal dark, and AMOLED.

## ZenPulse Studio

Browse **60 offline watch faces** across fitness, dark, and light collections. Open a face to preview it, adjust text size, switch between 12-hour and 24-hour time, or choose a pure black or white background. Tap **Save & Install** to send your design to the band.

<p align="center">
  <img src="app/src/main/assets/watchfaces/dark/d01.png" alt="Pure Black watch face" width="105">
  <img src="app/src/main/assets/watchfaces/dark/d12.png" alt="Berry Voltage watch face" width="105">
  <img src="app/src/main/assets/watchfaces/fitness/f11.png" alt="Track Ready watch face" width="105">
  <img src="app/src/main/assets/watchfaces/fitness/f14.png" alt="Energy Sprint watch face" width="105">
  <img src="app/src/main/assets/watchfaces/fitness/f15.png" alt="Endurance watch face" width="105">
</p>

<p align="center">
  <img src="app/src/main/assets/watchfaces/white/w01.png" alt="Pure White watch face" width="105">
  <img src="app/src/main/assets/watchfaces/white/w11.png" alt="Sky Paper watch face" width="105">
  <img src="app/src/main/assets/watchfaces/white/w13.png" alt="Mint Studio watch face" width="105">
  <img src="app/src/main/assets/watchfaces/white/w14.png" alt="Peach Arc watch face" width="105">
  <img src="app/src/main/assets/watchfaces/white/w15.png" alt="Lilac Sheet watch face" width="105">
</p>

## Get started

Install the signed ZenPulse APK on your Android phone, pair your Smart Band 11 CN, and open **Home → ZenPulse Studio** to try a face. Use the guides for [installation](INSTALLATION.md), [pairing](DEVICE_PAIRING_GUIDE.md), and [watch face setup](watchface-studio/WATCH_FACE_INSTALLATION_GUIDE.md).

## Build the Android app

Use JDK 21 and the Android SDK platform 37 with build tools 36.0.0 and 37.0.0. Open the repository in Android Studio and select the `mainlineDebug` variant, or build it from PowerShell.

```powershell
.\gradlew.bat :app:assembleMainlineDebug
```

See the [architecture](ARCHITECTURE.md), [Android design system](ZENPULSE_DESIGN_SYSTEM.md), and [changelog](CHANGELOG.md).
