# Implemented features

There is no app to use yet. What works so far has no screens and ran only on emulators.

| Part | What it does | Evidence |
| --- | --- | --- |
| Next ring | Repeating and one-time alarms, skipped dates, time zones and both clock changes | `ScheduleTest`: compared with a second way of finding each moment, in 11 time zones |
| Account of every ring | After a restart, a changed clock or a week switched off, each ring either still sounds, or is listed as missed with a reason | `PlannerTest`: 300 made-up phones that are switched off at random |
| Saved state | One file with a checksum. A cut, damaged or senseless file is refused | `PlannerTest` |
| Ringing | On time while the phone sleeps, with a foreground service, vibration, a rising sound, Stop and Snooze in the notification | `EngineTest` on Android 10, 14, 16 and 17 |
| Backup ring | Sounds one minute later when the first ring was not confirmed, also after the app was killed | `EngineTest` and `ci/ring.sh` |
| After a restart | Rings while the phone is still locked | `ci/ring.sh` restarts a locked emulator |
| Honest record | Total silence, a missing sound file, a silent first ring and an unanswered alarm are each told apart | `EngineTest` |
| Checks | Exact alarms, next ring set, volume, Do Not Disturb, sound file, background and battery limits, notifications | `EngineTest` covers four of the eight |

**Not tested:** a real phone, raising an alarm volume of zero, a phone call or headphones during an alarm, a full phone, and hours of real sleep.

## Around it

| Ready | What it is |
| --- | --- |
| Documents | Plan, architecture, security rules and test plan |
| Icon | Twin bells in four versions, in [brand-assets](https://github.com/GoreeCloud/brand-assets/tree/main/products/clock) |
| Document check | `scripts/check_docs.py`, run on every pull request |

| Document control | Value |
| --- | --- |
| Status | In development |
| Internal document revision | rev.4 |
| External document version | 1.0.0 |
| Last edited | 2026-12-26T18:38:51+00:00 |
