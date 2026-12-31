# Connects the school's own address (bweranyangigirls.sc.ug and www.) to the website (run connect-domain.bat;
# go-live.bat runs it too). Safe to run again: it only adds what is missing and shows where things stand.
$ErrorActionPreference = "Continue"
. "$PSScriptRoot\settings.ps1"
function Step($text) { Write-Host ""; Write-Host "=== $text ===" -ForegroundColor Cyan }

$domain = ($PUBLIC_URL -replace '^https?://', '').TrimEnd('/')
if (-not $domain -or $domain -eq "auto" -or $domain -like "*.run.app") { $domain = "bweranyangigirls.sc.ug" }
$names = @($domain)
if ($domain -notlike "www.*" -and ($domain.Split('.').Count -le 3)) { $names += "www.$domain" }

Step "1. Prove to Google that the school owns $domain"
$verified = gcloud domains list-user-verified --format "value(id)" 2>$null
if ($verified -contains $domain) {
    Write-Host "  already proved"
} else {
    Write-Host "  A Google page opens. Sign in with the school's Google account, choose the method"
    Write-Host "  'Domain name provider' and give the TXT record it shows to whoever manages $domain."
    Write-Host "  Once Google says 'Verified', come back here."
    gcloud domains verify $domain
    Read-Host "Press Enter when Google shows the domain as verified"
}

Step "2. Point the address at the website"
foreach ($n in $names) {
    gcloud beta run domain-mappings describe --domain $n --region $REGION --project $PROJECT_ID *> $null
    if ($LASTEXITCODE -ne 0) {
        gcloud beta run domain-mappings create --service $SERVICE --domain $n --region $REGION --project $PROJECT_ID *> $null
        if ($LASTEXITCODE -ne 0) { Write-Host "  Could not connect $n (is step 1 done?)" -ForegroundColor Red; continue }
    }
    Write-Host "  $n connected to the website"
}

Step "3. The records to add where $domain is managed"
Write-Host "Give these to whoever manages the domain. Change ONLY these records: leave any MX (email) records as they are."
Write-Host "They replace the old website's records, so the new website takes over the address."
Write-Host ""
foreach ($n in $names) {
    $json = gcloud beta run domain-mappings describe --domain $n --region $REGION --project $PROJECT_ID --format json 2>$null
    if (-not $json) { continue }
    $m = $json | ConvertFrom-Json
    foreach ($r in $m.status.resourceRecords) {
        $host_ = if ($r.name) { $r.name } else { "@ ($n)" }
        Write-Host ("  {0,-6} {1,-28} {2}" -f $r.type, $host_, $r.rrdata)
    }
}

Step "4. Is it working yet?"
$ready = $true
foreach ($n in $names) {
    $status = gcloud beta run domain-mappings describe --domain $n --region $REGION --project $PROJECT_ID `
        --format "value(status.conditions[0].status,status.conditions[0].message)" 2>$null
    if ($status -like "True*") { Write-Host "  https://$n is ready" -ForegroundColor Green }
    else { $ready = $false; Write-Host "  $n not ready yet: $status" -ForegroundColor Yellow }
}
if (-not $ready) {
    Write-Host ""
    Write-Host "After the records are added it usually takes 15 minutes to a few hours (the https certificate comes last)."
    Write-Host "Run deploy\connect-domain.bat again to check. Until then the website works at its run.app address."
}

# Parents' SMS and emails link to the school's address from now on
if ($PUBLIC_URL -ne "https://$domain") {
    $file = "$PSScriptRoot\settings.ps1"
    $text = Get-Content $file -Raw
    $text = [regex]::Replace($text, '(?m)^\$PUBLIC_URL\s*=\s*.*$', "`$PUBLIC_URL = `"https://$domain`"")
    Set-Content -Path $file -Value $text -NoNewline -Encoding UTF8
    gcloud run services update $SERVICE --region $REGION --project $PROJECT_ID --update-env-vars "PUBLIC_URL=https://$domain" *> $null
    Write-Host ""
    Write-Host "Messages to parents now link to https://$domain" -ForegroundColor Green
}
