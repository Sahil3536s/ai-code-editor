# CodeAnywhere — MySQL 8.4 LTS Database & Recovery Acceptance Test Report

Executed on **2026-12-13** against **MySQL 8.4 LTS** (`codeanywhere-mysql-prod` in isolated Compose verification stack `mysql-accept-verify`, and automated **Testcontainers `mysql:8.4`** suite `MySqlTestcontainersIntegrationTest`) while keeping all prior PostgreSQL volumes (`ai-code-editor_postgres_data`, `ai-code-editor_postgres_prod_data`) untouched.

*(For migrating historical PostgreSQL 16 data into MySQL 8.4 LTS, see [docs/POSTGRES_TO_MYSQL_MIGRATION.md](./POSTGRES_TO_MYSQL_MIGRATION.md).)*

---

## 1. Fresh Migration, Schema Constraints & Least-Privilege Verification

- **MySQL Server Version:** `8.4.13` (`utf8mb4` + `utf8mb4_0900_as_cs`)
- **Flyway Schema Initialization (`db/migration/mysql/V1__init_schema.sql`):**
  ```sql
  SELECT installed_rank, version, description, success FROM flyway_schema_history;
  ```
  - Result: `1 | 1 | init schema | 1`
  - Tables verified (`SHOW TABLES`): `users`, `projects`, `project_files`, `flyway_schema_history`.
- **Least-Privilege Account Verification (`SHOW GRANTS FOR 'codeanywhere'@'%'`):**
  - `GRANT USAGE ON *.* TO 'codeanywhere'@'%'`
  - `GRANT ALL PRIVILEGES ON 'codeanywhere'.* TO 'codeanywhere'@'%'`
  - Application traffic uses `MYSQL_USER` (`codeanywhere`), while maintenance/dumps use separate `root` (`MYSQL_ROOT_PASSWORD`).
- **MySQL 8.4 Compatibility & Constraint Checks (`MySqlTestcontainersIntegrationTest` + Live Prod API):**
  - `BINARY(16)` UUID keys + `@JdbcTypeCode(SqlTypes.BINARY)` pass `hibernate.ddl-auto: validate` cleanly on both H2 (`MODE=MySQL`) and `mysql:8.4`.
  - `LONGTEXT` `project_files.content` verified with `>120,000`-character payload (`MySqlTestcontainersIntegrationTest`) and `>70,000`-character payload (`codeanywhere-mysql-prod`).
  - Case-sensitive paths verified (`src/Main.java` and `src/main.java` coexist; exact duplicate `src/Main.java` triggers `DataIntegrityViolationException` / `HTTP 409 CONFLICT`).
  - Case-insensitive account lookups (`findByEmailIgnoreCase`) + BCrypt `$2a$12$` hash storage verified.
  - Transaction rollback (`TestTransaction`) and 4-thread concurrent DB access verified cleanly (`MySqlTestcontainersIntegrationTest`).

---

## 2. Live MySQL `mysqldump --hex-blob` Backup & Recovery Drill

Note: Initial backup testing caught raw binary UUID corruption (`ERROR 1062` / `0xEFBFBD`) when dumping `BINARY(16)` primary keys without `--hex-blob`. Adding **`--hex-blob`** to [scripts/backup-db.sh](../scripts/backup-db.sh) produces ASCII hex literals (`0x...`) safe across pipes and platforms.

### Commands Executed (Matching `scripts/backup-db.sh` & `scripts/restore-db.sh`)
```bash
# 1. Create compressed hot backup (no InnoDB table locks, --hex-blob for BINARY(16) UUIDs)
MYSQL_ROOT_PASSWORD=<secret> ./scripts/backup-db.sh

# 2. Simulate accidental deletion via authenticated API
DELETE /api/projects/<projectId>   # HTTP 204; GET /api/projects returned 0 projects

# 3. Restore backup cleanly into running MySQL 8.4 instance
MYSQL_ROOT_PASSWORD=<secret> ./scripts/restore-db.sh ./backups/codeanywhere_YYYYMMDD_HHMMSS.sql.gz

# 4. Restart backend container & re-verify persistence
docker compose -f docker-compose.prod.yml restart backend
GET /api/projects/<projectId>
```

### Observed Output (Live Verification)
- Compressed `mysqldump --hex-blob` archive size: `2,363` bytes (`contains 0x=True` verified)
- `After API DELETE: status=204 listCount=0`
- `After Restore GET: HTTP=200 name=BackupVerifyProj files=2`
- `After Backend Restart GET: HTTP=200 name=BackupVerifyProj files=2`

---

## 3. PostgreSQL Volume Preservation Check
`docker volume ls` confirmed historical PostgreSQL volumes `ai-code-editor_postgres_data` and `ai-code-editor_postgres_prod_data` remained intact and unmodified throughout migration and verification.

---

## 4. Recovery Limitations
- `mysqldump --single-transaction` provides point-in-time consistent logical snapshots; near-zero-RPO recovery between scheduled backups requires enabling MySQL binary log archiving / PITR and copying dumps off-host.
