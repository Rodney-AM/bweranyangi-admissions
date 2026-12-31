# Putting the Bweranyangi website online (Google Cloud Run + Neon)

The whole site (public website, online admissions, staff portal) runs as **one small serverless
service on Google Cloud Run** - no server for the school to look after.

| Part | Where | Cost |
|---|---|---|
| Website + admissions server | Google Cloud Run, region `europe-west1` (Belgium), serverless | About $0-2/month (sleeps when unused) |
| Database | Neon (Postgres 17), region AWS Europe (Frankfurt) | Free plan: 1 GB, sleeps after 5 idle minutes |
| Uploaded files + nightly backups | Google Cloud Storage bucket, mounted into the server at `/data` | A few cents a month |
| SMS / email | Africa's Talking / the school's mail account | Pay per SMS; email free |

The site is **serverless**: it sleeps when nobody is using it and wakes for the next visitor
(`$ALWAYS_AWAKE = $false`). A school's traffic stays inside Google's free monthly allowance, so the server costs
about **$0-2 a month**. The first visitor after a quiet spell waits **5-10 seconds** while it wakes; everyone after
that gets the usual speed. For the busiest days run `deploy\season.bat on` (kept awake, about $0.45 a day) and
`deploy\season.bat off` afterwards.

> **Who does what:** the developer does this set-up once and publishes updates. The school does **not** need
> to run any of these files - it only uses the website and its admin panel (see **HANDOVER-FOR-SCHOOL.md**).
> All accounts are created with the **school's** email address, so the school owns everything.

---

## One-time set-up (about 1 hour)

### 1. Accounts
1. **Google account for the school** (preferably a school address). Open
   <https://console.cloud.google.com>, create a project (e.g. `bweras-school`) and **switch on billing**
   (a card is needed even for the free tier).
2. In **Billing > Budgets & alerts**, create a budget of **$15/month** with email alerts at 50 % and 100 %.
3. **Neon** account at <https://neon.tech> (same email is fine). Create a project:
   name `bweras`, **Postgres 17**, region **AWS Europe Central (Frankfurt)**.
   Keep the page with the **connection string** open.

### 2. Install the Google Cloud command line (on the developer's PC)
Download and install from <https://cloud.google.com/sdk/docs/install> (Windows installer, default options).

### 3. Run `deploy\setup-cloud.bat`
For the website address you can type **`auto`**: the site then uses Google's own address (`https://...run.app`),
which is filled in after the first deploy and used in parents' SMS and emails. Good for a trial before the domain is ready.

It asks a few questions on screen (project ID, website address, whether SMS / email are ready),
signs you in to Google, switches on the services, creates the storage bucket, asks for the Neon connection
string (and the SMS / email passwords if used), stores every secret in **Secret Manager** (never in the code),
creates the **nightly backup**, and finally **puts the website online** (10-15 minutes the first time).
It prints the address, e.g. `https://bweras-xxxx-ew.a.run.app` - open it to check the website.

### 4. First sign-in
On first start the live site creates one account, **`dos`**, with a temporary password written to the logs.
`setup-cloud.bat` and `deploy.bat` print it at the end; to see it again, run **`deploy\first-password.bat`**.

Sign in at `<address>/portal/#/admissions`, change the password, then under **Staff accounts** create the
Admissions officer accounts. Demo accounts (`demo1234`) do **not** exist on the live site.

### 5. Connect the school's domain
Run **`deploy\connect-domain.bat`** (`go-live.bat` runs it straight after the set-up). It:
1. asks Google to confirm the school owns `bweranyangigirls.sc.ug` (a TXT record, added once where the domain is managed);
2. connects `bweranyangigirls.sc.ug` and `www.bweranyangigirls.sc.ug` to the website;
3. prints the A / AAAA / CNAME records to add where the domain is managed. They replace the old website's records.
   Leave any MX (email) records as they are;
4. switches parents' SMS and email links to `https://bweranyangigirls.sc.ug`.

The https certificate follows within 15 minutes to a few hours. Run `connect-domain.bat` again to see whether it is ready;
until then the website also works at its run.app address.

---

## Everyday tasks

| Task | How |
|---|---|
| Put a new version online | Run `deploy\deploy.bat` (the old version keeps running until the new one is ready) |
| Turn on SMS or email later | Run `setup-cloud.bat` again and answer "yes" to SMS / email |
| See errors | Google Cloud console > Cloud Run > `bweras` > Logs |
| Backups | Cloud Storage > bucket `…-files` > `backups/` - one file per day, last 30 days |
| Backups, second place | Bucket `…-backup-copy` in Johannesburg - one copy a week, 12 weeks kept, each copy locked for 30 days. Every copy is test-restored automatically; the result is in `backups/restore-check.txt` and on `/health` |
| A copy on this computer | Run `deploy\download-backup.bat` (saves the newest backup in Documents\Bweranyangi backups, keeps 8). Once a month is enough |
| SMS delivery reports | After `deploy.bat`, put the address it prints into the Africa's Talking dashboard (SMS > Callback URLs > Delivery Reports). SMS that do not reach the phone then show in the office under "Message not delivered" |
| New office (desktop) app version | Raise `desktopAppVersion` in `composeApp/build.gradle.kts`, run `make-desktop-installer.bat` with the live address, then `deploy\publish-desktop-app.bat`. Office computers show "A new version is available" with a Download button |

### Restoring the database from a backup
1. Download `backups/bweras-YYYY-MM-DD.sql.gz` from the bucket.
2. In Neon, create a **new branch or database** (never restore over the live one directly).
3. `gunzip -c bweras-YYYY-MM-DD.sql.gz | psql "<connection string of the new database>"`
4. Check it, then point the site at it by running `setup-cloud.bat` with the new connection string and `deploy.bat`.

---

## How the site is set up for serverless hosting (for developers)

- **Scale to zero, up to 3 instances** (`--min-instances 0`, `--max-instances 3`): nothing is kept in memory between
  requests - sessions are in the database and the 30-minute list / result-slip links are signed with
  `BWERAS_SIGNING_KEY` (Secret Manager), so they stay valid across sleep, wake and several instances.
- **Parents' ID numbers** are encrypted in the database with `BWERAS_DATA_KEY` (secret `bweras-data-key`, made
  once by setup-cloud.bat or deploy.bat). Never delete or replace that secret: without it the stored ID numbers and
  those in backups cannot be read. The health check warns if the site runs without it.
- **Parent SMS / email are sent before the reply** to the browser - Cloud Run gives almost no CPU to work
  left running after a reply, so background sending could be delayed.
- **Files** go to `BWERAS_DATA_DIR=/data/files` on the Cloud Storage bucket (Cloud Run's own disk is wiped on restart).
- **Start-up**: `--cpu-boost`, Serial GC and C1-only JIT in `JAVA_OPTS`; about 5-10 s from asleep.
- **Database pool**: no idle connections, so Neon can sleep; 20 s connection timeout while it wakes.
- **Smaller downloads**: gzip for pages, scripts and the portal's `.wasm`; photos cached for 7 days.
- **Build**: `Dockerfile` (two stages: Gradle with the production portal, then a Java 21 runtime);
  `.gcloudignore` / `.dockerignore` keep local data (`data/`, `build/`) out of the upload.
- **Backups**: `deploy/backup` is a Cloud Run Job (`pg_dump` → gzip → bucket), started by Cloud Scheduler.
