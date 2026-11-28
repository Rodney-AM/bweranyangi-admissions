# ============================================================================
# Publishes a new version of the office (desktop) app on the live website.
# Office computers then show "A new version of the office app is available" with a Download button.
#
# Before running: raise desktopAppVersion in composeApp\build.gradle.kts (e.g. 1.1.0 -> 1.2.0)
# and run make-desktop-installer.bat with the live website address.
# ============================================================================
$ErrorActionPreference = "Continue"
Set-Location $PSScriptRoot
. .\settings.ps1

$gradle = Get-Content ..\composeApp\build.gradle.kts -Raw
$version = [regex]::Match($gradle, 'desktopAppVersion\s*=\s*"([^"]+)"').Groups[1].Value
$msi = Get-ChildItem ..\composeApp\build\compose\binaries\main\msi\*.msi -ErrorAction SilentlyContinue |
    Sort-Object LastWriteTime -Descending | Select-Object -First 1

if (-not $version) { Write-Host "Could not read desktopAppVersion from composeApp\build.gradle.kts." -ForegroundColor Red; exit 1 }
if (-not $msi) { Write-Host "No installer found. Run make-desktop-installer.bat first (with the live website address)." -ForegroundColor Red; exit 1 }

Write-Host ""
Write-Host "Version   : $version"
Write-Host "Installer : $($msi.Name)  ($([math]::Round($msi.Length / 1MB, 1)) MB, made $($msi.LastWriteTime))"
Write-Host "Goes to   : gs://$BUCKET/files/downloads/"
Write-Host ""
$note = Read-Host "One line for the office (what is new), or press Enter for none"
$answer = Read-Host "Publish version $version now? (y/n)"
if ($answer -ne "y") { Write-Host "Nothing published."; exit 0 }

$versionFile = Join-Path $env:TEMP "staff-app-version.txt"
Set-Content -Path $versionFile -Value @($version, $note) -Encoding ascii

# Installer first, version file last: office computers only hear about the new version once its installer is there
gcloud storage cp $msi.FullName "gs://$BUCKET/files/downloads/Bweranyangi-Staff-Portal.msi" --project $PROJECT_ID
if ($LASTEXITCODE -ne 0) { Write-Host "Upload failed (see above). Nothing was announced." -ForegroundColor Red; exit 1 }
gcloud storage cp $versionFile "gs://$BUCKET/files/downloads/staff-app-version.txt" --project $PROJECT_ID
if ($LASTEXITCODE -ne 0) { Write-Host "The installer is uploaded but the version file failed - run this again." -ForegroundColor Red; exit 1 }

Write-Host ""
Write-Host "Published. Office computers will offer version $version within a few hours (or at once from Settings > Check for updates)." -ForegroundColor Green
