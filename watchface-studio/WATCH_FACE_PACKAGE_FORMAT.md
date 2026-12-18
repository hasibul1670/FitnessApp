# Watch face package format

Band 11 CN uses Xiaomi Vela watch face assets. Published inspection of standard CN firmware documents a little-endian container beginning with the bytes 5A A5 34 12, a preview pointer, a face ID, per-face definitions and raster resources. Formats vary between factory and market files. The examined single-face resources use RLE payloads and include bitmap digit resources. The open source report describes alternative tooling and one independent standard-CN installation, but its individual single-face and multi-face format notes have differing validation levels. [Band 11 Lab](https://github.com/xaiojie/band11-lab/tree/main/watchface)

The py-moodface Band 11 profile uses the same compiler settings as its Band 10 profile. It documents data bindings for clock, steps, activity calories, heart rate, distance and battery. Its documented map does not establish SpO2, freshness, invalid-value rendering, or the exact live behaviour on Band 11 CN. Its wearable build requires a separate closed-source compiler. [py-moodface reference](https://github.com/changyy/py-moodface/blob/main/docs/reference.md)

A Band 11 .face editor also documents sample-based packaging for wallpaper and time. Its documented encodings include indexed PNG and JPEG. The project uses about 3.5 MB as a practical budget. Its installation routes differ from this app’s authenticated transfer path. [Band 11 watch face maker](https://github.com/AIR-pixel/miband11-watchface-maker/blob/main/README_EN.md)

A shared panel size or structurally readable file is insufficient proof of matching firmware and dynamic fields. An independent calibration on firmware 4.100.139 reports six custom faces and an ExceedQuantity response for a seventh. This app does not assume a storage count. [Band 11 calibration](https://github.com/sohamashodiya/miband-dev)

Maximum upload size, exact supported sources, signing requirements for generated packages and transfers of these specific designs remain unverified. The project generator makes PNG assets and a catalogue. The APK contains zero wearable packages.
