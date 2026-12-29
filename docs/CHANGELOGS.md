# Changelogs

## Unreleased

### 2026-12-29
- Make the lost-backup test wait until the first player was actually suppressed and check that Android no longer holds its backup. Ringing and acceptance limits are unchanged.

### 2026-12-26
- Added the Android engine: ringing, backup ring, snooze, restart, checks and a record of what happened. No screens.
- Fixed before any release: after a restart, nothing rang until the phone was unlocked, and while a phone started, a ring waited behind the other apps.
- Added the `schedule` module: when an alarm rings, what was missed while the phone could not ring, and the saved state. Tests only, no app.
- Started the repository with the plan, the security rules and a check for the documents. No application code.

| Document control | Value |
| --- | --- |
| Status | Planning |
| Internal document revision | rev.5 |
| External document version | 1.0.0 |
| Last edited | 2026-12-29T13:33:00+00:00 |
