#!/usr/bin/env bash
set -euo pipefail

CONTAINER_NAME="${MYSQL_CONTAINER:-codeanywhere-mysql-prod}"
DB_NAME="${MYSQL_DATABASE:-codeanywhere}"
ADMIN_USER="${MYSQL_ADMIN_USER:-root}"
ADMIN_PASS="${MYSQL_ROOT_PASSWORD:?Set MYSQL_ROOT_PASSWORD before running backup-db.sh}"
BACKUP_DIR="${BACKUP_DIR:-./backups}"
TIMESTAMP="$(date +%Y%m%d_%H%M%S)"
BACKUP_FILE="${BACKUP_DIR}/codeanywhere_${TIMESTAMP}.sql.gz"

mkdir -p "${BACKUP_DIR}"
TMP_FILE="${BACKUP_FILE}.tmp"
trap 'rm -f "${TMP_FILE}"' EXIT

docker exec -e MYSQL_PWD="${ADMIN_PASS}" "${CONTAINER_NAME}" \
  mysqldump -u "${ADMIN_USER}" \
  --single-transaction \
  --add-drop-table \
  --routines \
  --triggers \
  --events \
  --no-tablespaces \
  --hex-blob \
  --default-character-set=utf8mb4 \
  "${DB_NAME}" | gzip -c > "${TMP_FILE}"

gzip -t "${TMP_FILE}"
SIZE_BYTES="$(wc -c < "${TMP_FILE}")"
if [ "${SIZE_BYTES}" -le 20 ]; then
  echo "Backup validation failed: generated archive is empty or invalid (${SIZE_BYTES} bytes)." >&2
  exit 1
fi

mv "${TMP_FILE}" "${BACKUP_FILE}"
trap - EXIT
chmod 600 "${BACKUP_FILE}" || true
echo "Backup written and validated: ${BACKUP_FILE} (${SIZE_BYTES} bytes)"
