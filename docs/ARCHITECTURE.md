# Architecture

> `schedule` and `ring` are written, `checks` in part. The rest is planned.

## Modules

| Module | Job |
| --- | --- |
| `app` | Screens, widgets, setup, settings |
| `schedule` | Works out the next ring: days, skipped dates, time zones and daylight saving. No Android code, so it can be tested alone and moved to Codi later |
| `ring` | Receives the alarm, plays the sound, confirms it, and handles snooze, stop and the backup |
| `checks` | Reads every setting that could stop an alarm |
| `store` | Alarms and the record of what happened. Timers and laps follow |

Today `ring`, `checks` and `store` are one package inside `app`. They become modules when a second part of the app needs them.

## How an alarm rings
1. `schedule` works out the next time, and Clock hands it to Android with `setAlarmClock`. The backup is a second, separate entry one minute later.
2. When it is due, a foreground service starts, and the ringing screen shows over the lock screen.
3. The sound plays as an alarm. Clock checks that the player's position really moves, that the alarm volume is not zero, that Do Not Disturb lets alarms through, and that Android did not refuse the audio focus. A player goes on counting while Android silences it, so its position alone proves nothing.
4. Only then is the backup cancelled, and the record says "sounded" with the exact time. If a ring is still silent after a minute, Clock tries again by itself as well, in case Android has lost the backup.
5. If the chosen sound does not play within 3 seconds, a sound inside the app takes over. Vibration starts in every case. An alarm volume at zero is raised to half for this ring and put back afterwards.
6. It rises to full within a minute. If nobody reacts for ten minutes, it snoozes. When no snooze is left, the record says unanswered.
7. If the backup is silent too, the ring is recorded as missed with the reason, and the phone goes on vibrating.

**Each alarm has six separate places** in Android's alarm list: ring, backup, snooze, its backup, late, and its backup. So a ring for tomorrow can never replace a backup for today.

**What Clock cannot know:** whether a person heard it. It confirms that Android is playing the sound, and says no more than that.

## Android limits

| Limit | Answer |
| --- | --- |
| Exact alarms need a permission. An alarm clock may use `USE_EXACT_ALARM`, which is given at installation. [Android documentation](https://developer.android.com/about/versions/14/changes/schedule-exact-alarms) | Declared, and checked every evening anyway |
| Android 17 can silence background sound without an error. An app with the exact alarm permission that plays sound as an alarm is exempt from part of the rule. [Android documentation](https://developer.android.com/about/versions/17/changes/bg-audio) | Play only as an alarm, confirm playback, and also pass with the strict test switch on |
| On Android 17, sound from a service started right after boot is suppressed, according to the same page | At boot, Clock only sets the alarms again. It never plays from there |
| Showing over the lock screen can be refused or taken away | Alarm check looks at it. The sound does not depend on it |
| OnePlus and other makers limit apps in the background. [Overview](https://dontkillmyapp.com/oneplus) | Setup asks for no battery limits, and Alarm check notices when the phone takes that back |
| After a restart, normal app data is locked until the first unlock | The schedule and one sound are kept in storage that is open before unlock. Alarm names are not |
| A force stop removes every alarm, and a phone that is off cannot ring | Said plainly in Help, and recorded as the reason at the next start |

## Data on the phone

| Record | Holds |
| --- | --- |
| Alarm | Time, days, name, sound, snooze, backup, skipped dates |
| Ring entry | Planned time, time of sound, snoozes, how it ended, reason for a failure. Kept for 90 days, and can be cleared |
| Timer | Name, length, end time, state, next timer in the chain |
| Lap | Number and length |
| Night | Lights out, wake time and wind-down choices |

Alarms, timers and settings export to an open JSON file and import from it.

## Technology

| Part | Planned choice | License to confirm |
| --- | --- | --- |
| Screens | Kotlin and Jetpack Compose with the GoreeCloud UI Android library | MIT |
| Records | One small file of our own with a checksum, and the copy from before. It replaces the planned Room database: a whole state is saved at once, and it needs no library | None |
| Widgets | AndroidX Glance | Apache-2.0 |
| Sound | Android's own media player | Part of Android |
| Typeface | Lexend, for clear numbers | SIL OFL 1.1 |

Versions and checksums are fixed when the first source is added. Every license is checked again then.

## Still open
- **Timer endings:** `setAlarmClock` is the most reliable, but Android then shows a timer as the next alarm. The other exact alarm is limited while the phone sleeps. Stage 1 measures both.
- **Service type, answered:** `systemExempted`. Android allows it to apps that hold the exact alarm permission. [Android documentation](https://developer.android.com/develop/background-work/services/fgs/service-types)
- **Force stop:** Android removes every alarm then. Today the next look says only that the reason is unknown.

## Language
Codi is not a Candidate yet, so it blocks nothing today. `schedule` holds no Android code, so it can move to Codi when its gate passes. Android requires Kotlin at the entry points.

| Document control | Value |
| --- | --- |
| Status | Planning |
| Internal document revision | rev.3 |
| External document version | 1.0.0 |
| Last edited | 2026-12-27T14:49:25+00:00 |
