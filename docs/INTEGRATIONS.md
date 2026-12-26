# Integrations

> Planned. None of these is connected or tested yet.

## The six platform systems

| System | Use in Clock | Needed for alarms |
| --- | --- | --- |
| GoreeCloud UI | Screens, widgets, setup and tips | Yes, built in |
| GoreeCloud Identity | Not used. Clock has no account. Open Sync brings its own sign-in | No |
| GoreeCloud Mesh | Optional and off: approved apps may read the next alarm or start a timer. They can never stop an alarm | No |
| Open Sync | Optional: alarms, saved timers and settings, so a new phone starts complete. Never the record of what happened | No |
| Wardveil | Checks dependencies and each release. New security findings go to its watch | No |
| GoreeShield | Reviews what the lock screen, widgets and exports can show | No |

## Other GoreeCloud products

| Product | Connection |
| --- | --- |
| Home | Lights up before the alarm. To be assessed |
| Launcher | Shows the next alarm through Android's own interface |
| GoreeCloud AI | Optional, with the person's own server or key |
| Support | Bug reports and requests, once it exists |

## Android
The standard "set alarm" and "set timer" requests, so assistants and other apps can use Clock. Also the next-alarm display, Do Not Disturb rules, quick settings, app shortcuts, widgets and the share menu for laps.

## Control from outside
An Android app has no command line of its own. Android's standard requests and Mesh cover that need. A request from another app that would delete or silence an alarm is refused.

| Document control | Value |
| --- | --- |
| Status | Planning |
| Internal document revision | rev.1 |
| External document version | 1.0.0 |
| Last edited | 2026-12-26T10:48:20+00:00 |
