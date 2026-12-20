# ZenPulse fitness tracking

## Connect the fitness source

Pair the Smart Band 11 in Mi Fitness and sync it there. In Mi Fitness, open **Profile → Third-party data → Health Connect**, if available for your Mi Fitness version and region. Enable the activity data Mi Fitness offers. Then open **ZenPulse → Fitness settings → Connect Health Connect** and grant read access. Use **Sync now** to import the latest records or **Activity history → Sync this range** to backfill a range.

ZenPulse uses Mi Fitness records from Health Connect as one source per day. It does not add phone steps or data written by ZenPulse to that total. The Fitness settings screen also lets you choose the existing direct Band 11 source. That source uses dated activity samples rather than the band’s cumulative live counter.

## Metrics and goals

| Metric | Health Connect input |
| --- | --- |
| Steps | Steps records |
| Distance | Distance records, with a labeled estimate using steps and your step length when missing |
| Active calories | Active calories records |
| Active time | Recorded walking sessions from Health Connect or dated Band 11 step minutes |

Mi Fitness export depends on the app version, region, device, and enabled permissions. Its Health Connect connection does not guarantee that daily steps, distance, calories, walking workouts, or speed are all exported. ZenPulse displays unavailable readings as a dash. Health Connect's history access limits still apply. Check the Mi Fitness entry in Health Connect to see the data types and records available on the phone.

For the direct Band 11 source, the Home time ring and daily time goal count distinct recorded minutes with steps. If minute data is unavailable, the time ring uses recorded walking sessions when available. These readings are used independently so overlapping minutes and workouts do not count twice.

In **Fitness settings**, set daily goals and step length, choose metres or kilometres, and opt into goal notifications. The app caches Health Connect imports in its existing database by source, local date and time zone. Automatic background imports use WorkManager when Health Connect supports background read and you grant permission. Android decides when background work runs.
