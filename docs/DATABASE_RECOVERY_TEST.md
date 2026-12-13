# CodeAnywhere — Database & Recovery Acceptance Test Report

Executed on **2026-12-13** against a dedicated disposable PostgreSQL 16 container (`codeanywhere-pg-accept-test` on `127.0.0.1:5433`) so existing production staging volumes (`ai-code-editor_postgres_prod_data`) remained untouched. Also cross-verified with Testcontainers (`PostgresTestcontainersIntegrationTest`) against `postgres:16-alpine`.

---

## 1. Fresh Migration, Constraints & Persistence Checks

- **Schema Initialization (`Flyway` `V1__init_schema.sql`):**
  ```sql
  SELECT installed_rank, version, description, success FROM flyway_schema_history;
  ```
  - Result: `1 | 1 | init schema | t`
  - Relations verified (`\dt`): `users`, `projects`, `project_files`, `flyway_schema_history`.
- **Data Integrity & Relational Verification:**
  - `users.password_hash`: verified `$2a$12$` BCrypt hash prefix stored via `psql`.
  - Duplicate email registration rejected (`HTTP 409 CONFLICT`).
  - Unique `(project_id, file_path)` enforced (`HTTP 409 CONFLICT` on duplicate `empty.txt`).
  - Path traversal (`../bad.txt`) and oversized content (`210,000` bytes > `204,800` limit) rejected (`HTTP 400`).
  - Foreign key cascades (`projects.owner_id -> users(id) ON DELETE CASCADE`, `project_files.project_id -> projects(id) ON DELETE CASCADE`) verified via `FlywayJpaRepositoryTest` and `PostgresTestcontainersIntegrationTest`.

---

## 2. Disposable Backup & Recovery Drill

### Commands Executed
```powershell
# 1. Backup running disposable DB with custom pg_dump format (matching scripts/backup-db.sh)
cmd /c "docker exec codeanywhere-pg-accept-test pg_dump -U codeanywhere -Fc codeanywhere > backups/accept_test.dump"

# 2. Simulate accidental data deletion via authenticated API
DELETE /api/projects/<projectId>   # HTTP 204; GET /api/projects returned 0 projects

# 3. Restore archive (matching scripts/restore-db.sh)
cmd /c "docker exec -i codeanywhere-pg-accept-test pg_restore -U codeanywhere -d codeanywhere --clean --if-exists --no-owner --no-privileges < backups/accept_test.dump"

# 4. Verify restored project and files via API
GET /api/projects/<projectId>
```

### Observed Output (Live Verification)
```text
DB_RECOVERY|dumpBytes=8634|afterDelCount=0|restoredStatus=200|restoredName=AliceProj|files=1
```

---

## 3. Existing Staging Volume Preservation Check
After stopping the disposable `codeanywhere-pg-accept-test` container (`docker rm -f codeanywhere-pg-accept-test`), `docker volume ls` confirmed `ai-code-editor_postgres_prod_data`, `ai-code-editor_caddy_data`, and `ai-code-editor_caddy_config` remained intact without modification.

---

## 4. Recovery Limitations
- `pg_dump` / `pg_restore` provides logical point-in-time snapshots (transactions committed between scheduled dumps would require WAL archiving / PITR for zero-RPO recovery).
- Automated cron scheduling (`scripts/backup-db.sh`) and off-host encrypted storage remain to be configured on the target Ubuntu 24.04 VPS.
