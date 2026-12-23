# Copies the newest database backup to this computer (run download-backup.bat), so the school also holds a copy
# outside Google. Keeps the last 8 copies in Documents\Bweranyangi backups. Needs gcloud, signed in (setup-cloud.bat).
$ErrorActionPreference = "Continue"
. "$PSScriptRoot\settings.ps1"

$dest = Join-Path ([Environment]::GetFolderPath("MyDocuments")) "Bweranyangi backups"
New-Item -ItemType Directory -Force -Path $dest | Out-Null

Write-Host "Looking for the newest backup in gs://$BUCKET/backups ..." -ForegroundColor Cyan
$newest = gcloud storage ls "gs://$BUCKET/backups/bweras-*.sql.gz" --project $PROJECT_ID 2>$null | Sort-Object | Select-Object -Last 1
if (-not $newest) { Write-Host "No backup found yet. The first one is made at 02:00 the night after setup." -ForegroundColor Yellow; exit 1 }

$name = Split-Path $newest -Leaf
gcloud storage cp $newest (Join-Path $dest $name) --project $PROJECT_ID
if ($LASTEXITCODE -ne 0) { Write-Host "The copy failed - see the messages above." -ForegroundColor Red; exit 1 }

# The result of the last test restore, for peace of mind
$check = gcloud storage cat "gs://$BUCKET/backups/restore-check.txt" --project $PROJECT_ID 2>$null
if ($check) { Write-Host "Last test restore: $check" }

# Keep the 8 newest copies on this computer
Get-ChildItem $dest -Filter "bweras-*.sql.gz" | Sort-Object Name -Descending | Select-Object -Skip 8 | Remove-Item -Force
Write-Host ""
Write-Host "Saved $name in $dest" -ForegroundColor Green
Write-Host "Keep this folder on a second disk or a flash drive as well, once a month."
