# Logo asset guide

Editable SVG lockups are in [branding/logo](branding/logo). Choose the primary, horizontal, stacked, dark, light, black or white variant. Wordmarks are SVG paths, so they render without a font installed. The symbol and light/dark lockups have transparent PNG exports. The 1024 × 1024 PNG is in [branding/icons](branding/icons).

Run `python branding/generate.py` with Pillow and fontTools to regenerate the SVG, bitmap, vector and font outputs. The checked-in Manrope variable font supplies the logo wordmark and static Android fonts. [Manrope licence](branding/typography/OFL.txt)

The five Android launcher densities ship square and round 48, 72, 96, 144 and 192 px fallback icons. The mainline adaptive foreground and monochrome mark fit inside the Android 66 dp safe zone within the 108 dp layer. The centered splash mark fits inside the 192 dp circle of a 288 dp transparent vector. Single-colour notification vector assets are rendered by Android. [Android adaptive icons](https://developer.android.com/develop/ui/compose/system/icon_design_adaptive) · [Android splash screen dimensions](https://developer.android.com/develop/ui/views/launch/splash-screen)
