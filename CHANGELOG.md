# Changelog - Website & Online Admissions edition

## 2026-12-15 (4) - Admissions: alerts, two-step sign-in, change history
- Alerts: the server checks itself every 10 minutes and sends an SMS and email when the database does not answer,
  disk space is low (under 1 GB), there are many errors, or SMS to parents keep failing (by email). At most every
  6 hours per problem, then "Back to normal". Contacts: BWERAS_ALERT_PHONES / BWERAS_ALERT_EMAILS, or the Director of
  Studies' phone. /health now reports the database, disk and errors for an outside uptime monitor (docs/ALERTS.md).
- Two-step sign-in for the Director of Studies on the live site: after the password, a 6-digit code from an
  authenticator app (set up once from a QR code; 10 one-time recovery codes). Wrong codes count towards the
  lock-out. BWERAS_RESET_TWO_STEP=<username> clears it if the phone and codes are lost. Not in demo mode.
  New database columns (Flyway V15).
- Change history: every saved change to an application (and to the admission settings) is recorded with who, when,
  and each field before and after; shown on the record and in Fees & settings. New table (Flyway V14).

## 2026-12-15 (3) - Admissions: safer on busy days
- Admission numbers: decisions are made one at a time, so two staff admitting at the same moment never get the same
  number (or the same last place or bed). The next number is one more than the highest given, so a released number
  is never reused. New database rule (Flyway V13, written in code): two applications cannot share an admission
  number. A database that already holds a repeated number still starts; the numbers are named in the log instead.
- Commitment fee: a bank receipt number already recorded for another learner is refused (spaces, dashes and
  capitals ignored), naming that learner, so one slip cannot confirm two places.
- Messages: an SMS or email that fails for a reason that may pass (no connection, provider busy) is tried again
  twice within seconds. An SMS still not delivered is sent again by itself once an hour, 8 am to 7 pm, at most three
  times over two days. New "Message not delivered" filter and badge in the applicant list.
- Application form: what the parent types is kept on their phone as they go (website form and basic form), so a
  dropped connection or a closed page does not lose it. The document and the consent tick are not kept; the draft is
  cleared when the application is received, after about a month, or with "Start again".
- GitHub: every change now also runs the end-to-end check (tools/e2e/admissions_check.py, 94 checks) on a fresh demo
  server, as a parent and the office would use the system.

## 2026-12-15 (2) - Professional emails, and every SMS in one SMS
- Emails to parents are laid out like a school letter: a bold line naming the matter, "Dear <parent>,", tidy
  paragraphs, lined-up detail tables, lists with bullets (what to bring), then "Yours faithfully," and the Admissions
  Office signature with the postal address, telephone and email. Dates are written in full (15 January 2027).
  Subjects follow one pattern, for example "Offer of admission to S.1 - NAMUKASA Gloria".
- Text typed by the office (group messages, notes, instructions) is tidied for email: one space between words, a
  capital at the start, days and months with capitals, and a full stop at the end.
- Every outgoing SMS fits in ONE SMS: at most 160 characters of the standard SMS alphabet (curly quotes and long
  dashes, which would double the cost, are replaced). Each message has wordings from the fullest to the shortest;
  a long name is shortened to the first two names before any detail is left out. A last check before sending cuts
  anything still too long.
- Group messages: the counter shows the length with a long name; a message too long for one SMS cannot be sent by
  SMS (send it shorter, or by email only).

## 2026-12-15 - After the decision: reminders, waiting list, reporting day, interviews, messages, report, sorting
- Commitment fee reminders: parents who have not paid get an SMS a few days before the deadline (3 by default) and
  on the day, between 8 am and 7 pm, at most one of each. "Send due reminders now" on the fee lists. Set in
  Fees & settings.
- Releasing places: an unpaid admitted learner's place can be released (fee not paid, parent withdrew, other). Her
  stream and bed are freed; her admission number is never reused. The Director of Studies can release every overdue
  place at once. The parent can be told by SMS and email.
- Waiting list: shown in the order places are offered (on time first, then best results). "Offer the next place"
  admits the next learner when a place is free; releasing a place can offer it at once, or automatically if set.
- Possible duplicates: the same LIN, the same index number, the same name and date of birth, or the same parent
  phone and date of birth in one intake are flagged in the list and on the record. A second application with an
  index number already received is refused, unless it comes from the same parent (then the first is returned).
- Reporting day: a new tab lists confirmed learners A-Z with an "Arrived" button, search, counts, and a printable
  register (or only those not yet reported). When the fee is recorded the parent gets an SMS and email with the
  reporting date, time and what to bring, also shown on "Track application".
- Interviews and placement tests (mostly for transfers): set the date, time and place on the record, tell the
  parent, then record the result. The parent sees it on "Track application".
- Messages: one SMS (and email) to a group of parents, by class and group (fee not paid, confirmed, not reported,
  waiting list...). "Check the group" shows how many parents and the SMS cost first; only the Director of Studies
  can send. A log of what was sent.
- Report: applications and places by class, results, districts and previous schools, with PDF and Excel.
- Sorting: the applicant list sorts by best results, name A-Z, newest or oldest. Lists already sort A-Z; lists can
  now also be limited to unpaid, overdue, reported or not yet reported learners, with a "Reported" column.
- No database change: the new details are kept inside each application and in the settings.

## 2026-12-14 - Security improvements
- Sign-in keys: the database now keeps only a SHA-256 fingerprint of each key, so a copy of the database cannot be
  used to sign in. Existing sessions keep working and are switched over the first time they are used.
- Content-Security-Policy on every page: only the site's own scripts run. The S.1 aggregate and C4 check moved from
  the page into /static/site.js, and the portal's start-up script into boot.js.
- New docs/SECURITY.md; tests in SecurityTest.

## 2026-12-13 (5) - The parent's phone is no longer called a Mobile Money number
- The application form (website, basic form and office app) now asks for the parent's "Phone number". The school is
  paid only into its Stanbic Bank and Jubilee SACCO accounts and has no mobile money numbers.

## 2026-12-13 (4) - Add a house, and documents shown inside the office app
- Dormitories: an "Add a house" button for a new block. Enter the house name, abbreviation and the classes it takes,
  then each room with its triple and double beds; the capacity of each room and the total add up as you type.
  New beds go to learners still without one with "Place them now". Two houses cannot share a name or abbreviation.
- The office app shows documents in its own preview instead of a browser or another program: PDFs and photos as
  before, and now Word, Excel and PowerPoint files too (the school's server turns them into a PDF for the preview;
  the file itself can still be saved or opened in its program from the preview). This covers parents' uploaded
  documents, the website's photos and published documents, and the admission lists: PDF, Word and Excel open in
  the preview with a button to save that file.
- The phone column on lists is a little wider, so numbers stay on one line.

## 2026-12-13 (3) - Dormitories: houses, rooms and beds
- The 20 houses as the school filled them in: 45 rooms with triple beds (3 each) and double beds (2 each),
  2,348 beds in all. "Sylvia Morris" is spelled so. In Balya and Crested Crane the room capacities follow the bed
  counts (56 and 57; 56 and 53), which match the house totals.
- New Dormitories page: beds per house and room, beds used by continuing students, newly admitted learners placed,
  beds free, and who is still without a bed. Tap a house to see its rooms and classes.
- Every admitted learner gets a house and a room automatically, never beyond the free beds. Each class is spread
  across the houses in proportion to their free beds, then the emptiest room. With no free bed she waits on the
  "without a bed" list; "Place them now" gives the waiting learners any beds that have come free.
- The Director of Studies edits the houses: the beds continuing students use each term (shared across the rooms in
  proportion to their beds), rooms, triple and double beds, and classes a house takes (e.g. S.5 and S.6 only).
- The office can move a learner to another house and room; a full room or a house for other classes is refused.
- Lists: house lists (one page per house), room lists (one page per room), and "learners without a bed", in print,
  PDF, Word and Excel. New Room column. The old houses box in Fees & settings is gone.
- Demo: about 85% of each house is used by continuing students; earlier sample learners marked as day scholars are
  boarders (Bweranyangi is full boarding), and learners in the old placeholder houses get a bed in the real ones.

## 2026-12-13 (2) - S.1 online applications need C4 or better in every PLE subject
- A learner with any PLE subject below C4 (C5, C6, P7, P8 or F9) cannot apply online for S.1. The form says which
  subject is below C4 as soon as the grade is chosen, the Next / Submit button will not go on, and the server
  refuses such an application even if the form is bypassed. The parent is asked to contact the Admissions Office.
- The S.1 grades step says "Every subject must be C4 or better to apply online", and the S.1 requirements on the
  website list it.
- The office can still enter such a learner as a walk-in.
- Demo data: the sample S.1 applicants follow the rule (a few walk-ins have one weaker grade). The earlier S.1
  sample set is replaced on the next start; other applicants are not touched.

## 2026-12-13 - A full admissions season to try (demo mode only)
- Demo mode now has a whole intake of made-up applicants: about 350 for S.1 (PLE aggregates 4 to 36, from 21
  districts and many primary schools), 150 for S.5 across the science and arts combinations, and 36 transfers for
  S.2, S.3, S.4 and S.6. They came in between October and December, some after the closing date, and a few were
  entered by the office as walk-ins.
- Decisions as in a real season: admitted (most with the commitment fee paid, some awaiting it, some overdue),
  waiting list, not admitted, under review and new. Each has the SMS messages the parent would have received.
  Admitted learners get admission numbers, streams and houses.
- The website also gets a few sample events, two admissions notices and four visitor messages.
- Added on start-up only where missing, so an existing demo database keeps everything already in it. Never on the
  live site. Names, phone numbers and NINs are made up; emails use example.com, which reaches no one.

## 2026-12-13 - A modern look (the same as the full platform)
- The office app and the online portal share the full platform's new look: the plum-to-wine gradient with gold on
  a warm cream page, DM Serif Display for titles and figures and Figtree for text (built in, so every computer and
  browser shows them alike). Dark look updated to match.
- New staff frame: a side menu on the gradient, a slim top bar with where you are, the light/dark switch and the
  signed-in person (password, settings, sign out).
- "Find a screen": Ctrl+K (or the search box in the menu) and type part of a name.
- New staff sign-in page: the school on the gradient beside the form (one column on phones).
- Calmer pages: labels in normal capitals, commas instead of dots between details, softer cards, gradient main
  buttons, serif figures. The application form and tracking pages get the same look.

## 2026-11-28 - Free always-online hosting on Render (with Neon)
- render.yaml: one-click Render set-up (Docker, free plan, Frankfurt, health check, 512 MB memory settings, a generated
  signing key). Only the Neon connection string has to be pasted; email and SMS settings are optional.
- Uploaded files (result slips, website photos and documents) can be kept in the database as well
  (BWERAS_FILES_IN_DB=true, new table V12__stored_files.sql): hosting whose disk is wiped on every restart, like
  Render's free plan, writes them back on start-up. Off by default; never used with the embedded database.
- DATABASE_URL may be a Neon style connection string (postgresql://user:password@host/db?sslmode=require), pasted in
  one piece. On Render the site's own address (RENDER_EXTERNAL_URL) is used in parents' SMS and emails.
- Tested on PostgreSQL 16: a photo uploaded, the disk wiped, the server restarted - the photo came back; memory
  about 180 MB of the 512 MB.
- RENDER-FREE-HOSTING.txt: step-by-step guide.

## 2026-11-26 - Free trial from this PC (no accounts, no card)
- try-online-from-this-pc.bat runs the LIVE site on the PC (own data in data-trial, no demo accounts) and gives it a
  free public https address through a Cloudflare quick tunnel, so parents can apply from their phones. Gmail email and
  the Africa's Talking sandbox are optional; their passwords are kept encrypted for the Windows user, never in the folder.
  It prints the addresses and the first dos password; Enter takes the site offline.

## 2026-11-26 - Easier first set-up, and a free trial guide
- setup-cloud.bat: the website address can be "auto" - Google's own address (https://...run.app) is used and saved
  after the first deploy, so parents' SMS and emails carry the right link without running the set-up twice.
- setup-cloud.bat and deploy.bat now print the website, application and staff sign-in addresses, and the Director of
  Studies' first temporary password. New first-password.bat shows that password again.
- TRY-IT-ONLINE-FREE.txt: how to put the admissions site online with your own accounts at no cost (Google Cloud free
  trial, Neon free plan, Gmail for email, Africa's Talking sandbox for SMS).

## 2026-11-22 - Clearer emails to parents; short hyphens everywhere
- Emails to parents (application received, admitted, waiting list, not admitted) are now laid out properly: the school's
  badge and name at the top, even spacing between paragraphs, and details such as the amount, pay-by date and bank account shown in two
  neat columns that line up on phones and computers. A "Track the application" button replaces the bare link.
- The badge travels inside each email (not as a link), so it shows even when a mail app blocks pictures from the web.
- Each email also carries a plain-text copy for mail apps that cannot show the layout. The text the office copies from
  the app (when sending by hand) now has one paragraph per line, with no broken lines and no empty gaps.
- Long dashes are replaced by short hyphens throughout the website, portal, office app, emails, SMS and guides. The two
  oldest database set-up files are deliberately left unchanged: the live database checks them, and changing even a
  comment would stop the server from starting.
- Fix: the local test database now goes in the data folder even when that folder is given as a full path.

## 2026-11-21 - Backend ready for go-live (tested on a real PostgreSQL database)
- Tested the live set-up end to end on PostgreSQL (as on Neon): database set-up, first Director account, online and
  basic-phone applications, decisions, commitment fees, placement, printable lists (web, PDF, Word, Excel),
  staff accounts and access, sign-in and access logs, and the nightly backup with a full restore.
- Password guessing is stopped: after 8 wrong passwords for one account, or 30 from one internet connection, within
  15 minutes, sign-in waits 15 minutes. Works across server instances because it uses the sign-in log.
- An account still on its temporary password can do nothing until the password is changed (checked by the server,
  not only the app).
- A parent who presses Submit twice (common on slow connections) gets the same application back, with no second record
  or SMS. The same learner (LIN) cannot be entered twice for one intake from a different phone number.
- Public forms are limited per connection (20 applications an hour, 40 tracking look-ups per 10 minutes, 10 contact
  messages an hour), so no one can run up SMS costs or flood the office.
- Requests the server cannot read now get a clear message instead of "Something went wrong".
- Browser protections on every page (no-sniff, frame and referrer rules; HTTPS-only on the live address).
  The live site accepts API calls only from its own address.
- Sign-in and access logs record the visitor's real address on Cloud Run.
- The nightly backup job now fails loudly if the database cannot be read, instead of saving an empty file.

## 2026-11-21 - Serverless hosting (lowest running cost)
- The website now sleeps when nobody is using it and wakes for the next visitor (Cloud Run scale to zero):
  about $0-2 a month instead of about $13. The first visitor after a quiet spell waits 5-10 seconds.
- List and result-slip links are signed (BWERAS_SIGNING_KEY, made once by setup-cloud.bat) instead of kept in
  memory, so they keep working when the server sleeps, wakes or runs on up to 3 instances at busy times.
- deploy\season.bat on / off keeps the site awake for the busiest days only (about $0.45 a day).

## 2026-11-21 - Choose what each staff member can open
- Three account types: Director of Studies (everything), Admissions officer, and the new Website manager.
- The Director of Studies can tick, for any other staff member, the sections they may open: Admissions
  dashboard, Website management, Access log (any mix - e.g. one person doing admissions and the website).
  Staff accounts and the admission settings (fee, bank details, places, closing a class) stay with the Director.
- Staff accounts page: "Who can open what" table (a tick per person and section; tap a person to change it),
  "Change access" on each account, and "Switch this account off" for staff who leave (signed out at once,
  cannot sign in, nothing deleted; switch back on any time).
- The server checks every request against the person's sections, so a hidden button cannot be bypassed.
  Safeguards: nobody can change their own access; the school always keeps one active Director of Studies.
- Each person's menu shows only their sections (a Website manager sees only Website).
- Demo mode: extra demo account `website` / `demo1234` (Website manager).

## 2026-11-21 - Workspace polish and dark look
- No more double header: on laptops and desktops the staff workspace shows only its side menu. The menu now
  carries the school badge, "Parents' pages" (Apply, Track, website), the connection status, Settings (office
  app) and a "Dark look" switch. Phones keep the top bar.
- Dark look: one switch in the side menu (phone: the half-circle button; office app: also Settings → Look).
  Remembered on each computer / browser. Every staff page, dialog and form has light and dark colours.
- Admissions header: demo notice moved into the subtitle and buttons (Demo phone & inbox, Refresh, Walk-in),
  slimmer figures band, so the applicant list starts higher.
- One button style everywhere in the workspace (same corners and borders); cards restyled to match.
- Placement: places and streams side by side. Phones: figures in 4 columns, header buttons wrap, compact
  icon buttons in the user bar.
- Applications per day: scale with gridlines, bars stand on the baseline (they hung from the top before), point
  at or tap a bar to see that day's figures.

## 2026-11-21 - New staff workspace layout (office app and web portal)
- One fixed dark sidebar (icons, "N new" badge on Admissions, your name with Password / Sign out at the bottom);
  the work area scrolls on its own. Phones keep the top bar with the menu as chips.
- Every staff page now starts the same way: small label, title, one-line explanation, main buttons on the right.
- Admissions: class switcher (S.1, S.5, then transfers, each with its count and "to review"), one band of 8
  figures (tap to filter), and four tabs - Applications | Placement | Lists & printing | Fees & settings.
- Applications on wide screens: applicant list on the left (name, class, district, aggregate, status, fee),
  the chosen applicant's full record and actions on the right. Phones: tap a name to open it underneath.
- Filters show their numbers; "Fee overdue" and "Parent not yet told" turn crimson when they have learners.
- Overview: figures band, outcome and applications-per-day side by side, full-width class table (no wrapped
  headings). Website, Staff accounts and Access log use the same headers; Website sections are tabs.
- Ctrl+F jumps to Applications and the search box; Ctrl+P opens the print preview from the Lists tab.

## 2026-11-21 - Confirm before deciding
- Admit / Waiting list / Not admitted now open a confirmation: learner, class, ref, aggregate, parent; what happens
  (admission number, stream, house, fee and deadline); and the exact SMS (with its length) and email subject.
  "Send the parent an SMS and email now" can be unticked to decide without messaging. Cancel changes nothing.
  ("Mark under review" sends nothing, so it needs no confirmation.)

## 2026-11-20 - Fixes
- Parent ID: NIN, or a passport number (6-15 letters/numbers) for a parent without a Ugandan national ID; one of
  the two is required (online form, office app, walk-ins). Lists column "Parent NIN / passport".
- Admission SMS kept to 2 SMS pages (≤306 characters, tested with long names and the live address): bank details
  moved to the email and tracking page; the admission number is left out when a long name needs the room.
- check-build.bat: harmless build messages no longer appear as red PowerShell errors.
- Result slips / report cards: PDF only (no photos). Checked by name and by content (a photo renamed .pdf is
  refused); the file chooser shows only PDFs; the form explains how to scan or save as PDF.
- Admissions dashboard: "View result slip" / "View report card" on every application with an upload.
  Office app: opens inside the app (PDF pages with Print and Save PDF; photos with Save a copy).
  Website: opens in a new browser tab using a 30-minute link key (/api/v1/applications/{id}/document?t=…).
- Parent's NIN now recorded and required (online form, office app form, walk-ins): 14 characters starting CM or CF;
  spaces and small letters tidied (cf 7801 2345 abcd → CF78012345ABCD). The learner's NIN is no longer asked.
  Shown on the staff dashboard and available as a "Parent NIN" column in admission lists.
- LIN must be exactly 14 letters and numbers (e.g. U12FO221A12845).
- Website, About > Our headteachers: the portrait gallery was squashed into two columns with circular photos,
  because the home page's headteacher message reused its style names. The message now has its own (htm-*);
  both sections checked on desktop and phone. All public pages re-checked: no overflow, broken images or errors.
- Office app: the window always fits the screen it opens on (laptops with Windows display scaling had a window
  taller than the screen, hiding part of the title bar and its minimise button). Opens full screen the first time;
  smaller minimum size on small screens.

## 2026-11-19 - Office (desktop) app 1.1.0
- Remembers its window: size, position (second screen included) and full screen; minimum size so nothing squashes.
- Connection: green / red dot in the top bar, checked every 15 s; red bar while offline; reconnects and reloads
  by itself. The admissions dashboard and overview keep showing the last data while offline (kept in memory only,
  cleared at sign-out).
- Settings (⚙ in the top bar): school website address with Test connection and Save and reconnect (no more editing
  server-url.txt), text size, new-application notifications on/off, Check for updates, keyboard shortcuts, About.
- Admission lists: Save PDF / Word / Excel open a normal "Save as" box (Documents, then the last folder used), then
  Open, Print or Show in folder.
- Shortcuts: F5 reload, Ctrl+F search applications, Ctrl+P print preview of the list, Ctrl + / − / 0 text size,
  Alt+← back. Enter signs in. Walk-in form: Enter (or "Save and add another") saves and starts the next learner.
- New applications: Windows notification (tray icon) and an "N new" count on Admissions in the menu.
- Updates: the website reports the newest published office app (/api/v1/desktop-app, installer at
  /downloads/Bweranyangi-Staff-Portal.msi); older copies show "A new version is available" with Download.
  deploy\publish-desktop-app.bat publishes one. The version is set once in composeApp/build.gradle.kts.
- About: version, website address, school contacts, who to call (DEVELOPER_CONTACT in AppSettingsScreen.kt).
- Print preview inside the office app (no browser): Print preview / Ctrl+P shows the list's real PDF pages;
  Print… opens the Windows print box (printer, copies, pages); Save PDF; Close or Esc returns to the dashboard.
  The website keeps its browser print page.

## 2026-11-18 - Easier navigation in the desktop app
- New "Dashboard" link in the top bar (desktop app, and on the web for signed-in staff): returns to the
  staff portal on the section used last, still signed in.
- On the Apply and Track pages, staff see a bar with "‹ Back" and "« Back to the dashboard".
  Alt + Left arrow also goes back. Clicking the school badge returns to the dashboard.
- After submitting an application from the office, "Back to the dashboard" replaces "Back to the website".
- In the desktop app, "Open website ↗" makes clear the public website opens in the browser.
- run-desktop.bat starts the website by itself when it is not running yet, waits until it is ready,
  then opens the app (no more "Connection refused" when the website window was forgotten).
- Plain-language errors: "Connection refused: getsockopt" and similar now read
  "Cannot reach the school website. Check the internet connection…".

## 2026-11-18 - Desktop staff app and a simpler hand-over
- Desktop app (Windows): the staff portal in its own window, opening on the staff sign-in / overview, with the
  school badge as icon. run-desktop.bat (try it with the local website) and make-desktop-installer.bat
  (a .msi installer for office computers, set to the live website address). HTTPS support included.
  The app's server address can be changed in %USERPROFILE%\.bweranyangi\server-url.txt without reinstalling.
- check-build.bat now also compiles the desktop app.
- Hosting: setup-cloud.bat asks its questions on screen (no file editing) and publishes the site at the end;
  the site stays awake all year ($ALWAYS_AWAKE), so there is no admissions-season switch to remember.
- HANDOVER-FOR-SCHOOL.md: plain-language note for the school (what it owns, everyday use, when to call the developer).

## 2026-11-18 - Ready for serverless hosting (Google Cloud Run + Neon)
- Parent SMS / email on submission are now sent before the reply (serverless hosting pauses background work);
  a slow provider is cut off after 15 s.
- Database pool tuned for Neon (sleeps when idle): no idle connections, 20 s wake-up timeout.
- Smaller downloads: gzip for pages, scripts, JSON and the portal's .wasm; browser caching for photos (7 days),
  styles/scripts (1 hour) and portal .wasm (30 days).
- New: Dockerfile (production portal build), .gcloudignore/.dockerignore, and deploy\ scripts:
  setup-cloud.bat (one-time: services, bucket, secrets, nightly backup job), deploy.bat (each release),
  season.bat on/off (admissions season: keep the site awake), settings.ps1, HOSTING-GUIDE.md.
- Nightly database backup (Cloud Run Job + Cloud Scheduler, 02:00 Kampala), kept 30 days in the bucket.

## 2026-11-18 - Headteacher's message on the home page
- New home page section "From the Headteacher": her photo (or initials in the school colours), name, title,
  the message with a large opening paragraph, and her signature.
- Website admin -> Home page & links: show/hide it, name, title, message, and a photo chosen from the gallery.
- Until she provides her own text, a PLACEHOLDER message (general welcome, no figures or claims) is shown;
  the admin shows a red reminder to have her approve or replace it before launch.

## 2026-11-18 - Parents are not told streams or houses; default slideshow
- The admission email and the track page no longer show the stream or house (streams can change when rebalanced).
  Parents see the class only, e.g. "S.1". Streams and houses stay on the school's own lists.
- Home page: a default slideshow of six photos (campus, celebration, studying, cultural dance, prize day, laboratory)
  plays until the school chooses its own; "Edit the default set" or "Go back to the default slideshow" in the admin.

## 2026-11-18 - Admissions outcomes, overview dashboard, website extras
Admissions
- New outcome "Waiting list"; "Declined" is now "Not admitted". Buttons on each applicant: Admit / Waiting list / Not admitted.
- Settings: closing date for S.1 and S.5 (later applications are received but marked LATE), and places per class.
  Admitting is blocked once a class has as many admissions as places ("use the waiting list").
- Parents are told every outcome by SMS + email (automatically, or "Send" / "Mark as told"):
  late-application receipt, waiting list, and a respectful "not admitted - places full" message.
- "Places full" (Director of Studies): everyone still waiting in a class becomes "not admitted" and each parent is told.
- New Overview tab (/portal/#/overview): applied, on time vs late, not yet decided, admitted of places, places confirmed,
  waiting list, not admitted; outcome bar, application-to-confirmation funnel, per-class table with vacancies,
  applications per day (on time / late), and messages sent. Refreshes every minute.
- Dashboard: tiles and filters for waiting list, not admitted and late; LATE tag on rows; class places bar.
Website (each part appears only when the school fills it in)
- WhatsApp: a "Chat with us" button on every page appears once a WhatsApp number is entered in the admin.
- School calendar: events now have a type (Admissions, Term dates, Visiting day, Exams…); filter chips on /events;
  Admissions-type events show as "Key dates" on the Admissions page.
- Home page slideshow: photos chosen from the gallery in the admin (order, seconds per photo) fade behind the
  welcome text; none chosen = the usual campus photo.

## 2026-11-18 - Demo SMS & email simulator (for presentations)
- In demo mode, every SMS and email is "delivered" to a demo phone and inbox at /demo/messages
  (updates every 2 seconds, pop-up when a message arrives, SMS page count). Nothing is really sent.
- Dashboard shows a DEMO MODE banner with "Open demo phone & inbox"; messages are marked "(demo)".
- Automatic sending on submission and admission works in demo mode exactly as it will live.
- Demo parents have example.com email addresses so the inbox has something to show.
- Live mode is unchanged: real SMS (Africa's Talking) and email (SMTP) when set up; the demo page does not exist.

## 2026-11-15 - Full boarding school
- Removed the day / boarding choice from the online form, the basic form and the walk-in form: every learner is a boarder.
- Removed the "Day / Boarding" list column and filters; website FAQ says Bweranyangi is a full boarding school.

## 2026-11-15 - Streams by size, and walk-in admissions
- Streams are no longer a fixed six. Each class has a "most learners per stream" (100 by default, set in Settings).
  On admission a learner joins stream A until it is full, then B opens, and so on.
- "Balance streams" (Director of Studies): shares a class evenly across the streams its numbers need
  (e.g. 430 learners -> 5 streams of 86), dealing learners out in merit order so every stream gets a similar mix.
- The dashboard shows learners per stream, how many streams are needed, and warns if a stream is over the limit.
- Walk-in admission form: the office enters a learner who did not apply online; she is admitted straight away
  (admission number, stream, house, commitment fee, optional SMS/email) or saved for review. Walk-ins are marked
  as such and appear on every list.

## 2026-11-15 - List builder with logo, PDF, Word and Excel
- Dashboard "Admission lists": choose general / stream / house lists, class or all classes, particular streams
  and houses, day / boarding, places confirmed only, sort order, heading, signature lines, and which of 23 columns.
- Letterhead with the school badge, name, address and contacts; one stream / house per page; repeated header
  rows; zebra rows; page numbers.
- Orientation and text size are automatic: few columns print A4 portrait, many print landscape, and only very
  wide lists get smaller text (never below 7.5 pt).
- Export: print page, PDF (OpenPDF), Word .docx and Excel .xlsx (Apache POI; one sheet per stream / house,
  frozen header, filters, fit to page width).

## 2026-11-15 - Streams, houses and printable lists
- On admission each learner is placed automatically in a stream (S.1 A-F by default) and a house (5, names
  set in settings), choosing the stream / house with the fewest learners of her class so numbers stay even.
- The office can move a learner ("Change" on the dashboard); "Place them now" places anyone admitted earlier.
- Printable lists (open in a new tab, Print button, one group per page): general admission list, stream lists,
  house allocation per class or for all classes; Excel (CSV) download; option "only places confirmed".
- Stream and house appear in the admission email and on the track page.
- Lists open with a 30-minute link key, so the sign-in token is never put in a URL.

## 2026-11-14 - SMS and email to parents
- On submission: SMS + email (if given) confirming receipt, with the reference number and track link.
- On admission: SMS + email to pay the commitment fee by the deadline, then bring the bank receipt to school
  to collect the admission form. Sent automatically (setting "send automatically"), or again from the dashboard.
- Email through the school's mail account (SMTP_HOST, SMTP_USER, SMTP_PASSWORD, MAIL_FROM).
- New setting: "Collecting the admission form" (where and when), shown in the messages and on the track page.
- Dashboard shows every message sent per applicant (SMS/email, delivered or failed); preview of SMS and email text.
- Without SMS/email set up, messages are written to the server log.

## 2026-11-14 - Commitment fee instead of an application fee
- Removed the application fee and Flutterwave online payment everywhere (portal, basic forms, website text, FAQ).
- On admission, a commitment fee (amount by O'/A' Level, deadline, bank details) is attached to the learner.
- Parents are told by SMS (Africa's Talking, optional - AT_USERNAME / AT_API_KEY) or by the office ("Mark as told").
- The track page shows the fee, deadline and bank details; once the receipt is recorded it shows "place confirmed".
- Dashboard: record bank receipt, undo (Director of Studies), places confirmed / awaiting fee / overdue per class,
  filters, and Commitment fee settings for the Director of Studies.
- Demo/live mode no longer depends on payment keys: demo with the embedded database, live with PostgreSQL (BWERAS_DEMO overrides).
- Database: applications.payment_status renamed fee_status (V1).

## 2026-11-14 - Edition created
Separated from the full platform (`school-admission-portal-main`), which is kept unchanged.

Kept: public website and its management tab, online admissions (apply, track, admissions dashboard by
class), staff sign-in with idle sign-out, sign-in log and access log.

Removed: e-learning (lessons, assignments, quizzes, notices, timetable), the library system, and
student, parent, teacher and librarian accounts. Only Director of Studies (Admin) and Admissions
officer accounts can be created.

Database: migrations renumbered V1 to V5 (applications, accounts, website, sign-in log, access log).
The users table keeps the same shape as the full platform so phase 2 can be added later.

Staff portal addresses: `/portal/#/admissions` (opens on admissions), `/portal/#/staff/website`.
