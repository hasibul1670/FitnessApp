# Xiaomi Smart Band 11 CN compatibility

Research baseline is Gadgetbridge 2026.11.1. The upstream Band 11 coordinator inherits the Band 10 transport and protocol options, and matches the advertised name `Xiaomi Smart Band 11 [0-9A-F]{4}`. PR 7054 records authentication on firmware `4.100.139` and hardware `M2616B1`. The report provides no region-by-region feature results. Each hardware row below still needs validation with this Band 11 CN and its Samsung phone.

| Area | Source-level implementation and evidence | Hardware status |
| --- | --- | --- |
| Discovery and connection | Android discovery, Band 11 name match, Bluetooth Classic preferred, inherited Xiaomi BLE transport with firmware-dependent GATT characteristics | Upstream initialized one Band 11 |
| Provisioning | Initial Mi Fitness registration, device-specific Xiaomi key and nonce challenge | Upstream initialized one Band 11 |
| Encryption | Xiaomi HMAC key derivation and AES-CCM support in the shared Xiaomi protocol | Depends on the transport negotiated by firmware |
| Device status | Battery and firmware via Xiaomi system protobuf messages, hardware revision when reported | Upstream reports known firmware and hardware |
| Steps, distance, calories and activity goals | Xiaomi activity files and daily totals, offline chart aggregation | Field coverage pending |
| Heart rate, SpO2, stress and sleep | Xiaomi health settings and historical activity parsers, charts for supported samples | Sample availability, live reporting and sleep-stage coverage pending |
| Workouts and GPS | Xiaomi summary and detail parsers, workouts screen, GPS when supplied by band or phone | Workout layouts and per-sport fields pending |
| Sync and reconnect | Device service, manual pull, background fetch and per-file transfer | Reboot, screen-off and interrupted transfer pending |
| Notification forwarding | Android Notification Listener Service and Xiaomi notification messages | Per-app forwarding, preview and incoming-call behavior pending |
| Band settings | Alarms, find band, display and health options exposed by firmware capability checks | Capability by firmware pending |
| Health Connect | Upstream opt-in export of supported local record types | Device permissions and repeat sync pending |
| Recovery, HRV, VO2 max and cloud metrics | Individual fields depend on the firmware response and matching parser. Treat absent readings as unavailable. | Coverage unknown |
| Android 17 / One UI 9 | Official SDK 37.0 exists. The fork compiles against it using the upstream target SDK 35. | Samsung runtime behavior pending |

Sources: [Band 11 support PR](https://codeberg.org/Freeyourgadget/Gadgetbridge/pulls/7054), [Gadgetbridge 2026.11.1](https://codeberg.org/Freeyourgadget/Gadgetbridge/releases/tag/2026.11.1), [Xiaomi device list](https://gadgetbridge.org/gadgets/wearables/xiaomi/), [Xiaomi protobuf support](https://gadgetbridge.org/basics/topics/xiaomi-protobuf/), [Android 17 SDK](https://developer.android.com/about/versions/17/setup-sdk), [Samsung background app management](https://developer.samsung.com/mobile/app-management.html).

## CN and firmware findings

- In issue 7450 a Smart Band 11 NFC CN unit reported a valid daily step total with zero steps in the available per-minute files. A Global unit reported valid per-minute steps. MyBand Personal uses the band’s recorded daily value in day totals when the per-minute sum is zero. It keeps intraday graphs and Health Connect step records based on available minute measurements. [CN and Global comparison](https://codeberg.org/Freeyourgadget/Gadgetbridge/issues/7450)
- Reviewed upstream `master` at `c9750aef43fdc7889eeec1017a578788dc8f0963`. Its new daily-summary validity check corroborates empty v5 summary files. The fork protects existing totals from an empty v5 summary.
- The Band 11 connection defaults to Classic SPP UUID `1101`. The inherited BLE v2 implementation recognizes service `FE95` with characteristics `005E` and `005F`. BLE v1 recognizes several Xiaomi-specific sets documented in `XiaomiUuids.java`. Exact GATT exposure on this CN band requires a physical scan.
- Upstream issues document sleep summary v6 failures on newer firmware and workout summary v12 gaps. These layouts require verified parsers and hardware validation. [Sleep v6](https://codeberg.org/Freeyourgadget/Gadgetbridge/issues/7375) · [Workout v12](https://codeberg.org/Freeyourgadget/Gadgetbridge/issues/7602)
