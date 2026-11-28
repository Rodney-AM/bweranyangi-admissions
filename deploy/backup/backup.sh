#!/bin/sh
# Writes /data/backups/bweras-YYYY-MM-DD.sql.gz to the Cloud Storage bucket and keeps the last 30 days.
set -eu
mkdir -p /data/backups
day=$(date -u +%Y-%m-%d)
target="/data/backups/bweras-$day.sql.gz"
echo "Backing up the database to $target"
# Dump to a file first (not through a pipe), so a failed pg_dump stops the job instead of saving an empty backup
pg_dump --no-owner --no-privileges -f "/data/backups/.dump-$day.sql" "$BACKUP_DATABASE_URL"
gzip -9 -c "/data/backups/.dump-$day.sql" > "$target.part"
rm -f "/data/backups/.dump-$day.sql"
# The dump must have finished: pg_dump writes this line last
if ! gunzip -c "$target.part" | tail -n 5 | grep -q "PostgreSQL database dump complete"; then
  echo "ERROR: the backup is incomplete" >&2
  rm -f "$target.part"
  exit 1
fi
mv "$target.part" "$target"
echo "Backup size: $(du -h "$target" | cut -f1)"
# Remove backups older than 30 days
find /data/backups -name 'bweras-*.sql.gz' -mtime +30 -print -delete || true
echo "Done"
