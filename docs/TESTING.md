# Testing

> Planned. No test has run yet.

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
| Internal document revision | rev.1 |
| External document version | 1.0.0 |
| Last edited | 2026-12-26T10:48:20+00:00 |
