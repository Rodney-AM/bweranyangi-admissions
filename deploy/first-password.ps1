# Shows the Director of Studies' first temporary password (run first-password.bat).
# The live site creates one account, "dos", the first time it starts, and writes its temporary password to the logs.
param([switch]$Quiet)
$ErrorActionPreference = "Continue"
. "$PSScriptRoot\settings.ps1"
$url = gcloud run services describe $SERVICE --region $REGION --project $PROJECT_ID --format "value(status.url)" 2>$null
if (-not $url) { Write-Host "The website is not online yet - run setup-cloud.bat first." -ForegroundColor Red; return }
# Wake the website so it has started at least once
try { Invoke-WebRequest "$url/health" -UseBasicParsing -TimeoutSec 60 | Out-Null } catch { }
$line = $null
foreach ($try in 1..6) {
    $line = gcloud logging read "resource.type=cloud_run_revision AND resource.labels.service_name=$SERVICE AND textPayload:`"temporary password`"" `
        --project $PROJECT_ID --limit 1 --freshness 30d --format "value(textPayload)" 2>$null
    if ($line) { break }
    Start-Sleep -Seconds 10
}
Write-Host ""
if ($line -match "temporary password '([^']+)'") {
    Write-Host "First sign-in (Director of Studies):" -ForegroundColor Green
    Write-Host "  Address:  $url/portal/#/admissions"
    Write-Host "  Username: dos"
    Write-Host "  Password: $($Matches[1])   (temporary - you choose your own at first sign-in)"
} elseif (-not $Quiet) {
    Write-Host "No first password found. Either the dos password was already changed (sign in with yours)," -ForegroundColor Yellow
    Write-Host "or the website is still starting: wait a minute and run first-password.bat again." -ForegroundColor Yellow
} else {
    Write-Host "To see the Director of Studies' first password later, run first-password.bat." -ForegroundColor Yellow
}
