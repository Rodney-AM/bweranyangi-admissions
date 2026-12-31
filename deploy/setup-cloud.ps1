# One-time set-up of Google Cloud for the Bweranyangi website (run setup-cloud.bat).
# Safe to run again: steps that are already done are skipped.
# "Continue": Windows PowerShell turns gcloud's progress messages into errors under "Stop";
# each important step checks gcloud's exit code instead.
$ErrorActionPreference = "Continue"
. "$PSScriptRoot\settings.ps1"

function Step($text) { Write-Host ""; Write-Host "=== $text ===" -ForegroundColor Cyan }
function Has-Secret($name) { gcloud secrets describe $name --project $PROJECT_ID *> $null; return $LASTEXITCODE -eq 0 }
function Put-Secret($name, $value) {
    if (Has-Secret $name) { $value | gcloud secrets versions add $name --data-file=- --project $PROJECT_ID | Out-Null }
    else { $value | gcloud secrets create $name --data-file=- --replication-policy=automatic --project $PROJECT_ID | Out-Null }
    Write-Host "  saved secret $name"
}
function Check($what) { if ($LASTEXITCODE -ne 0) { Write-Host "FAILED: $what" -ForegroundColor Red; Read-Host "Press Enter to close"; exit 1 } }
function Plain($secure) { [Runtime.InteropServices.Marshal]::PtrToStringAuto([Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)) }

# ---- Questions (answers are saved in settings.ps1; press Enter to keep the value in brackets)
function Ask($question, $current) {
    $answer = Read-Host "$question [$current]"
    if ([string]::IsNullOrWhiteSpace($answer)) { return $current } else { return $answer.Trim() }
}
function Save-Setting($name, $value) {
    $file = "$PSScriptRoot\settings.ps1"
    $text = Get-Content $file -Raw
    # In the replacement, $$ stands for one literal $
    $text = [regex]::Replace($text, "(?m)^\`$$name\s*=\s*.*$", "`$`$$name = `"$value`"")
    Set-Content -Path $file -Value $text -NoNewline -Encoding UTF8
}
Write-Host ""
Write-Host "Bweranyangi website - first-time set-up" -ForegroundColor Green
Write-Host "Answer a few questions. Press Enter to keep the suggestion in [brackets]."
Write-Host ""
$PROJECT_ID = Ask "Google Cloud project ID (from console.cloud.google.com)" $PROJECT_ID
Write-Host "Website address: type auto to use Google's free address (https://...run.app), e.g. for a trial."
$PUBLIC_URL = Ask "Website address parents will use" $PUBLIC_URL
$BUCKET = "$PROJECT_ID-files"
Save-Setting "PROJECT_ID" $PROJECT_ID
Save-Setting "PUBLIC_URL" $PUBLIC_URL
$useSms = Ask "Send SMS through Africa's Talking now? (yes/no)" $(if ($SMS_USERNAME) { "yes" } else { "no" })
if ($useSms -like "y*") {
    Write-Host "  For a free trial use the username sandbox: messages then appear in Africa's Talking's simulator, not on phones."
    $SMS_USERNAME = Ask "  Africa's Talking username" $SMS_USERNAME
    $SMS_SENDER_ID = Ask "  Sender name (optional, e.g. BWERANYANGI)" $SMS_SENDER_ID
} else { $SMS_USERNAME = "" }
Save-Setting "SMS_USERNAME" $SMS_USERNAME
Save-Setting "SMS_SENDER_ID" $SMS_SENDER_ID
$useMail = Ask "Send emails from the school's email account now? (yes/no)" $(if ($SMTP_HOST) { "yes" } else { "no" })
if ($useMail -like "y*") {
    $SMTP_USER = Ask "  School email address" $(if ($SMTP_USER) { $SMTP_USER } else { "bweranyangisss@gmail.com" })
    $SMTP_HOST = Ask "  Mail server (Gmail / Google Workspace: smtp.gmail.com)" $(if ($SMTP_HOST) { $SMTP_HOST } else { "smtp.gmail.com" })
    $MAIL_FROM = $SMTP_USER
} else { $SMTP_HOST = "" }
Save-Setting "SMTP_HOST" $SMTP_HOST
Save-Setting "SMTP_USER" $SMTP_USER
Save-Setting "MAIL_FROM" $MAIL_FROM

Step "Signing in to Google Cloud (a browser window opens)"
gcloud auth login; Check "sign in"
gcloud config set project $PROJECT_ID; Check "choose project $PROJECT_ID (does it exist, with billing switched on?)"

Step "Switching on the services the website uses"
gcloud services enable run.googleapis.com cloudbuild.googleapis.com artifactregistry.googleapis.com `
    secretmanager.googleapis.com cloudscheduler.googleapis.com storage.googleapis.com --project $PROJECT_ID
Check "switch on services (is billing switched on for the project?)"

Step "Storage bucket for uploaded files and backups: gs://$BUCKET"
gcloud storage buckets describe "gs://$BUCKET" *> $null
if ($LASTEXITCODE -ne 0) {
    gcloud storage buckets create "gs://$BUCKET" --location $REGION --uniform-bucket-level-access --public-access-prevention --project $PROJECT_ID
    Check "create bucket (the name must be unique worldwide; change BUCKET in settings.ps1)"
} else { Write-Host "  already exists" }

Step "Database (Neon)"
Write-Host "In the Neon console, open your project > Connect, and copy the connection string."
Write-Host "It looks like: postgresql://user:password@ep-xxxx.eu-central-1.aws.neon.tech/neondb?sslmode=require"
$neon = Plain (Read-Host "Paste it here (it is hidden as you paste)" -AsSecureString)
if ($neon -notmatch '^postgres(?:ql)?://([^:]+):([^@]+)@([^/]+)/([^?]+)') { throw "That does not look like a Neon connection string." }
$dbUser = $Matches[1]; $dbPass = [Uri]::UnescapeDataString($Matches[2]); $dbHost = $Matches[3]; $dbName = $Matches[4]
Put-Secret "bweras-db-url" "jdbc:postgresql://$dbHost/$dbName`?sslmode=require"
Put-Secret "bweras-db-user" $dbUser
Put-Secret "bweras-db-password" $dbPass
Put-Secret "bweras-backup-db-url" $neon
# Key that signs the 30-minute list / result-slip links (made once; kept the same so links survive restarts)
if (-not (Has-Secret "bweras-signing-key")) {
    $bytes = New-Object byte[] 32; [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
    Put-Secret "bweras-signing-key" ([Convert]::ToBase64String($bytes))
}
# Key that encrypts parents' ID numbers in the database. Made once and NEVER replaced:
# with a different key the stored ID numbers can no longer be read.
if (-not (Has-Secret "bweras-data-key")) {
    $bytes = New-Object byte[] 32; [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
    Put-Secret "bweras-data-key" ([Convert]::ToBase64String($bytes))
}

if ($SMS_USERNAME) {
    Step "SMS (Africa's Talking)"
    $key = Plain (Read-Host "Africa's Talking API key (hidden)" -AsSecureString)
    if ($key) { Put-Secret "bweras-sms-api-key" $key }
    # The secret part of the delivery-report address (made once, kept the same)
    if (-not (Has-Secret "bweras-at-callback-key")) {
        $bytes = New-Object byte[] 24; [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
        Put-Secret "bweras-at-callback-key" (([Convert]::ToBase64String($bytes)) -replace '[+/=]', '')
    }
}
if ($SMTP_HOST) {
    Step "Email ($SMTP_USER)"
    $pw = Plain (Read-Host "App password for $SMTP_USER (hidden)" -AsSecureString)
    if ($pw) { Put-Secret "bweras-smtp-password" $pw }
}

Step "Permissions for the website's service account"
$number = gcloud projects describe $PROJECT_ID --format="value(projectNumber)"
$sa = "$number-compute@developer.gserviceaccount.com"
gcloud projects add-iam-policy-binding $PROJECT_ID --member "serviceAccount:$sa" --role roles/secretmanager.secretAccessor --condition=None | Out-Null
gcloud storage buckets add-iam-policy-binding "gs://$BUCKET" --member "serviceAccount:$sa" --role roles/storage.objectAdmin | Out-Null
gcloud projects add-iam-policy-binding $PROJECT_ID --member "serviceAccount:$sa" --role roles/run.invoker --condition=None | Out-Null
Write-Host "  done ($sa)"

Step "Second place for the backups: gs://$BACKUP_COPY_BUCKET ($BACKUP_COPY_REGION)"
gcloud storage buckets describe "gs://$BACKUP_COPY_BUCKET" *> $null
if ($LASTEXITCODE -ne 0) {
    gcloud storage buckets create "gs://$BACKUP_COPY_BUCKET" --location $BACKUP_COPY_REGION --uniform-bucket-level-access --public-access-prevention --project $PROJECT_ID
    # A copy cannot be deleted or overwritten for 30 days, even by mistake
    gcloud storage buckets update "gs://$BACKUP_COPY_BUCKET" --retention-period 30d | Out-Null
}
gcloud storage buckets add-iam-policy-binding "gs://$BACKUP_COPY_BUCKET" --member "serviceAccount:$sa" --role roles/storage.objectAdmin | Out-Null

Step "Nightly database backup (02:00 Kampala time, kept 30 days; weekly copy to the second place, test-restored)"
gcloud run jobs deploy "$SERVICE-backup" --source "$PSScriptRoot\backup" --region $REGION --project $PROJECT_ID `
    --add-volume "name=data,type=cloud-storage,bucket=$BUCKET" --add-volume-mount "volume=data,mount-path=/data" `
    --add-volume "name=offsite,type=cloud-storage,bucket=$BACKUP_COPY_BUCKET" --add-volume-mount "volume=offsite,mount-path=/offsite" `
    --set-secrets "BACKUP_DATABASE_URL=bweras-backup-db-url:latest" --task-timeout 1800 --max-retries 1 --memory 512Mi
Check "create the backup job"
gcloud scheduler jobs describe "$SERVICE-backup-nightly" --location $REGION --project $PROJECT_ID *> $null
if ($LASTEXITCODE -ne 0) {
    gcloud scheduler jobs create http "$SERVICE-backup-nightly" --location $REGION --project $PROJECT_ID `
        --schedule "0 2 * * *" --time-zone "Africa/Kampala" --http-method POST `
        --uri "https://run.googleapis.com/v2/projects/$PROJECT_ID/locations/$REGION/jobs/$SERVICE-backup`:run" `
        --oauth-service-account-email $sa
} else { Write-Host "  schedule already exists" }

Step "Putting the website online (10-15 minutes the first time)"
& "$PSScriptRoot\deploy.ps1"
