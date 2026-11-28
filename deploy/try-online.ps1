# Free trial: runs the LIVE admissions site on this PC and gives it a public https address through a
# Cloudflare quick tunnel (free, no account). Started by try-online-from-this-pc.bat.
# - Live mode: no demo accounts; one "dos" account with a temporary password shown below.
# - Data stays on this PC in the folder data-trial (separate from the demo's data folder).
# - Email / SMS passwords are kept encrypted for your Windows user in %LOCALAPPDATA%\BweranyangiTrial,
#   never in this folder.
# -Quick: ask no questions (use the saved email / SMS settings, or none the first time)
param([switch]$Quick)
$ErrorActionPreference = "Continue"
$root = Split-Path $PSScriptRoot -Parent
Set-Location $root
$port = 8081
$tools = Join-Path $root "tools"
$cf = Join-Path $tools "cloudflared.exe"
$logs = Join-Path $root "build-logs"
$dataDir = Join-Path $root "data-trial"
$store = Join-Path $env:LOCALAPPDATA "BweranyangiTrial"
$settingsFile = Join-Path $store "settings.xml"
foreach ($d in @($tools, $logs, $dataDir, $store)) { if (-not (Test-Path $d)) { New-Item -ItemType Directory -Path $d | Out-Null } }

function Ask($question, $current) {
    $answer = Read-Host "$question [$current]"
    if ([string]::IsNullOrWhiteSpace($answer)) { return $current } else { return $answer.Trim() }
}
function Plain($secure) { if (-not $secure) { return "" }; [Runtime.InteropServices.Marshal]::PtrToStringAuto([Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)) }
function Stop-Old {
    Get-Process cloudflared -ErrorAction SilentlyContinue | Where-Object { $_.Path -eq $cf } | Stop-Process -Force -ErrorAction SilentlyContinue
    Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue | ForEach-Object {
        Stop-Process -Id $_.OwningProcess -Force -ErrorAction SilentlyContinue }
}

Write-Host ""
Write-Host "Bweranyangi admissions - free trial online from this PC" -ForegroundColor Green
Write-Host "The site is online only while this window is open and the PC is connected."
Write-Host ""

# ---- Settings (asked the first time, then remembered)
$s = $null
if (Test-Path $settingsFile) { try { $s = Import-Clixml $settingsFile } catch { $s = $null } }
if ($s -and -not $Quick) {
    $keep = Read-Host "Use the saved email / SMS settings? (Enter = yes, n = change them)"
    if ($keep -like "n*") { $s = $null }
}
if (-not $s -and $Quick) {
    $bytes = New-Object byte[] 32; [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
    $s = @{ SmtpUser = ""; SmtpPassword = $null; SmsKey = $null; SigningKey = (ConvertTo-SecureString ([Convert]::ToBase64String($bytes)) -AsPlainText -Force) }
    $s | Export-Clixml $settingsFile
    Write-Host "Quick start: email and SMS are off (run try-online-from-this-pc.bat normally to add them)." -ForegroundColor DarkGray
}
if (-not $s) {
    $s = @{ SmtpUser = ""; SmtpPassword = $null; SmsKey = $null; SigningKey = $null }
    if (Test-Path $settingsFile) { try { $old = Import-Clixml $settingsFile; $s.SigningKey = $old.SigningKey } catch { } }
    $mail = Ask "Send emails to parents from a Gmail account? (yes/no)" "yes"
    if ($mail -like "y*") {
        $s.SmtpUser = Ask "  Gmail address" ""
        $s.SmtpPassword = Read-Host "  Gmail app password (16 letters, hidden)" -AsSecureString
    }
    $sms = Ask "Send SMS through the free Africa's Talking sandbox? (yes/no)" "no"
    if ($sms -like "y*") { $s.SmsKey = Read-Host "  Sandbox API key (hidden)" -AsSecureString }
    if (-not $s.SigningKey) {
        $bytes = New-Object byte[] 32; [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
        $s.SigningKey = ConvertTo-SecureString ([Convert]::ToBase64String($bytes)) -AsPlainText -Force
    }
    $s | Export-Clixml $settingsFile
    Write-Host "  Saved (encrypted for your Windows user)." -ForegroundColor DarkGray
}

# ---- The free public address (Cloudflare quick tunnel)
if (-not (Test-Path $cf)) {
    Write-Host ""
    Write-Host "Downloading Cloudflare's tunnel program (once, about 60 MB) from Cloudflare's official GitHub page..."
    & curl.exe -L --fail -o $cf "https://github.com/cloudflare/cloudflared/releases/latest/download/cloudflared-windows-amd64.exe"
    if ($LASTEXITCODE -ne 0 -or -not (Test-Path $cf)) { Write-Host "FAILED to download cloudflared - check the internet connection." -ForegroundColor Red; return }
}
Stop-Old
$cfLog = Join-Path $logs "tunnel.log"
Remove-Item $cfLog -ErrorAction SilentlyContinue
$tunnel = Start-Process -FilePath $cf -ArgumentList "tunnel --no-autoupdate --url http://localhost:$port" `
    -RedirectStandardError $cfLog -RedirectStandardOutput (Join-Path $logs "tunnel-out.log") -WindowStyle Hidden -PassThru
Write-Host ""
Write-Host "Opening the public address..."
$url = $null
foreach ($i in 1..60) {
    Start-Sleep -Seconds 1
    if (Test-Path $cfLog) {
        $m = Select-String -Path $cfLog -Pattern "https://[a-z0-9-]+\.trycloudflare\.com" -AllMatches -ErrorAction SilentlyContinue | Select-Object -First 1
        if ($m) { $url = $m.Matches[0].Value; break }
    }
}
if (-not $url) { Write-Host "FAILED to open the public address - see build-logs\tunnel.log" -ForegroundColor Red; Stop-Old; return }

# ---- Start the LIVE site
$env:PORT = "$port"
$env:PUBLIC_URL = $url
$env:BWERAS_DEMO = "false"
$env:BWERAS_DATA_DIR = $dataDir
$env:BWERAS_SIGNING_KEY = Plain $s.SigningKey
if ($s.SmtpUser -and $s.SmtpPassword) {
    $env:SMTP_HOST = "smtp.gmail.com"; $env:SMTP_PORT = "587"; $env:SMTP_USER = $s.SmtpUser; $env:MAIL_FROM = $s.SmtpUser
    $env:SMTP_PASSWORD = Plain $s.SmtpPassword
} else { foreach ($n in "SMTP_HOST","SMTP_USER","SMTP_PASSWORD","MAIL_FROM") { Remove-Item "Env:$n" -ErrorAction SilentlyContinue } }
if ($s.SmsKey) { $env:AT_USERNAME = "sandbox"; $env:AT_API_KEY = Plain $s.SmsKey }
else { foreach ($n in "AT_USERNAME","AT_API_KEY") { Remove-Item "Env:$n" -ErrorAction SilentlyContinue } }

$siteLog = Join-Path $logs "trial.log"
Remove-Item $siteLog -ErrorAction SilentlyContinue
Write-Host "Starting the website. The first time builds it - allow 10-20 minutes; later starts take about a minute."
$site = Start-Process -FilePath "cmd.exe" -ArgumentList "/c gradlew.bat :server:run --console=plain > `"$siteLog`" 2>&1" -WindowStyle Hidden -PassThru
$ready = $false
foreach ($i in 1..900) {
    try { Invoke-WebRequest -UseBasicParsing "http://localhost:$port/health" -TimeoutSec 2 | Out-Null; $ready = $true; break } catch { Start-Sleep -Seconds 2 }
    if ($site.HasExited) { break }
}
if (-not $ready) { Write-Host "FAILED to start the website - see build-logs\trial.log" -ForegroundColor Red; Stop-Old; return }

Write-Host ""
Write-Host "=================================================================" -ForegroundColor Green
Write-Host " ONLINE (LIVE mode, no demo accounts)" -ForegroundColor Green
Write-Host "   Website:     $url"
Write-Host "   Apply:       $url/portal/#/apply"
Write-Host "   Track:       $url/portal/#/track"
Write-Host "   Staff login: $url/portal/#/admissions"
$pw = Select-String -Path $siteLog -Pattern "temporary password '([^']+)'" | Select-Object -First 1
if ($pw) {
    Write-Host "   First sign-in: username dos, temporary password $($pw.Matches[0].Groups[1].Value)" -ForegroundColor Yellow
    Write-Host "   (you choose your own password at first sign-in)"
} else {
    Write-Host "   Sign in as dos with the password you chose."
}
Write-Host "   Email: $(if ($env:SMTP_USER) { "from $env:SMTP_USER" } else { 'off (messages are written to build-logs\trial.log)' })"
Write-Host "   SMS:   $(if ($env:AT_USERNAME) { 'Africa''s Talking sandbox - see the simulator' } else { 'off (messages are written to build-logs\trial.log)' })"
Write-Host " The address changes each time you start this file."
Write-Host "=================================================================" -ForegroundColor Green
Set-Content -Path (Join-Path $root "TRIAL-ADDRESS.txt") -Value "Website: $url`r`nApply: $url/portal/#/apply`r`nStaff login: $url/portal/#/admissions"
Start-Process $url
Write-Host ""
Read-Host "Keep this window open. Press Enter here to take the site offline"
Stop-Old
Write-Host "Offline. Your trial data is kept in data-trial for next time." -ForegroundColor Green
