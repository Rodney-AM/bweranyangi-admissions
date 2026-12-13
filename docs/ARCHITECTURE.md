# Architecture

## Goals
- **One language (Kotlin) everywhere** - website, backend, Desktop, Web, Android and iOS apps.
- **One central platform** - shared login, one database, shared rules; new systems (library,
  fees, results, HR…) plug in as modules instead of separate products.
- **Works in Uganda** - light pages for slow mobile data, fees through SchoolPay and the school's bank accounts, SMS-friendly.

## Shape: a modular monolith that can split later

```
                ┌──────────────── shared (KMP) ────────────────┐
                │ models • validation • school facts • API client│
                └───────┬───────────────┬───────────────┬───────┘
                        │               │               │
                 server (Ktor)   composeApp (CMP)   future apps
                 ─ public website  ─ Desktop          ─ Android / iOS parent app
                 ─ admissions API  ─ Web (Wasm)       ─ library kiosk …
                 ─ payments
                 ─ PostgreSQL
```

Each business area is a package (and later a Gradle module) inside the server -
`admissions` today; `library`, `fees`, `results` next. They share authentication, the database
connection and the shared models, so the school gets one platform, not several disconnected
systems. If one area later needs to scale on its own, it can be lifted out into its own service
because its boundaries are already clean.

## Hybrid web: HTML for information, Compose for the portal
- **Public pages** (home, about, admissions info, contact) are server-rendered HTML from Kotlin
  (kotlinx.html): instant on mobile data and readable by Google.
- **The portal** (`/portal`: apply for any class, track an application, staff dashboard) is
  Compose Multiplatform compiled to WebAssembly. Its screens live in `composeApp/commonMain`,
  so the Android and iOS apps reuse them unchanged - only a small `PortalPlatform`
  implementation (file picker, opening links, routing) is written per platform.
- **Fallback**: browsers without WebAssembly GC (older phones) are sent automatically to
  `/basic/apply`, simple HTML forms that use the same shared form mapping and validation.

## Data
- Flyway migrations in `server/src/main/resources/db/migration`.
- `applications` keeps flat, indexed columns for searching/sorting and the full application as
  JSON, so the shared model can grow without a migration for every field.
- Local demo: embedded H2 (PostgreSQL mode) in `./data`. Production: PostgreSQL.

## Fees and parent notices
No application fee and no online payment in this edition. After admission the parent pays a
commitment fee at the bank; the office records the bank receipt, which confirms the place.
Parents are told by SMS through Africa's Talking when it is configured, otherwise by the office.

## Roadmap
1. **Accounts** - parent sign-in by phone (SMS code); staff accounts with roles
   (SuperAdmin, Headteacher, Admissions, Bursar, Librarian…), replacing the demo staff token.
2. **Notifications** - SMS (Africa's Talking) on submission, payment and admission.
3. **Admission letters** - PDF with badge and admission number, downloadable by parents.
4. **Android & iOS** - enable targets in `composeApp` (`bweras.enableAndroid` / `bweras.enableIos`).
5. **Library module** - catalogue, loans, returns, fines; shares students and staff with admissions.
6. **Content management** - staff edit news, fees and cut-offs from the staff app.
