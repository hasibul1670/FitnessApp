# ZenPulse

A private Android companion for Xiaomi Smart Band 11, based on Gadgetbridge 2026.11.1. ZenPulse saves activity and workout history locally and uses the Xiaomi protocol engine for discovery, authentication, background communication and band controls. Band 11 CN behavior requires the physical validation described below.

- **Install** — [Installation](INSTALLATION.md), [pairing](DEVICE_PAIRING_GUIDE.md), [authentication](AUTHENTICATION_SETUP.md), and [Samsung background setup](SAMSUNG_SETUP.md).
- **Validate** — [Compatibility matrix](FEATURE_COMPATIBILITY_MATRIX.md), [test report and hardware procedure](TEST_REPORT.md), and [known limitations](KNOWN_LIMITATIONS.md).
- **Develop** — [Architecture](ARCHITECTURE.md), [progress](DEVELOPMENT_PROGRESS.md), [changelog](CHANGELOG.md), and [licence notices](OPEN_SOURCE_NOTICES.md).

## Branding

[Brand guidelines](ZENPULSE_BRAND_GUIDELINES.md) · [Android design system](ZENPULSE_DESIGN_SYSTEM.md) · [Logo assets](LOGO_ASSET_GUIDE.md) · [Visual testing](UI_VISUAL_TEST_REPORT.md)

## Build

Install JDK 21 and the Android SDK packages `platforms;android-37.0`, `build-tools;36.0.0`, and `build-tools;37.0.0`. Open the repository root in Android Studio and use the `mainlineDebug` variant. In PowerShell, set `JAVA_HOME` and `ANDROID_HOME` to the installed locations or pass the tool locations to the signing script.

```powershell
.\gradlew.bat :app:assembleMainlineDebug :app:assembleMainlineRelease
.\gradlew.bat :app:testMainlineDebugUnitTest :app:lintMainlineDebug
.\tools\build-myband.ps1 -SkipBuild
```

The last command verifies and copies APKs to `result`. Run the script without `-SkipBuild` to assemble and package both builds in one command. See [signing key management](SIGNING_KEY_MANAGEMENT.md) before moving the project or making future release builds.
