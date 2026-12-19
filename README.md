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

![A grid of ZenPulse fitness, dark, and light watch faces](watchface-studio/contact-sheet.png)

## Get started

Install the signed ZenPulse APK on your Android phone, pair your Smart Band 11 CN, and open **Home → ZenPulse Studio** to try a face. Use the guides for [installation](INSTALLATION.md), [pairing](DEVICE_PAIRING_GUIDE.md), and [watch face setup](watchface-studio/WATCH_FACE_INSTALLATION_GUIDE.md).

## Build the Android app

Use JDK 21 and the Android SDK platform 37 with build tools 36.0.0 and 37.0.0. Open the repository in Android Studio and select the `mainlineDebug` variant, or build it from PowerShell.

```powershell
.\gradlew.bat :app:assembleMainlineDebug
```

See the [architecture](ARCHITECTURE.md), [Android design system](ZENPULSE_DESIGN_SYSTEM.md), and [changelog](CHANGELOG.md).
