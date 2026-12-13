#!/usr/bin/env bash
set -euo pipefail

if [ "$#" -lt 1 ]; then
  echo "Usage: $0 <path-to-backup.sql.gz|path-to-backup.sql>" >&2
  exit 1
fi

BACKUP_FILE="$1"
if [ ! -f "${BACKUP_FILE}" ] || [ ! -s "${BACKUP_FILE}" ]; then
  echo "Backup file missing or empty: ${BACKUP_FILE}" >&2
  exit 1
fi

CONTAINER_NAME="${MYSQL_CONTAINER:-codeanywhere-mysql-prod}"
DB_NAME="${MYSQL_DATABASE:-codeanywhere}"
ADMIN_USER="${MYSQL_ADMIN_USER:-root}"
ADMIN_PASS="${MYSQL_ROOT_PASSWORD:?Set MYSQL_ROOT_PASSWORD before running restore-db.sh}"

if [[ "${BACKUP_FILE}" == *.gz ]]; then
  gzip -t "${BACKUP_FILE}"
  gzip -dc "${BACKUP_FILE}" | docker exec -i -e MYSQL_PWD="${ADMIN_PASS}" "${CONTAINER_NAME}" \
    mysql -u "${ADMIN_USER}" --default-character-set=utf8mb4 "${DB_NAME}"
else
  docker exec -i -e MYSQL_PWD="${ADMIN_PASS}" "${CONTAINER_NAME}" \
    mysql -u "${ADMIN_USER}" --default-character-set=utf8mb4 "${DB_NAME}" < "${BACKUP_FILE}"
fi

TABLE_COUNT="$(docker exec -e MYSQL_PWD="${ADMIN_PASS}" "${CONTAINER_NAME}" \
  mysql -N -B -u "${ADMIN_USER}" "${DB_NAME}" \
  -e "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='${DB_NAME}' AND table_name IN ('users','projects','project_files');")"
if [ "${TABLE_COUNT}" != "3" ]; then
  echo "Restore verification failed: expected 3 core tables, found ${TABLE_COUNT}." >&2
  exit 1
fi

echo "Restore completed and verified (${TABLE_COUNT} core tables) from ${BACKUP_FILE} into ${DB_NAME}"
