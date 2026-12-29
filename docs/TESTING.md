# Testing

> The schedule and the forced failures marked below run in every pull request. The rest is planned.

## What runs today

`ci/ring.sh` rings real alarms on emulators with Android 10, 14, 16 and 17. On Android 17, it also switches on the strict rules for background sound.

| Test | Expects |
| --- | --- |
| The phone sleeps deeply | Sound within 2 seconds, and no second ring after Stop |
| The first ring is silent | The backup sounds one minute later, and the record says why |
| Android loses the backup ring | The first sound is confirmed suppressed before removing Android’s backup; Clock tries again by itself after a minute |
| The app is killed as it starts to ring | It sounds all the same |
| The phone restarts and stays locked | It rings before anyone unlocks it |
| The sound file is gone | The sound inside the app takes over |
| The lowest alarm volume that the phone has | It rings, and the volume is the same afterwards. A phone that allows zero would also show that Clock raises it. The emulators do not go below 1, so that is **not proven** |
| Total silence | It is recorded as missed because of Do Not Disturb, never as sounded |
| Snooze, no snooze left, nobody answers, two alarms at once | Each ends as it should |

## What has to pass

| Area | Test |
| --- | --- |
| Schedule | Generated cases across time zones, both daylight-saving changes, leap days, skipped dates and travel. The next ring is never in the past and never lost |
| Forced failures | Volume at zero, sound file gone, permission taken away, lock-screen display refused, battery limits on, first ring blocked, storage full |
| Phone states | Locked, asleep for hours, battery saver, Do Not Disturb, in a call, headphones connected, restarted but not unlocked, clock changed by hand |
| Android 17 | The normal rules, and the strict test switch for background sound |
| Real nights | 30 alarms over 7 nights on a OnePlus phone before stage 1 passes |
| Timers | Ten at once with the screen off, and across a restart |
| Accessibility | TalkBack, keyboard, very large text, contrast, reduced motion. An alarm can be stopped with each of them |
| Security | Requests from other apps, damaged imports, dependency and vulnerability checks |
| Looks | Real screens beside the approved drawings, light and dark |

An emulator cannot prove that a phone maker's battery limits let an alarm through. Only a real phone can.

| Document control | Value |
| --- | --- |
| Status | Planning |
| Internal document revision | rev.5 |
| External document version | 1.0.0 |
| Last edited | 2026-12-29T13:33:00+00:00 |
