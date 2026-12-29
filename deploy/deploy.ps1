# Builds the website in Google Cloud and puts the new version online (run deploy.bat).
# Takes about 10-15 minutes. The previous version keeps running until the new one is ready.
# "Continue": Windows PowerShell turns gcloud's progress messages into errors under "Stop";
# each important step checks gcloud's exit code instead.
$ErrorActionPreference = "Continue"
. "$PSScriptRoot\settings.ps1"
$root = Split-Path $PSScriptRoot -Parent

function Has-Secret($name) { gcloud secrets describe $name --project $PROJECT_ID *> $null; return $LASTEXITCODE -eq 0 }

# "auto" = use Google's own address (https://...run.app), filled in after the first deploy
$autoUrl = [string]::IsNullOrWhiteSpace($PUBLIC_URL) -or $PUBLIC_URL -eq "auto"
$envVars = @(
    "BWERAS_DEMO=false",
    "BWERAS_DATA_DIR=/data/files",
    "BWERAS_BACKUP_DIR=/data/backups"
)
if (-not $autoUrl) { $envVars += "PUBLIC_URL=$PUBLIC_URL" }
$secrets = @(
    "DATABASE_URL=bweras-db-url:latest",
    "DATABASE_USER=bweras-db-user:latest",
    "DATABASE_PASSWORD=bweras-db-password:latest"
)
if (Has-Secret "bweras-signing-key") { $secrets += "BWERAS_SIGNING_KEY=bweras-signing-key:latest" }
# Key that encrypts parents' ID numbers: made on the first deploy that needs it, then NEVER replaced
if (-not (Has-Secret "bweras-data-key")) {
    $bytes = New-Object byte[] 32; [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
    [Convert]::ToBase64String($bytes) | gcloud secrets create bweras-data-key --data-file=- --replication-policy=automatic --project $PROJECT_ID | Out-Null
    if ($LASTEXITCODE -eq 0) { Write-Host "  made the key that protects parents' ID numbers (secret bweras-data-key: never delete it)" }
}
if (Has-Secret "bweras-data-key") { $secrets += "BWERAS_DATA_KEY=bweras-data-key:latest" }
if ($SMS_USERNAME -and (Has-Secret "bweras-sms-api-key")) {
    $envVars += "AT_USERNAME=$SMS_USERNAME"
    if ($SMS_SENDER_ID) { $envVars += "AT_SENDER_ID=$SMS_SENDER_ID" }
    $secrets += "AT_API_KEY=bweras-sms-api-key:latest"
    if (Has-Secret "bweras-at-callback-key") { $secrets += "AT_CALLBACK_KEY=bweras-at-callback-key:latest" }
}
if ($SMTP_HOST -and (Has-Secret "bweras-smtp-password")) {
    $envVars += "SMTP_HOST=$SMTP_HOST", "SMTP_PORT=$SMTP_PORT", "SMTP_USER=$SMTP_USER", "MAIL_FROM=$MAIL_FROM"
    $secrets += "SMTP_PASSWORD=bweras-smtp-password:latest"
}

Write-Host "Building and deploying $SERVICE to $REGION ..." -ForegroundColor Cyan
gcloud run deploy $SERVICE --source $root --region $REGION --project $PROJECT_ID `
    --allow-unauthenticated `
    --execution-environment gen2 `
    --cpu 1 --memory 1Gi --cpu-boost `
    --concurrency 40 --timeout 900 `
    --max-instances 3 --min-instances $(if ($ALWAYS_AWAKE) { 1 } else { 0 }) `
    --add-volume "name=data,type=cloud-storage,bucket=$BUCKET" `
    --add-volume-mount "volume=data,mount-path=/data" `
    --set-env-vars ($envVars -join ",") `
    --set-secrets ($secrets -join ",")
if ($LASTEXITCODE -ne 0) { throw "Deploy failed - see the messages above." }

$url = gcloud run services describe $SERVICE --region $REGION --project $PROJECT_ID --format "value(status.url)"
if ($autoUrl -and $url) {
    # Parents' SMS and emails need the real address: use Google's one and remember it for the next deploy
    gcloud run services update $SERVICE --region $REGION --project $PROJECT_ID --update-env-vars "PUBLIC_URL=$url" *> $null
    $file = "$PSScriptRoot\settings.ps1"
    $text = Get-Content $file -Raw
    $text = [regex]::Replace($text, '(?m)^\$PUBLIC_URL\s*=\s*.*$', "`$PUBLIC_URL = `"$url`"")
    Set-Content -Path $file -Value $text -NoNewline -Encoding UTF8
}
Write-Host ""
Write-Host "Online at $url" -ForegroundColor Green
Write-Host "  Website:     $url"
Write-Host "  Apply:       $url/portal/#/apply"
Write-Host "  Staff login: $url/portal/#/admissions"
if ($SMS_USERNAME -and (Has-Secret "bweras-at-callback-key")) {
    $cb = gcloud secrets versions access latest --secret bweras-at-callback-key --project $PROJECT_ID
    $base = if ($autoUrl) { $url } else { $PUBLIC_URL }
    Write-Host ""
    Write-Host "  SMS delivery reports: in the Africa's Talking dashboard (SMS > Callback URLs > Delivery Reports) enter"
    Write-Host "  $base/api/v1/sms/delivery/$cb"
}
& "$PSScriptRoot\first-password.ps1" -Quiet
