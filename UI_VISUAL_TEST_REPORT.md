# ZenPulse visual test report

The Android test environment was the x86_64 Android 17 phone emulator. The regular capture was 1080 × 2400 with default font scale. The compact capture was 864 × 1920 at 130% font scale.

## Design review

- The logo sheet compares three original marks. Android App info displayed the production artwork inside its circular adaptive mask. Source validation also checked all five square and round launcher densities, the 1024 px export and adaptive and splash safe zones. [Logo concepts](branding/previews/logo-concepts.png)
- The light and dark Home and Studio screens were visually reviewed. At 130% font scale the activity card stacked and both rings and status remained available by scrolling. The full-screen Studio preview had a readable dismiss control.
- The measured text and control combinations were above 4.5:1 in the shipped palette. The lowest of the evaluated pairs was secondary text on the light surface at 6.05:1. The bundled Manrope bold font contains the tabular numeral feature.
- A clean Android emulator user showed onboarding once and went to Home after **Explore ZenPulse**. Relaunching that profile went directly to Home. [Onboarding](branding/previews/android/onboarding.png)

## Release verification

- JDK 21, Gradle 9.8.2 and Android SDK 37 assembled the signed release. Release-vital lint reported zero errors and warnings with the project baseline. All 12 targeted watch face compatibility and installer JVM tests passed.
- Android package inspection verified `com.personal.myband`, the ZenPulse launcher label, version 1.2.0 and version code 10200. APK signature verification matched the v1.1.0 certificate. Packaged assets passed ZIP integrity, font licence and all 30 Studio preview digest checks. [Signed APK](result/ZenPulse-v1.2.0.apk) · [SHA-256 checksum](result/SHA256SUMS.txt)
- Android 17 installed ZenPulse over MyBand Personal v1.1.0 and retained its saved Automatic band sync preference. The final signed build opened all five tabs, toggled sync, showed connection diagnostics and opened pairing setup. The empty Workouts screen showed its empty message without presenting a recorded date.
- With aeroplane mode active and Wi-Fi disabled, the final build opened Studio and a collection tab, searched locally, displayed full-screen previews and retained a favourite after restart.
- A cold-launch recording captured the Android splash, and a separate debug visual run exercised the AMOLED preference and measured a black content canvas. [Splash](branding/previews/android/splash.png) · [AMOLED Home](branding/previews/android/home-amoled.png)

## Android captures

- [Home light](branding/previews/android/home.png) · [Home dark](branding/previews/android/home-dark.png) · [Compact layout and 130% text](branding/previews/android/activity-dark-compact-text130.png)
- [Studio light](branding/previews/android/studio.png) · [Studio dark](branding/previews/android/studio-dark.png) · [Detail](branding/previews/android/studio-detail.png) · [Full-screen view](branding/previews/android/studio-fullscreen.png)
- [Health](branding/previews/android/health.png) · [Workouts](branding/previews/android/workouts.png) · [Device](branding/previews/android/devices.png) · [Settings](branding/previews/android/settings.png) · [Android App info and launcher mark](branding/previews/android/android-app-info.png)

## Hardware boundary

The test environment had no paired wearable or Samsung device. Live heart rate, SpO2, sync, notification forwarding, power-management behavior, populated activity rings and Samsung One UI rendering need physical testing. ZenPulse Studio still contains 30 offline preview designs. Wearable installation remains gated by package verification.
