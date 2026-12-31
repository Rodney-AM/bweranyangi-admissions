# ============================================================================
# Bweranyangi hosting settings. setup-cloud.bat asks for these on screen and saves them here,
# so nobody needs to edit this file by hand.
# Nothing secret goes in this file (passwords are asked for and kept in Google Secret Manager).
# ============================================================================

# Google Cloud project ID (create it at https://console.cloud.google.com/projectcreate)
$PROJECT_ID = "bweras-school"

# Region: Belgium. Close enough to Uganda, cheapest price tier, supports custom domains.
$REGION = "europe-west1"

# Name of the website service and of the storage bucket for uploaded files and backups
$SERVICE = "bweras"
$BUCKET  = "$PROJECT_ID-files"

# Second place for the backups: a bucket in another region (Johannesburg), kept apart from the website's own bucket.
# A copy goes there once a week (12 weeks kept) and is test-restored automatically.
$BACKUP_COPY_BUCKET = "$PROJECT_ID-backup-copy"
$BACKUP_COPY_REGION = "africa-south1"

# Serverless (the normal set-up): the website sleeps when nobody is using it and wakes for the next visitor.
# Costs about $0-2 a month (inside Google's free allowance); the first visitor after a quiet spell waits 5-10 seconds.
# $true = kept awake all the time (about $13 a month) - e.g. only on the first days of admissions (season.bat on).
$ALWAYS_AWAKE = $false

# The address parents will use. Until the domain is connected, use the run.app address
# that the first deploy prints (e.g. https://bweras-abc123-ew.a.run.app).
$PUBLIC_URL = "https://portal.bweranyangigirls.sc.ug"

# --- Optional: SMS (Africa's Talking). Leave $SMS_USERNAME empty to switch SMS off.
$SMS_USERNAME  = ""          # e.g. "bweranyangi" (or "sandbox" for testing)
$SMS_SENDER_ID = ""          # registered sender name, e.g. "BWERANYANGI" (optional)

# --- Optional: email through the school's mail account. Leave $SMTP_HOST empty to switch email off.
$SMTP_HOST = ""              # e.g. "smtp.gmail.com"
$SMTP_PORT = "587"
$SMTP_USER = ""              # the school's email: "bweranyangisss@gmail.com"
$MAIL_FROM = ""              # usually the same as SMTP_USER
