# Bweranyangi Girls' S.S - Website & Online Admissions (Kotlin Multiplatform)

**Phase 1 edition:** the public website and online admissions only (go-live 10 January 2027).
E-learning and the library are kept in the full platform codebase (`school-admission-portal-main`)
and will be added in phase 2. The account and database design is the same in both, so phase 2 can be
merged in without changing existing data.

> **"Sow To Reap"** - Bweranyangi Girls' Secondary School, Bushenyi, est. 1912


## Code on GitHub and branches

The code is on GitHub (private): **https://github.com/Rodney-AM/bweranyangi-admissions**.
`main` is production (Render deploys only `main`), `develop` is for testing, and each change gets its own
`change/...` branch. GitHub builds and tests every branch. The double-click tools are in `git-tools` - see
[docs/BRANCHES.md](docs/BRANCHES.md).

## Run it on Windows

| Double-click | What it does |
|---|---|
| `start-website.bat` | Builds everything and opens **http://localhost:8081** in Chrome (8081 so it can run beside the full platform on 8080): the public website, the admissions portal at `/portal` (apply and track) and the staff portal at `/portal/#/admissions` (demo sign-ins `dos`, `admissions` and `website`, password `demo1234`) |
| `check-build.bat` | Compiles every module and runs the tests; log in `build-logs\build.log` |
| `run-desktop.bat` | The office (desktop) app on this computer; starts the website first if it is not running |
| `make-desktop-installer.bat` | Windows installer (.msi) of the office app; `deploy\publish-desktop-app.bat` offers it to installed copies |

Requirements: **Java 21** ([Temurin](https://adoptium.net/temurin/releases/?version=21)) and internet for the first run.
Gradle and all libraries download automatically.

## Modules

```
shared/       Kotlin Multiplatform - models, Ugandan admission rules, school facts, API client
              targets: JVM (server + desktop) · Web (Wasm) · iOS (opt-in) · Android (next)
server/       Ktor - public website (HTML, fast & Google-friendly), REST API, parent SMS
              (Africa's Talking, optional), PostgreSQL (H2 for local demo); hosts the portal at /portal and
              basic HTML forms at /basic/apply for old phones
composeApp/   Compose Multiplatform portal - apply (S.1-S.6), track, and the staff portal
              (admissions dashboard, website management, staff accounts, access log).
              Runs on the web (Kotlin/Wasm) now; the SAME screens become the Android/iOS apps
```

See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) for the design and roadmap.

## Configuration (environment variables)

| Variable | Default (demo) | Production |
|---|---|---|
| `DATABASE_URL` | embedded H2 in `./data` | `jdbc:postgresql://host:5432/bweras` |
| `DATABASE_USER` / `DATABASE_PASSWORD` | `sa` / empty | your DB user |
| `BWERAS_DEMO` | demo with H2, live with PostgreSQL | leave unset (or `false`) |
| `AT_USERNAME` / `AT_API_KEY` | unset → no automatic SMS (the office tells parents) | Africa's Talking account (`sandbox` for testing) |
| `AT_SENDER_ID` | unset | registered sender name, e.g. `BWERANYANGI` (optional) |
| `SMTP_HOST` / `SMTP_PORT` | unset → no email | e.g. `smtp.gmail.com` / `587` |
| `SMTP_USER` / `SMTP_PASSWORD` | unset | the school mail account and an app password |
| `MAIL_FROM` | the SMTP user | the school's email, `bweranyangisss@gmail.com` |
| `BWERAS_SIGNING_KEY` | random at each start | Secret Manager `bweras-signing-key` (made by setup-cloud.bat) |
| `BWERAS_DATA_KEY` | a key file in the data folder | Secret Manager `bweras-data-key` (made by setup-cloud.bat or deploy.bat). Encrypts parents' ID numbers: **never delete or replace it** |
| `BWERAS_ALERT_PHONES` / `BWERAS_ALERT_EMAILS` | unset | who gets alerts (see docs/ALERTS.md) |
| `BWERAS_BACKUP_DIR` | unset | `/data/backups` (set by deploy.bat) |
| `AT_CALLBACK_KEY` | unset | Secret Manager `bweras-at-callback-key` (SMS delivery reports) |
| `STAFF_TOKEN` | unset | leave unset (legacy shared code) |
| `PUBLIC_URL` | `http://localhost:8080` | `https://portal.bweranyangigirls.sc.ug` |
| `PORT` | `8080` | - |

## Common Gradle commands

```
gradlew :server:run                         # website + API
gradlew :server:run -Pbweras.portalMode=production   # with the optimised (smaller) portal
gradlew :composeApp:wasmJsBrowserDevelopmentRun   # portal alone with hot reload (port 8081)
gradlew :composeApp:run                     # same portal as a desktop window
gradlew :shared:allTests                    # shared tests
```

On a Mac, set `bweras.enableIos=true` in `gradle.properties` to build the iOS frameworks.

## Hosting

The live site runs on Google Cloud Run with a Neon Postgres database; see **deploy/HOSTING-GUIDE.md**
(`deploy\setup-cloud.bat` once, then `deploy\deploy.bat` for each release).

## Admissions and the commitment fee

There is **no application fee** and no online payment. The flow is:

1. Parent applies online (or on the basic form for old phones) and gets a reference number.
   An SMS (and an email, if the parent gave an address) confirms receipt straight away.
2. Admissions office reviews and admits: the learner gets an admission number and a commitment fee
   (amount and deadline from **Commitment fee settings**, set by the Director of Studies).
3. The parent is told by SMS and email: pay the commitment fee at the bank, then bring the bank receipt to
   school to collect the admission form. Sent automatically on admission when SMS/email are set up;
   otherwise the dashboard shows the message to send from the office and the officer presses **Mark as told**.
   Without SMS/email set up, every message is written to the server log instead (useful for testing).
4. Parent pays at the bank. The track page shows the amount, deadline and bank details.
5. The parent brings the bank receipt to school and collects the admission form; the office records the
   receipt (slip number, amount, date): the place is **confirmed**.
   The amount counts toward the first term's fees. The dashboard shows places confirmed, awaiting fee
   and overdue for every class.

**Streams and houses:** on admission each learner is placed automatically in the stream and the house with
the fewest learners of her class (S.1 streams A-F; five houses). Names are set in Commitment fee settings
(house names are placeholders until the school confirms them). The dashboard prints the general admission
list, stream lists and house allocation lists, and downloads them for Excel.

The fee amounts, deadline and bank details are placeholders until the school confirms them; the
dashboard warns until they are set. Demo mode uses UGX 300,000 and an example bank.

## Staff accounts

Only two kinds of account exist in this edition:

| Account | Sees |
|---|---|
| Director of Studies (Admin) | Admissions dashboard, Website management, Staff accounts, Access log |
| Admissions officer | Admissions dashboard only |

On a fresh live database with no demo data, the server creates one account, `dos`, and prints a temporary
password in the server log once. Sign in with it, choose a new password, then create the other staff accounts
under **Staff accounts**. Demo accounts (`dos`, `admissions`, `website`, password `demo1234`) exist only in demo mode
and must never be used on the live site.

## Public website

Pages: Home, About (story, headteachers, foundation body, chaplaincy, staff), Academics, Admissions,
Student life, News, Events, Gallery, Old Girls, Downloads, FAQ and Contact (with a message form).
Also `/sitemap.xml` and `/robots.txt` for search engines.

The Director of Studies (Admin account) updates the site from the staff portal → **Website** tab (`/portal/#/staff/website`):
news stories with photos, events calendar, gallery uploads, downloadable documents, contact-form
messages, the announcement bar, the home-page welcome message and social media links.
Uploaded files are stored in `data/website/` (back this folder up together with the database).

Photos in `server/src/main/resources/static/site/` were taken from the school's previous website.
Headteacher portraits are shown only where the old site labelled the photo with the person's name;
the others show initials until the school supplies a photo (`School.headteachers` in `shared/school/School.kt`).

## Admissions office access

The admissions dashboard is **not** linked from the public website or the application portal.
Staff open `/portal/#/admissions` (or `/staff`) and sign in with their own account.
Only **Admin** (Director of Studies) and **Admissions officer** accounts see the Admissions tab, and the
server checks the role on every request. Each decision is recorded with the name of the person who made it.
Create Admissions officer accounts in the staff portal → Staff accounts. The old shared code is off unless the
`STAFF_TOKEN` environment variable is set deliberately.

## Staff account safeguards

- Staff are signed out after 30 minutes without activity (`STAFF_IDLE_MINUTES` in
  `shared/account/Accounts.kt`), both in the browser and on the server.
- Staff sign-ins are not remembered after the browser is closed (shared office computers).
- Every sign-in attempt (successful or failed, with device and IP address) is kept for three months and shown
  to the Director of Studies under Access log → Sign-ins, together with every section each person opened
  (and any blocked attempts to open a section their account may not use).
