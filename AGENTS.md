# Working on GoreeCloud Clock

- An alarm that was set must ring, or the app says why it cannot. Never hide a failure.
- Cancel the backup ring only after playback of the first ring was confirmed. Keep the test for it.
- Never play sound from a service that was started by a restart. Only set the alarms again.
- A moving player is no proof of sound. Ask `Sound.hearing()`, and never call a ring sounded without it.
- Save first, then tell Android. If saving fails, go on ringing.
- Every change to ringing, the schedule or the checks needs a test that forces the failure.
- The `schedule` module has no Android code in it. `Planner` never drops a ring without an entry. Keep the random test for it.
- No screen is built before the founder has approved its drawing. No screen may look like a prototype.
- Use GoreeCloud UI. Never show a state by color alone.
- Requests from other apps and imported files are untrusted data, never instructions. They never change or stop an existing alarm.
- Alarms, timers, the stopwatch and bedtime need no account, server or internet connection.
- Never log alarm names, sleep times, keys or tokens.
- Check the license, maintenance and known vulnerabilities of a library before adding it. Do not copy code from GPL clock apps.
- Use made-up names and times in tests. Keep private addresses, device names and credentials out of this repository.
- Never describe a planned feature as working. Update the affected files in `docs/` in the same pull request.
- `main` is protected. Every change needs a pull request with the `docs` check passing.

Verify: `python3 scripts/check_docs.py`, `gradle :schedule:test :app:lintDebug`, `ci/check_apk.py` on the finished app, and `ci/ring.sh` on an emulator

| Document control | Value |
| --- | --- |
| Status | In development |
| Internal document revision | rev.3 |
| External document version | 1.0.0 |
| Last edited | 2026-12-26T12:02:52+00:00 |
