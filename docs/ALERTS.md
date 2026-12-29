# Alerts, two-step sign-in and the change history

## Alerts: being told when the server needs attention

The server checks itself every 10 minutes and sends an SMS and/or email when:

| Problem | Sent to | Message starts |
| --- | --- | --- |
| The database does not answer | SMS and email | "Server needs attention: the database is not answering" |
| Less than 1 GB of disk space left | SMS and email | "… only 800 MB of disk space is left" |
| 20 or more errors in an hour | SMS and email | "… 25 errors in the last hour" |
| SMS to parents failing for an hour | Email only (SMS may be what is down) | "… SMS to parents have been failing" |
| No database backup for 36 hours | SMS and email | "… No database backup for 1 days" |
| The weekly test restore failed, or has not run for 9 days | SMS and email | "… The weekly test restore of the backup failed" |

Each alert is repeated at most every 6 hours while the problem lasts, and a "Back to normal" message follows when it
clears. In demo mode alerts are only written to the log.

**Who is told** (set on the host, like the other settings; never in the code):

- `BWERAS_ALERT_PHONES` - phone numbers, comma-separated, e.g. `0772123456,0701987654`.
  Not set: the phone numbers on the Director of Studies accounts.
- `BWERAS_ALERT_EMAILS` - email addresses, comma-separated (needs the SMTP settings for email to work).

### When the whole server is down

A server that is switched off cannot send anything, so a free outside monitor checks it:

1. Create a free account at uptimerobot.com (the school does this; it needs an email address).
2. Add a monitor: type **HTTP(s) - Keyword**, address `https://<the admissions site>/health`,
   keyword `"status":"ok"`, every 5 minutes.
3. Add the Director of Studies' email (and the free mobile app for phone alerts) as alert contacts.

`/health` answers `{"status":"ok", "database":true, "diskFreeMb":…, "errorsLastHour":…}`. It answers with code 503
when the database is down, and `"status":"attention"` with the reasons when something needs looking at.

## SMS delivery reports

Africa's Talking tells the server, for every SMS, whether it reached the phone. Delivered SMS show as "delivered" on
the applicant's screen; SMS that did not arrive (phone off, number not on the network, no credit on the school's SMS
account) show the reason in plain words, appear under **Message not delivered** in the office, and are tried again
automatically during the day. To switch it on, put the address that `deploy.bat` prints into the Africa's Talking
dashboard (SMS > Callback URLs > Delivery Reports). The address carries a secret key (`AT_CALLBACK_KEY`, in Secret
Manager); without it the address does not exist.

## Two-step sign-in (Director of Studies)

On the live site the Director of Studies account needs, after the password, a 6-digit code from an authenticator
app on their phone (Google Authenticator or Microsoft Authenticator, both free; no SMS or data needed).

- **First sign-in:** the app shows a QR code. Scan it in the authenticator app, type the 6 digits, and write down
  the 10 recovery codes shown once. Then choose a new password as usual.
- **Every sign-in after that:** password, then the code the app shows (it changes every 30 seconds).
- **Phone lost:** type one of the recovery codes instead of the app's code. Each works once.
- **Phone and recovery codes both lost:** whoever runs the server sets `BWERAS_RESET_TWO_STEP=<username>` (for
  example `dos`) and restarts it. The authenticator is set up again at the next sign-in. Remove the setting
  afterwards.
- Wrong codes count towards the usual lock-out: after 8 failures the account waits 15 minutes.

Other staff accounts sign in with their password only. The demo site never asks for a code.

## Change history

Every saved change to an application is recorded, with who made it, when, and each field's value before and after:
decisions, admission numbers, streams and beds, fees and receipt numbers, reporting, interviews, released places,
corrections to the learner's or parent's details, and messages sent. Changes to the admission settings (fees,
deadlines, places, bank details) are recorded too.

- On an application: **Change history** at the bottom of the record (any admissions staff).
- Settings: **Settings history** at the bottom of Fees & settings (Director of Studies only).
- The person is the signed-in account ("Agnes Byaruhanga (dos)"); "Parent (online form)" for applications sent
  online; "Automatic" for reminders and retries the server makes itself.
- History lines are only ever added, never changed or removed (table `application_history`).
