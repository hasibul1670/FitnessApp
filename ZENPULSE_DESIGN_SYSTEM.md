# ZenPulse Android design system

## Colour and typography

| Role | Dark | Light |
| --- | --- | --- |
| Canvas | #080E15 | #F7FAFA |
| AMOLED canvas | #000000 | #F7FAFA |
| Card | #111E27 | #FFFFFF |
| Raised dark surface | #192831 | #E2EEED |
| Primary text | #F4F8F8 | #142129 |
| Secondary text | #A6B9BF | #52666B |
| Primary control | #43E6BA | #006B57 |
| Active energy | #FFAA55 | #8A4900 |

The semantic palette also defines coral #FF647C for heart rate, blue #63AFFF for SpO2, violet #A58BFA for sleep and gold #E9C46A for stress. Accessible light-theme shades are declared in the Android resources. Components resolve Material container and text roles from the host theme. Users can keep their system theme, choose light or dark, enable AMOLED black, or select their own accent. 

Manrope is bundled under the SIL Open Font License. Display and screen headings use bold Manrope at Material headline and title sizes. Metrics use tabular numerals with 22–26 sp for the main values. Supporting labels and body text follow the Material 3 type scale and Android font scaling. [Typeface licence](branding/typography/OFL.txt)

## Layout and state

- Home pairs a branded header with device status, one pairing or sync action and a Studio shortcut. Its daily card uses two clockwise rings and reads the selected day's stored steps and active calories. Empty readings are explicit. The card stacks when space or larger text requires it.
- The five existing navigation destinations remain Home, Health, Workouts, Device and Settings. Health and workout charts retain their existing axes, granularity, filters and data.
- Studio groups its local previews with scrollable collection and saved-item tabs. Search and sorting stay above the grid. Details offer a separate full-screen preview and announce wearable package availability.
- Cards use 20 dp radii on Home with 16 dp margins and flat tonal surfaces. Controls maintain 48 dp interaction targets. Progress and empty states use text alongside the rings, so colour alone does not carry state. Pull-to-refresh and data changes use the existing sync entry points.
- The system splash uses a static mark and hands off on the first frame. Onboarding uses the established pairing and settings routes.
