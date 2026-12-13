# CodeAnywhere — PostgreSQL 16 to MySQL 8.4 LTS Migration Guide

This guide documents how existing CodeAnywhere PostgreSQL 16 data is safely migrated to **MySQL 8.4 LTS** while preserving user accounts (`BCrypt` hashes), projects, files (including multi-line code, special characters, case-sensitive paths, and >64 KB content), UTC timestamps, UUID keys, and foreign-key relationships—without altering or deleting original PostgreSQL backups or Docker volumes.

---

## Schema & Data Type Mapping

| PostgreSQL 16 (`db/migration/V1__init_schema.sql`) | MySQL 8.4 LTS (`db/migration/mysql/V1__init_schema.sql`) | Migration Transformation Notes |
|---|---|---|
| `UUID PRIMARY KEY` | `BINARY(16) NOT NULL PRIMARY KEY` | Canonical UUID text converted cleanly via `UNHEX(REPLACE(id, '-', ''))`; Hibernate maps `@JdbcTypeCode(SqlTypes.BINARY)` directly to `BINARY(16)` |
| `VARCHAR(50/120/255)` | `VARCHAR(50/120/255)` | Exact UTF-8 (`utf8mb4`) preservation |
| `VARCHAR(500)` (`file_path`, case-sensitive) | `VARCHAR(500)` (`utf8mb4_0900_as_cs` via `V2` + Compose server flag) | Enforced explicitly on `project_files.file_path` by `V2__enforce_case_sensitive_file_paths.sql` so `src/Main.java` and `src/main.java` stay distinct even on default-collation MySQL 8.4 servers |
| `TEXT` (`project_files.content`) | `LONGTEXT NOT NULL` | Required because MySQL `TEXT` caps at `64 KB`, whereas CodeAnywhere allows `200 KB` (`204,800` bytes) files |
| `TIMESTAMP WITH TIME ZONE` | `DATETIME(6) NOT NULL` | Normalized via `AT TIME ZONE 'UTC'` during export + `hibernate.jdbc.time_zone: UTC` & `serverTimezone=UTC` |

Historical Flyway migration [db/migration/V1__init_schema.sql](../backend/src/main/resources/db/migration/V1__init_schema.sql) remains preserved untouched for existing PostgreSQL deployments, while active MySQL deployments execute [db/migration/mysql/V1__init_schema.sql](../backend/src/main/resources/db/migration/mysql/V1__init_schema.sql).

---

## 10-Step Production Data Migration Procedure

1. **Take a Full PostgreSQL Backup (`pg_dump`):**
   ```bash
   mkdir -p backups
   docker exec codeanywhere-postgres-prod pg_dump -U codeanywhere -Fc codeanywhere > backups/pg_pre_migration.dump
   ```
2. **Initialize Target MySQL 8.4 Container (Isolated Named Volume `mysql_prod_data`):**
   Configure `MYSQL_DATABASE`, least-privilege `MYSQL_USER` / `MYSQL_PASSWORD`, and separate `MYSQL_ROOT_PASSWORD` in `.env`, then launch the MySQL stack (`docker-compose.prod.yml`).
3. **Create Target Schema via Flyway:**
   Spring Boot automatically applies `classpath:db/migration/mysql/V1__init_schema.sql` cleanly at startup and validates `flyway_schema_history` (`version=1, success=1`).
4. **Export PostgreSQL Rows Safely (`row_to_json` / `AT TIME ZONE 'UTC'`):**
   [scripts/migrate-postgres-to-mysql.py](../scripts/migrate-postgres-to-mysql.py) exports `users`, `projects`, and `project_files` via `psql` as UTF-8 JSON lines with exact microsecond UTC timestamps (`YYYY-MM-DD HH24:MI:SS.US`), avoiding CSV delimiter/newline issues in source code.
5. **Transform UUIDs, Text Payloads & Timestamps:**
   Each UUID converts via `UNHEX(REPLACE('<uuid>', '-', ''))` and arbitrary multi-line UTF-8 source files convert via `CONVERT(UNHEX('<hex>') USING utf8mb4)`, guaranteeing exact preservation of quotes, backslashes, CRLF/LF newlines, and emojis.
6. **Atomic Transaction Import into MySQL 8.4:**
   Imports rows inside `START TRANSACTION; ... COMMIT;` using `ON DUPLICATE KEY UPDATE` idempotency against `codeanywhere-mysql-prod` using maintenance credentials (`MYSQL_ROOT_PASSWORD` via `-e MYSQL_PWD`).
7. **Verify Exact Row Counts:**
   Automatically asserts `users`, `projects`, and `project_files` counts in MySQL match or cover all exported PostgreSQL rows.
8. **Verify Foreign-Key & Referential Integrity:**
   Executes `LEFT JOIN` orphan checks on `projects.owner_id -> users(id)` and `project_files.project_id -> projects(id)` asserting `orphan_projects = 0` and `orphan_files = 0`.
9. **Application-Level API Verification:**
   Log in with migrated user credentials (`POST /api/auth/login` against preserved `$2a$12$` BCrypt hashes), fetch migrated projects/files (`GET /api/projects/{id}`), and test cross-user isolation (`403 Forbidden`).
10. **Rollback Procedure (If Anything Fails):**
    Because the original PostgreSQL Docker volume (`postgres_prod_data` / `postgres_data`) and `backups/pg_pre_migration.dump` are never overwritten or deleted, roll back by stopping the MySQL backend deployment and restoring/repointing the previous PostgreSQL backup (`pg_restore`) on the prior release tag.

---

## Live Drill Verification Record (2026-12-13)

Executed live between disposable PostgreSQL 16 (`pg-mig-source`) and running `codeanywhere-mysql-prod` (`mysql:8.4`):
- **Pre-migration PostgreSQL backup (`pg_dump -Fc`):** `6,836` bytes created without altering original volumes (`ai-code-editor_postgres_data`, `ai-code-editor_postgres_prod_data` preserved untouched).
- **Script execution (`python scripts/migrate-postgres-to-mysql.py`):**
  - `Exported from PostgreSQL: users=1, projects=1, project_files=2` (including `src/Main.java` with single/double quotes, backslashes, newlines, UTF-8 emoji `🚀` + simultaneous lowercase `src/main.java`)
  - `Verified in MySQL: users=1, projects=1, project_files=2, orphan_projects=0, orphan_files=0`
- **Live Spring Boot verification against `codeanywhere-backend-prod` (`:8080`):**
  - Migrated user `pg_migrated@example.com` logged in cleanly (`POST /api/auth/login` -> `HTTP 200`, valid JWT)
  - Retrieved migrated project (`GET /api/projects/{id}` -> `HTTP 200`, `name=MigratedProj`, `fileCount=2`, UTF-8 content preserved intact)
  - Secondary user `mysql_bob` rejected with `403 FORBIDDEN` on `GET` and `DELETE` against the migrated project.
