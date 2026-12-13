#!/usr/bin/env bash
set -euo pipefail

if [ "$#" -lt 1 ]; then
  echo "Usage: $0 <path-to-backup.dump>" >&2
  exit 1
fi

BACKUP_FILE="$1"
CONTAINER_NAME="${POSTGRES_CONTAINER:-codeanywhere-postgres-prod}"
DB_USER="${POSTGRES_USER:-codeanywhere}"
DB_NAME="${POSTGRES_DB:-codeanywhere}"

cat "${BACKUP_FILE}" | docker exec -i "${CONTAINER_NAME}" pg_restore \
  -U "${DB_USER}" -d "${DB_NAME}" --clean --if-exists --no-owner --no-privileges
echo "Restore completed from ${BACKUP_FILE}"
