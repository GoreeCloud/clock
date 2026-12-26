<img src="https://raw.githubusercontent.com/GoreeCloud/brand-assets/main/products/clock/app-icon.svg" width="96" alt="GoreeCloud Clock icon, an alarm clock with two bells">

# GoreeCloud Clock

**Ready before you sleep.**

A native Android clock with alarms, timers, a stopwatch and bedtime. Its first job is that alarms ring: it checks the phone the evening before, keeps a backup ring ready, and explains every alarm that did not sound.

It is free and open source, and it works without an account or the internet. There are no ads, trackers or paid features, and AI is optional and off.

> **In development.** The ringing engine works on emulators. It has no screens yet, was not tried on a real phone, and is not meant to be installed. There is no release.

## What will set it apart

| | |
| --- | --- |
| **Alarm check** | Finds what could stop tomorrow's alarm, and offers one button to fix it |
| **Backup ring** | A second alarm that is cancelled only after the first one is playing |
| **What happened** | A plain record of every alarm, with the reason for a miss |
| **Real test ring** | Setup rings a real alarm while the phone is locked |
| **Linked timers** | One timer starts the next |

## How it will be built

| Part | Technology |
| --- | --- |
| App | Kotlin and Jetpack Compose with [GoreeCloud UI](https://github.com/GoreeCloud/gc-ui) |
| Schedule | A separate module without Android code, tested across time zones and daylight saving |
| Platform | Android 10 and later. Planned and untested |

## Find your way around

- [Roadmap](docs/ROADMAP.md)
- [Planned features](docs/PLANNED%20FEATURES.md) and [implemented features](docs/IMPLEMENTED%20FEATURES.md)
- [Architecture](docs/ARCHITECTURE.md)
- [Integrations](docs/INTEGRATIONS.md)
- [Competitive objectives](docs/COMPETITIVE-OBJECTIVES.md)
- [Testing](docs/TESTING.md)
- [Security and privacy](SECURITY.md)
- [Changelogs](docs/CHANGELOGS.md)

## Setup

There is nothing to install yet. To check the documents, run `python3 scripts/check_docs.py`. To build, install Java 21, Gradle 9.7.1 and the Android SDK 37.1, and run `gradle :schedule:test :app:assembleDebug :app:assembleDebugAndroidTest`. With an emulator running, `bash ci/ring.sh app/build/outputs/apk` rings real alarms.

## License

[Apache-2.0](LICENSE). The alarm sound is our own and is made by `scripts/make_sound.py`. The app contains the Kotlin standard library (Apache-2.0) and no other outside code. The name and icon are not covered by the code license.

| Document control | Value |
| --- | --- |
| Status | In development |
| Internal document revision | rev.3 |
| External document version | 1.0.0 |
| Last edited | 2026-12-26T12:02:52+00:00 |
