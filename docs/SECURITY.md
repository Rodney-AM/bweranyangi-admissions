# Security

How the system protects the school's data. The full school platform uses the same code for everything here.

## Accounts and sign-in

- Every person has their own account and role. Admissions decisions, lists and settings open only for staff given
  that access, checked by the server on every request.
- Passwords are stored only as PBKDF2-SHA256 hashes (120,000 rounds, a random salt each), never as typed.
- Sign-in keys (sessions) are random 256-bit values. The database keeps only a SHA-256 fingerprint of each key, so a
  copy of the database cannot be used to sign in as anyone. Sessions from before this change are switched to a
  fingerprint the first time they are used; a fingerprint is never accepted as a key.
- Staff are signed out after 30 minutes without activity; parents and students stay signed in for 30 days on their
  own phones. Switching an account off or resetting its password ends its sessions at once.
- After 8 wrong passwords an account waits 15 minutes; one internet connection is also blocked after too many
  failures (30 on the admissions edition, 100 on the full platform, because a computer lab shares one connection).
- Every sign-in attempt (successful, wrong or blocked) is logged with the account, the time and the address.

## Public forms

Applications, application tracking and the contact form are limited per connection, so nobody can flood the school
with fake applications or run up the SMS bill. Result slips must be real PDFs of 5 MB or less.

## In the browser

Every response carries:

| Header | What it does |
| --- | --- |
| Content-Security-Policy | Pages may run only the school's own scripts, from the site itself: a script slipped into a page does not run. Only Google Fonts and the Google Maps embed on the contact page come from outside. The portal app (Compose for Web) is also allowed `eval`, which its generated code needs; staff pages that still carry their script in the page (printable lists, demo outbox) may run inline scripts. |
| Strict-Transport-Security | Browsers use HTTPS only (on the live site) |
| X-Frame-Options, frame-ancestors | Other sites cannot show the school's pages inside theirs |
| X-Content-Type-Options | Files cannot be passed off as another type |
| Permissions-Policy | No page may use the camera, microphone, location or payments |

## Secrets and backups

- Passwords and keys for the database, SMS and email live in Google Secret Manager, never in the code or
  on GitHub.
- The database is backed up every night at 02:00 Kampala time and 30 days are kept.
- Once a week a copy goes to a second bucket in another region (Johannesburg), where it cannot be deleted for
  30 days; 12 weekly copies are kept. Each copy is restored into a throwaway database to prove it works, and the
  Director of Studies is alerted if backups stop or a test restore fails.
- `deploy\download-backup.bat` keeps a copy on the school's own computer, outside Google.
- Sample data and demo accounts cannot be created on the live site.
- Applications that did not end in a place (not admitted, waiting list, released places, unsent drafts) are deleted
  with their uploaded result slips, parents' ID numbers and history 12 months after they last changed (the Director
  of Studies can change the months, or set 0 to keep them). Weekly backup copies hold them for up to 12 more weeks.

## Recommended for the school

- Two-step sign-in (a code by SMS) for the Director of Studies' account.
- An independent security test before going live.
- Registration with Uganda's Personal Data Protection Office under the Data Protection and Privacy Act, 2019.
