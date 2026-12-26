# Planned features

Nothing on this page works yet. Stages are in the [roadmap](ROADMAP.md).

## Signature features

| Feature | What it does | Accepted when | Stage |
| --- | --- | --- | --- |
| Alarm check | The evening before, tests permissions, volume, sound file, battery limits and the schedule itself, and says in one line whether the next alarm is ready | Every blocked setting on the test list is found and named, and its button opens the right place | 1 and 2 |
| Backup ring | A second, separate alarm one minute later. It is cancelled only after the first one is confirmed to be playing | With the first ring blocked on purpose, the backup sounds every time | 1 |
| What happened | A plain record of every alarm: planned, sounded, snoozed, stopped, or missed and why | Each kind of failure in the tests gets the right explanation. An unknown cause is called unknown | 1 and 2 |
| Real test ring | The last step of setup rings a real alarm while the phone is locked | It uses the same path as a normal alarm, never a shortcut | 2 |
| Linked timers | One timer can start the next, such as washer and then dryer | A chain of five survives a restart in the middle | 3 |

## Alarms

| Feature | Accepted when | Stage |
| --- | --- | --- |
| One-time and repeating alarms with a name, sound, vibration and snooze limit | Each option works with the screen locked | 1 and 2 |
| Skip once or for chosen dates | The alarm comes back by itself, and the screen says when | 2 |
| Rising sound, and louder after three minutes | The start volume and the end volume match the setting | 2 |
| Snooze is a tap, stop is a slide. Large buttons are available instead | TalkBack and a keyboard can do both | 2 |
| Deleted alarms kept for 30 days | Bringing one back restores every setting | 2 |
| Rings after a restart, before the phone is unlocked | Tested on a real phone | 1 |

## Timer and stopwatch

| Feature | Accepted when | Stage |
| --- | --- | --- |
| Several named timers at once, add a minute, pause | Ten timers run together and each ends on time | 3 |
| Saved timers | A saved timer starts with one tap | 3 |
| Stopwatch with laps, fastest and slowest in words, and export | It continues after a restart and says that the restart happened | 3 |
| Live progress in the notification where Android supports it | The time shown never disagrees with the app | 3 |

## Bedtime

| Feature | Accepted when | Stage |
| --- | --- | --- |
| The night on a 24-hour dial, tied to the morning alarm | Moving either end keeps the alarm correct | 4 |
| Wind down: dim screen, quiet mode, calls from chosen people only | The phone goes back to its earlier state, also after a restart | 4 |
| Sleep sounds that fade out | They never keep the alarm from sounding | 4 |
| Light before sound | The screen brightens, then the sound starts | 4 |

## Intelligent, on the phone

| Feature | Accepted when | Stage |
| --- | --- | --- |
| Bedtime suggested from the first alarm of the next day | It can be turned off, and nothing leaves the phone | 4 |
| A warning about a likely mistake, such as PM instead of AM, or an alarm on a day that is usually off | Fewer than one false warning in 50 prepared cases | 4 |
| Timer names and lengths suggested from earlier use | They can be cleared | 3 |

## AI, off until someone connects a server

| Feature | Accepted when | Stage |
| --- | --- | --- |
| Set alarms and timers by describing them, such as "wake me 90 minutes before my 9 AM flight" | The result is shown first and set only after a yes | 5 |

The AI settings accept a self-hosted GoreeCloud AI server or an OpenRouter key. Only the typed words are sent. Alarms, timers and bedtime never need AI.

## Widgets

| Widget | Does | Stage |
| --- | --- | --- |
| Next alarm | Shows the next alarm and whether it is ready, and can skip it once | 2 |
| Timer | Shows the timer that ends first, with Pause | 3 |
| Tonight | Shows lights out and the length of the night, and can start bedtime now | 4 |

## In every GoreeCloud app
Setup wizard and tips, grouped and searchable settings, a support center with help, FAQ and troubleshooting, bug reports and feature requests, verified links, the version, build, channel, date and revision, an About page with license and acknowledgments, a changelog, updates and known issues. Shared GoreeCloud parts are reused.

## Proposed, not decided
- World clock. Most clock apps have one. It was not part of the first request.
- Tablet, foldable and watch versions. The layouts are not drawn yet.

## Left out on purpose
- Ads, tracking, paid features and accounts.
- Music services as an alarm sound. Reports link missed alarms to them. Sounds stay on the phone.
- Puzzles that must be solved to stop an alarm, in the first version.
- Any promise to ring while the phone is switched off or after someone force-stops the app. Android does not allow it.

| Document control | Value |
| --- | --- |
| Status | Planning |
| Internal document revision | rev.1 |
| External document version | 1.0.0 |
| Last edited | 2026-12-26T10:48:20+00:00 |
