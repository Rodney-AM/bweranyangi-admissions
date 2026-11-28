# Branches: how changes reach production

The code lives at https://github.com/Rodney-AM/bweranyangi-admissions (private).

| Branch | What it is |
|---|---|
| `main` | **Production.** What the school's live site runs. Only changes from `develop` are merged here. |
| `develop` | **Testing.** Finished changes are merged here and tried before release. |
| `change/...` | **One change each** (e.g. `change/sickbay-allergies`). Made from `develop`, merged back into `develop`. |

GitHub builds the code and runs all the tests on every branch ("Build and test" in the **Actions** tab).
Merge only when it shows a green tick.

## The double-click tools (folder `git-tools`)

| File | When |
|---|---|
| `0-connect-to-github.bat` | Once on each computer. Needs Git for Windows (the file opens the download page if it is missing) and a GitHub sign-in. |
| `1-start-a-change.bat` | Before each change: makes a `change/...` branch from the latest `develop`. |
| `2-save-my-change.bat` | Saves your work and sends the branch to GitHub (as often as you like). |
| `3-ask-to-merge-into-develop.bat` | Opens GitHub to merge the change into `develop`. |
| `4-release-to-production.bat` | Opens GitHub to merge `develop` into `main` (production). |
| `5-get-latest.bat` | Brings this computer up to date with `develop`. |
| `6-try-a-branch.bat` | Puts the code of any branch (e.g. one the developer sent) in this folder, to try it with `run-desktop.bat` or `start-website.bat`. |

## Rules

- Never commit passwords, keys or the `data` folder. Secrets stay in Secret Manager / the host's settings.
- Database changes go in a **new** Flyway file (`V15__...sql`, `V16__...sql`). Never edit a migration that has
  already run anywhere.
- Note each change in `CHANGELOG.md`.

## Running the desktop app from the code on GitHub

GitHub keeps the code; the app runs from this folder. So: bring the code you want into the folder, then run it.

1. `git-tools\5-get-latest.bat` (latest `develop`) or `git-tools\6-try-a-branch.bat` (any branch).
2. Close the "Bweranyangi website" window if it is open, so it rebuilds with the new code.
3. `run-desktop.bat` - it starts the website on this computer if needed, then the desktop app.
