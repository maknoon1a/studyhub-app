#!/usr/bin/env bash
# ==============================================================================
# Study Hub — Automated Daily PostgreSQL Backup Script (7-day retention)
# Recommended cron (02:00 WIB / 19:00 UTC daily):
#   0 19 * * * /home/azureuser/studyhub-app/scripts/backup.sh >> /home/azureuser/studyhub-app/backups/backup.log 2>&1
# ==============================================================================
set -euo pipefail

APP_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
BACKUP_DIR="${APP_DIR}/backups"
ENV_FILE="${APP_DIR}/.env"
RETENTION_DAYS=7

mkdir -p "${BACKUP_DIR}"

if [[ -f "${ENV_FILE}" ]]; then
  set -a
  # shellcheck disable=SC1090
  source "${ENV_FILE}"
  set +a
fi

DB_USER="${DB_USER:-studyhub}"
DB_NAME="${DB_NAME:-studyhub_db}"
TIMESTAMP="$(date -u +%Y%m%d-%H%M%S)"
OUT_FILE="${BACKUP_DIR}/studyhub-${TIMESTAMP}.sql.gz"

echo "[$(date -u +%FT%TZ)] Starting PostgreSQL backup for ${DB_NAME}..."
docker exec studyhub-postgres pg_dump -U "${DB_USER}" -d "${DB_NAME}" --clean --if-exists | gzip -9 > "${OUT_FILE}"

if [[ ! -s "${OUT_FILE}" ]]; then
  echo "[$(date -u +%FT%TZ)] ERROR: Backup file is empty!" >&2
  rm -f "${OUT_FILE}"
  exit 1
fi

SIZE="$(du -h "${OUT_FILE}" | awk '{print $1}')"
echo "[$(date -u +%FT%TZ)] Backup created: ${OUT_FILE} (${SIZE})"

# Rotate backups older than RETENTION_DAYS
find "${BACKUP_DIR}" -type f -name "studyhub-*.sql.gz" -mtime +"${RETENTION_DAYS}" -delete
echo "[$(date -u +%FT%TZ)] Cleanup complete (retention: ${RETENTION_DAYS} days)."
