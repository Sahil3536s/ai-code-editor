#!/usr/bin/env bash
set -euo pipefail

CONTAINER_NAME="${POSTGRES_CONTAINER:-codeanywhere-postgres-prod}"
DB_USER="${POSTGRES_USER:-codeanywhere}"
DB_NAME="${POSTGRES_DB:-codeanywhere}"
BACKUP_DIR="${BACKUP_DIR:-./backups}"
TIMESTAMP="$(date +%Y%m%d_%H%M%S)"
BACKUP_FILE="${BACKUP_DIR}/codeanywhere_${TIMESTAMP}.dump"

mkdir -p "${BACKUP_DIR}"
docker exec "${CONTAINER_NAME}" pg_dump -U "${DB_USER}" -Fc "${DB_NAME}" > "${BACKUP_FILE}"
echo "Backup written to ${BACKUP_FILE} ($(wc -c < "${BACKUP_FILE}") bytes)"
