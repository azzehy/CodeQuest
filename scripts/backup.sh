#!/usr/bin/env bash
# Nightly database backup: compressed dump, 14 days kept. Run from the project folder (it reads .env).
#   crontab: 15 3 * * * cd /opt/codequest && ./scripts/backup.sh >> /var/log/codequest-backup.log 2>&1
# A backup that lives only on the same server is not a backup: copy the folder somewhere else too.
set -euo pipefail
cd "$(dirname "$0")/.."
set -a; . ./.env; set +a
dir="${BACKUP_DIR:-/var/backups/codequest}"
mkdir -p "$dir"
file="$dir/codequest-$(date -u +%Y%m%dT%H%M%SZ).sql.gz"
docker compose -f docker-compose.prod.yml exec -T db pg_dump -U "${DB_USER:-codequest}" "${DB_NAME:-codequest}" | gzip > "$file"
test -s "$file"
find "$dir" -name 'codequest-*.sql.gz' -mtime +14 -delete
echo "$(date -u +%FT%TZ) wrote $file ($(du -h "$file" | cut -f1))"
