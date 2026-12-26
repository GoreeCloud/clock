# Security and privacy

> Planned. Nothing here is implemented or tested yet.

## Rules
1. **An alarm that is set must ring,** or Clock says why it cannot. A silent failure is treated like data loss.
2. **Other apps** may set an alarm or a timer through Android's standard request. They cannot delete, silence or stop one.
3. **Imported files** and requests from other apps are untrusted. Sizes, times and texts are checked.
4. **Permissions** are asked for when they are needed, with the reason. Refusing one leaves the rest working.
5. **Keys and tokens** for AI are encrypted with a key in Android's protected storage. They never appear in logs, exports, backups or sync.
6. **No cryptography of our own.**

## Privacy
- No ads, trackers, paid features or account.
- Sleep times and the record of alarms stay on the phone. They say when someone is asleep, so they are treated as private.
- Alarm names are hidden on the lock screen and in widgets when the person chooses that.
- Before the first unlock after a restart, only times and the sound are readable, not names.
- Usage statistics belong to this app alone, are off, and start only after someone agrees.
- Internet access is used only for AI, sync and reports, each after the person starts it.
- Screenshots are allowed by default, because nothing in Clock is sensitive. The setting also offers blocking.

## Threats to work through first

| Threat | First answer |
| --- | --- |
| An app floods Clock with alarms | A limit for each app, and one tap removes them all |
| An app sets a silent alarm in place of a real one | Requests cannot change existing alarms |
| A damaged import removes alarms | The import is checked first, and the earlier state can be brought back |
| Someone nearby stops or reads an alarm | Stopping is possible by design. Names can be hidden |
| Wrong time from the network or a changed time zone | The alarm is worked out again, and the change is recorded |

## Report a problem
Use [private vulnerability reporting](https://github.com/GoreeCloud/clock/security/advisories/new). Please do not open a public issue for a security problem.

| Document control | Value |
| --- | --- |
| Status | Planning |
| Internal document revision | rev.1 |
| External document version | 1.0.0 |
| Last edited | 2026-12-26T10:48:20+00:00 |
