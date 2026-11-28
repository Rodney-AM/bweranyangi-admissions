# OPTIONAL - the site normally sleeps when unused (serverless, $ALWAYS_AWAKE = $false in settings.ps1).
# For the busiest days (e.g. the first week of admissions, results day) keep it awake, then switch back:
# "on" costs about $0.45 a day; "off" returns to about $0 a month.
# Usage: season.bat on   |   season.bat off
param([string]$mode = "")
# "Continue": Windows PowerShell turns gcloud's progress messages into errors under "Stop";
# each important step checks gcloud's exit code instead.
$ErrorActionPreference = "Continue"
. "$PSScriptRoot\settings.ps1"
switch ($mode.ToLower()) {
    "on"  { gcloud run services update $SERVICE --region $REGION --project $PROJECT_ID --min-instances 1; Write-Host "Admissions season ON: the website stays awake." -ForegroundColor Green }
    "off" { gcloud run services update $SERVICE --region $REGION --project $PROJECT_ID --min-instances 0; Write-Host "Admissions season OFF: the website sleeps when nobody is using it (free)." -ForegroundColor Green }
    default { Write-Host "Use: season.bat on   or   season.bat off" }
}
