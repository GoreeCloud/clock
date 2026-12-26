# Implemented features

There is no app yet. What works so far has no screen and has not run on a phone.

| Part | What it does | Evidence |
| --- | --- | --- |
| Next ring | Repeating and one-time alarms, skipped dates, time zones and both clock changes | `ScheduleTest`: compared with a second way of finding each moment, in 11 time zones |
| Account of every ring | After a restart, a changed clock or a week switched off, each ring either still sounds, or is listed as missed with a reason | `PlannerTest`: 300 made-up phones that are switched off at random |
| Saved state | One file with a checksum. A cut, damaged or senseless file is refused | `PlannerTest` |

## Around it

| Ready | What it is |
| --- | --- |
| Documents | Plan, architecture, security rules and test plan |
| Icon | Twin bells in four versions, in [brand-assets](https://github.com/GoreeCloud/brand-assets/tree/main/products/clock) |
| Document check | `scripts/check_docs.py`, run on every pull request |

| Document control | Value |
| --- | --- |
| Status | In development |
| Internal document revision | rev.2 |
| External document version | 1.0.0 |
| Last edited | 2026-12-26T11:23:00+00:00 |
