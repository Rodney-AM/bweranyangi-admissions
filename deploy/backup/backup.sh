#!/bin/sh
# Nightly database backup (Cloud Run Job, 02:00 Kampala time).
#  1. Writes /data/backups/bweras-YYYY-MM-DD.sql.gz (the files bucket) and keeps the last 30 days.
#  2. Once a week, or when the last copy is older than 6 days, copies it to /offsite (a second bucket in another
#     region, see setup-cloud.ps1) and keeps 12 weekly copies there.
#  3. On the same day, restores the copy into a throwaway database inside this job and counts the applications,
#     so we know the backup can really be put back. The result goes to restore-check.txt (read by the website's
#     health check, which alerts the Director of Studies when backups stop or a restore fails).
set -eu
BACKUPS=${BACKUP_DIR:-/data/backups}
OFFSITE=${OFFSITE_DIR:-/offsite}
mkdir -p "$BACKUPS"
day=$(date -u +%Y-%m-%d)
target="$BACKUPS/bweras-$day.sql.gz"
echo "Backing up the database to $target"
# Dump to a file first (not through a pipe), so a failed pg_dump stops the job instead of saving an empty backup
pg_dump --no-owner --no-privileges -f "$BACKUPS/.dump-$day.sql" "$BACKUP_DATABASE_URL"
gzip -9 -c "$BACKUPS/.dump-$day.sql" > "$target.part"
rm -f "$BACKUPS/.dump-$day.sql"
# The dump must have finished: pg_dump writes this line last
if ! gunzip -c "$target.part" | tail -n 5 | grep -q "PostgreSQL database dump complete"; then
  echo "ERROR: the backup is incomplete" >&2
  rm -f "$target.part"
  exit 1
fi
mv "$target.part" "$target"
echo "Backup size: $(du -h "$target" | cut -f1)"
# Remove backups older than 30 days
find "$BACKUPS" -name 'bweras-*.sql.gz' -mtime +30 -print -delete || true

# Runs a command as the postgres user (the database server refuses to run as root)
as_pg() {
  if [ "$(id -u)" = "0" ]; then
    if command -v su-exec >/dev/null 2>&1; then su-exec postgres "$@"; else runuser -u postgres -- "$@"; fi
  else
    "$@"
  fi
}

# Restores $1 into an empty database in a temporary folder and writes the result to restore-check.txt
restore_check() {
  file="$1"
  tmp=$(mktemp -d)
  [ "$(id -u)" = "0" ] && chown postgres "$tmp"
  result="FAILED"
  detail=""
  if as_pg initdb -D "$tmp/db" -A trust -U postgres >/dev/null 2>&1 &&
     as_pg pg_ctl -D "$tmp/db" -o "-p 5499 -k $tmp -c listen_addresses=" -w -l "$tmp/log" start >/dev/null 2>&1; then
    # Statements that only matter on the hosted database (owners, its own settings) may be refused here: they are
    # counted, not fatal. What matters is that the school's tables and records come back.
    errors=$(gunzip -c "$file" | as_pg psql -h "$tmp" -p 5499 -U postgres -q -d postgres 2>&1 >/dev/null | grep -c "ERROR" || true)
    apps=$(as_pg psql -h "$tmp" -p 5499 -U postgres -tAc "select count(*) from applications" postgres 2>/dev/null || echo "")
    tables=$(as_pg psql -h "$tmp" -p 5499 -U postgres -tAc "select count(*) from information_schema.tables where table_schema='public'" postgres 2>/dev/null || echo "")
    if [ -n "$apps" ] && [ -n "$tables" ] && [ "$tables" -gt 3 ]; then
      result="OK"
      detail="applications=$apps tables=$tables skipped_statements=$errors"
    else
      detail="the applications table did not come back (tables=${tables:-none}, errors=$errors)"
    fi
    as_pg pg_ctl -D "$tmp/db" -m fast stop >/dev/null 2>&1 || true
  else
    detail="could not start a test database: $(tail -n 3 "$tmp/log" 2>/dev/null | tr '\n' ' ')"
  fi
  rm -rf "$tmp"
  line="$day $result $(basename "$file") $detail"
  echo "Restore check: $line"
  echo "$line" > "$BACKUPS/restore-check.txt"
  [ "$result" = "OK" ]
}

# Weekly: a copy in the second place, then a test restore of that copy
if [ -d "$OFFSITE" ]; then
  if [ -z "$(find "$OFFSITE" -name 'bweras-*.sql.gz' -mtime -6 2>/dev/null | head -n 1)" ]; then
    echo "Copying this backup to the second place ($OFFSITE)"
    # Written once under its final name: the second place keeps every file for 30 days (retention), so nothing
    # there may be renamed or overwritten
    cp "$target" "$OFFSITE/bweras-$day.sql.gz"
    # 12 weekly copies (about three months)
    ls -1t "$OFFSITE"/bweras-*.sql.gz 2>/dev/null | tail -n +13 | while read -r old; do echo "Removing $old"; rm -f "$old" || true; done
    restore_check "$OFFSITE/bweras-$day.sql.gz"
  else
    echo "The second place already has this week's copy"
  fi
elif [ -z "$(find "$BACKUPS" -name 'restore-check.txt' -mtime -6 2>/dev/null | head -n 1)" ]; then
  # No second place set up yet: still prove once a week that the backup can be put back
  restore_check "$target"
fi
echo "Done"
