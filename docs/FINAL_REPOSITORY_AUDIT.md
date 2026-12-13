# CodeAnywhere — Final Repository, MySQL 8.4 & Security Audit Report

**Audit Date:** 2026-12-13  
**Repository:** `https://github.com/Sahil3536s/ai-code-editor`  
**Scope:** End-to-end evidence-based verification of backend Java source code, Spring Boot profiles, MySQL 8.4 LTS migration, Flyway schema & data migration scripts, backup/recovery scripts, security boundaries, all 10 Docker language runtimes, Gemini AI endpoints, React frontend E2E, and documentation consistency.

---

## 1. Executive Summary

An independent source, runtime, database, and browser audit of **CodeAnywhere** verified that the active persistence layer has been migrated to **MySQL 8.4 LTS** with `BINARY(16)` UUID keys, `LONGTEXT` file storage, UTC `DATETIME(6)` timestamps, and case-sensitive `utf8mb4_0900_as_cs` file paths while preserving all existing API contracts, React/Monaco IDE workflows, Docker container isolation, and live server-side Google Gemini AI functionality (`gemini-3.5-flash-lite`).

During the audit, **six concrete issues** (1 High/Operational Git sync gap, 3 Medium script/schema robustness issues, 3 Low config/doc/test mismatches) were identified directly from source inspection and live drills, fixed safely where scoped (`application-mysql.yml`, `scripts/migrate-postgres-to-mysql.py`, `scripts/backup-db.sh`, `scripts/restore-db.sh`, `README.md`, `docs/PROJECT_INTERVIEW_PREPARATION.md`), and re-verified after final edits.

---

## 2. Audit Findings Matrix (By Severity)

| Severity | Component & Exact Location | Finding & Impact | Resolution / Status |
|---|---|---|---|
| **High (Operational)** | Git remote `origin/main` (`6a83780`) vs local workspace | GitHub `origin/main` still points to the pre-migration PostgreSQL commit (`6a83780`), while all MySQL 8.4 LTS code, migrations, scripts, and docs live cleanly in the local working tree awaiting commit/push. | **Documented (Open for User Push)** — Left unpushed per safety rules until explicitly pushed by user. |
| **High (Architecture / Residual Risk)** | `docker-compose.prod.yml` (`execution-worker` -> `/var/run/docker.sock`) | Single-host deployment mounts the host Docker daemon socket inside `codeanywhere-worker-prod`. Although separated from `backend` (`Mounts=[]`) on internal `execution-net` with non-root hardened sibling containers, a kernel/runc container escape on that host remains possible. | **Accepted Residual Risk** — Suitable for demos and restricted trusted-tester deployment ONLY; dedicated Worker VM with rootless Docker / gVisor / Firecracker required before public multi-tenant launch. |
| **Medium** | `scripts/migrate-postgres-to-mysql.py` (`sql_uuid`, `main()`, dead `verify_mysql` + unused `NamedTemporaryFile`) | Missing strict UUID syntax validation in `sql_uuid()`, dead helper `verify_mysql` with stale comment, unnecessary temp file creation, and initial edit regression caught during test execution (`NameError`). | **Fixed & Verified** — Added `uuid.UUID()` validation, normalized timestamp checks, removed dead code/temp file, and verified empty DB, multi-user/Unicode/`>64 KB`/case-sensitive migration, retry idempotency, and mid-transaction rollback. |
| **Medium** | `scripts/backup-db.sh` & `scripts/restore-db.sh` | `backup-db.sh` wrote directly to `${BACKUP_FILE}` without atomic `.tmp` + `gzip -t` validation (leaving corrupt artifacts if `mysqldump` failed); `restore-db.sh` skipped archive existence/`gzip -t` checks and post-restore table verification. | **Fixed & Verified** — Added atomic temp staging + `trap` cleanup + `gzip -t` size validation in `backup-db.sh`, and archive checks + post-restore 3-table check (`users`, `projects`, `project_files`) in `restore-db.sh` (confirmed `CorruptRestoreExit=1`). |
| **Medium** | `backend/src/main/resources/db/migration/mysql/V1__init_schema.sql` (`project_files.file_path`) | Case sensitivity for simultaneous `src/Main.java` and `src/main.java` depends on `mysql:8.4` server flag `--collation-server=utf8mb4_0900_as_cs` (`docker-compose*.yml`, `MySqlTestcontainersIntegrationTest.java`) rather than an inline column `COLLATE` clause (omitted intentionally so H2 `MODE=MySQL` test migrations stay compatible). | **Documented Constraint** — Verified on `mysql:8.4` (`utf8mb4_0900_as_cs`); external managed MySQL servers MUST configure `utf8mb4_0900_as_cs` at server/schema creation time. |
| **Low** | `backend/src/main/resources/application-mysql.yml` (line 11) | Permitted `${JPA_DDL_AUTO:validate}` override when `mysql` profile is active, whereas `application.yml` strictly locks `ddl-auto: validate`. | **Fixed & Verified** — Hardened to `ddl-auto: validate` directly. |
| **Low** | `README.md` (line 161) & `docs/PROJECT_INTERVIEW_PREPARATION.md` (line 917) | Stale documentation references to PostgreSQL port `5432` instead of MySQL port `3306`. | **Fixed & Verified** — Updated both references to `3306`. |
| **Low / Info** | `backend/src/main/java/com/codeanywhere/config/RateLimitFilter.java` (`ensureCapacity`) | Unsynchronized `buckets.size() < maxBuckets` check allows tiny transient overshoot by concurrent threads before eviction trims back under cap (`10000`). | **Accepted Low Risk** — `RateBucket` deque updates remain `synchronized (bucket)`. |
| **Informational** | `backend/src/main/java/com/codeanywhere/dto/AiResponse.java` vs `ApiError.java` | Error responses from `/api/ai/*` (`AiResponse.fail`) return `{ success: false, error }` whereas REST/execution errors include `errorType`/`status`; `src/App.jsx` already handles `data.error` uniformly. | **Observed Behavior Preserved** — API contract unchanged. |

---

## 3. MySQL 8.4 Implementation & Flyway Verification

- **Engine & Driver:** `mysql:8.4` (`8.4.13` verified live), `com.mysql:mysql-connector-j`, `org.flywaydb:flyway-mysql`.
- **UUID Compatibility (`User`, `Project`, `ProjectFile`):** All IDs use `@GeneratedValue(strategy = GenerationType.UUID)` + `@JdbcTypeCode(SqlTypes.BINARY)` + `@Column(columnDefinition = "BINARY(16)", nullable = false, updatable = false)`, validated cleanly under `spring.jpa.hibernate.ddl-auto: validate` on both H2 (`MODE=MySQL`) and real `mysql:8.4`, and verified across a full `backend` container restart (`GET /api/projects/{id}` returned HTTP `200` with 2 files).
- **Schema & Constraints ([mysql/V1__init_schema.sql](../backend/src/main/resources/db/migration/mysql/V1__init_schema.sql)):**
  - `users`, `projects`, `project_files` use `BINARY(16)` PKs/FKs, `DATETIME(6)` UTC timestamps (`hibernate.jdbc.time_zone: UTC`, JDBC `serverTimezone=UTC`), `ON DELETE CASCADE`, `LONGTEXT` on `project_files.content`, explicit FK indexes (`idx_projects_owner_id`, `idx_project_files_project_id`), and unique `(project_id, file_path)` (`uq_project_file_path`).
  - Simultaneous `src/Main.java` and `src/main.java` storage verified in both `MySqlTestcontainersIntegrationTest` and live prod REST API.
- **Flyway Isolation & Least Privilege:**
  - Active MySQL migration location: `classpath:db/migration/mysql`. Historical PostgreSQL DDL ([V1__init_schema.sql](../backend/src/main/resources/db/migration/V1__init_schema.sql)) and historical volumes (`ai-code-editor_postgres_data`, `ai-code-editor_postgres_prod_data`) remain preserved untouched.
  - `flyway_schema_history` verified live on `codeanywhere-mysql-prod`: `installed_rank=1 | version=1 | description=init schema | success=1`.
  - `SHOW GRANTS FOR CURRENT_USER()` on prod backend DB account confirmed least-privilege `ALL PRIVILEGES ON codeanywhere.*` only (no global superuser grants), with `MYSQL_ROOT_PASSWORD` separate for maintenance/backups.

---

## 4. Modified / Created / Deleted Files

- **Created:**
  - `backend/src/main/resources/db/migration/mysql/V1__init_schema.sql`
  - `backend/src/main/resources/application-mysql.yml`
  - `backend/src/test/java/com/codeanywhere/repository/MySqlTestcontainersIntegrationTest.java`
  - `scripts/migrate-postgres-to-mysql.py`
  - `docs/POSTGRES_TO_MYSQL_MIGRATION.md`
  - `docs/FINAL_REPOSITORY_AUDIT.md`
  - `docs/FINAL_INTERVIEW_READINESS_REPORT.md`
- **Modified:**
  - `backend/pom.xml`
  - `backend/src/main/java/com/codeanywhere/entity/User.java`, `Project.java`, `ProjectFile.java`
  - `backend/src/main/resources/application.yml`, `backend/src/test/resources/application.yml`
  - `backend/src/test/java/com/codeanywhere/controller/ProdProfileSecurityTest.java`
  - `docker-compose.yml`, `docker-compose.prod.yml`
  - `.env.prod.example`, `backend/.env.example`
  - `scripts/backup-db.sh`, `scripts/restore-db.sh`
  - `README.md`, `docs/FINAL_ARCHITECTURE_REVIEW.md`, `docs/FINAL_ACCEPTANCE_REPORT.md`, `docs/SECURITY_AND_LIMITATIONS.md`, `docs/DATABASE_RECOVERY_TEST.md`, `docs/CLOUD_DEPLOYMENT_UBUNTU_24.04.md`, `docs/PROJECT_DEMO_SCRIPT.md`, `docs/PROJECT_INTERVIEW_PREPARATION.md`
- **Deleted:**
  - `backend/src/main/resources/application-postgres.yml`
  - `backend/src/test/java/com/codeanywhere/repository/PostgresTestcontainersIntegrationTest.java`

---

## 5. Executed Test & Verification Ledger

| Check / Suite | Command / Method | Exact Result |
|---|---|---|
| **Backend Automated Suite** | `mvn clean test` (H2 `MODE=MySQL` + Mockito + MockMvc + live `mysql:8.4` Testcontainers) | **PASS** — `66` run, `0` failures, `0` errors, `0` skipped (`01:05 min`) |
| **PG -> MySQL Edge-Case Migration** | Disposable `postgres:16-alpine` -> `mysql:8.4` (`scripts/migrate-postgres-to-mysql.py`) | **PASS** — Empty DB (`0/0/0`), rich dataset (`users=2, projects=3, project_files=4`, `75,000`-char `LONGTEXT`, `src/Main.java`+`src/main.java`, Unicode/quotes/backslashes), idempotent retry (`2/3/4`), invalid UUID rejection (`ValueError`), mid-TX FK failure rollback (`2/3/4` preserved) |
| **MySQL Backup & Recovery Drill** | `scripts/backup-db.sh` + wipe + `scripts/restore-db.sh` + corrupt `.sql.gz` negative test | **PASS** — `2,164`-byte validated `.sql.gz`, wipe `0/0/0`, restored `2/3/4`, corrupt file exited `1` cleanly |
| **Live 10-Language Docker Execution** | Prod Compose API (`http://127.0.0.1:8080/api/execute` with custom `stdin`) | **PASS** — Python (`665ms`), JS (`669ms`), TS (`1136ms`), Java (`2631ms`), C (`703ms`), C++ (`1055ms`), Go (`1232ms`), Rust (`1989ms`), Ruby (`725ms`), PHP (`664ms`) all returned `HTTP 200`, `engine=docker`, exact stdin-derived output |
| **Failure Modes, Burst & Worker Recovery** | Live API + `docker stop/start codeanywhere-worker-prod` | **PASS** — Java `COMPILATION_ERROR`, Python `RUNTIME_ERROR`, infinite loop `TIMEOUT`, 200MB `OOM` (`exit=137`), sandbox isolation (`uid=65534`, zero app secrets, `mysql_blocked`, `ro_code`, `shadow_blocked`), `10/10` concurrent burst HTTP `200`, `0` remaining UUID containers/dirs, worker stop -> `503 dockerUnavailable=true`, restart -> `200 RECOVERED` |
| **Live Gemini AI (`gemini-3.5-flash-lite`)** | Prod Compose `/api/ai/{chat,explain,debug,optimize,generate-tests}` | **PASS** — `5/5` HTTP `200`, unauth rejected `401`, empty prompt rejected `400`, `0` `AIza` leaks in response/logs |
| **Frontend Lint, Unit & Bundle Build** | `npm run lint`, `npm test`, `npm run build` | **PASS** — ESLint `0` errors, Node tests `4/4` (`86.67 ms`), Vite build `2.10s`, `0` bundle secrets/dev URLs |
| **Browser E2E & Responsive Views** | Real browser (`http://127.0.0.1:8080/`) desktop (`1280x800`), tablet (`768x1024`), mobile (`375x812`) | **PASS** — Sign up (`201`), project & multi-file CRUD, `*` unsaved markers + save, `F5` session/file restore, Java+stdin (`2448ms`), Python (`567ms`), React preview (`Count: 1`, `0` `/api/execute` calls), Gemini `Explain`, responsive drawers, sign out (`0` console errors, `0` failed requests) |
| **Container & Network Audit** | `docker inspect` / `docker network inspect` on prod Compose | **PASS** — `backend-prod`: `appuser`, `readOnly=True`, `capDrop=['ALL']`, `mounts=0`; `worker-prod`: zero DB/JWT/Gemini env vars; `mysql-prod`: `{}` published ports; `db-net` & `execution-net`: `Internal=True` |
| **Infra Config Validation** | `docker compose config -q`, `docker compose -f docker-compose.prod.yml --profile https config -q`, `caddy validate` | **PASS** — Exit `0`, `Valid configuration` |

---

## 6. Feature Verification Status Boundary

- **Implemented & Verified:** User auth (`BCrypt-12` + HS256 JWT), owner-scoped project/multi-file CRUD on MySQL 8.4 + Flyway, 10 sandboxed Docker languages + React browser preview, bounded queue/rate limiter, isolated internal worker RPC (`X-Worker-Token`), live Google Gemini AI (`gemini-3.5-flash-lite`), `mysqldump --hex-blob` backups, PG->MySQL migration utility, and responsive desktop/tablet/mobile IDE.
- **Implemented / Conditionally Verified:** Piston fallback (`PistonExecutionService`) verified via `PistonExecutionServiceTest` (`5/5`) and `ExecutionServiceTest` (`6/6`), whereas unauthenticated public `emkc.org` rejects with `HTTP 401` (requires self-hosted Piston URL or `PISTON_API_KEY`). Caddy HTTPS (`Caddyfile`) syntax-validated and local `localhost` redirect/HSTS tested earlier; **public Let's Encrypt ACME issuance** on a real domain + **remote Ubuntu 24.04 VPS deployment** remain **NOT TESTED** until cloud infrastructure is provisioned.
- **Planned / Not Implemented:** Separate dedicated Execution Worker VM with rootless Docker / gVisor / Firecracker, Redis-backed distributed rate limiting, refresh/revocation token store, CI/CD GitHub Actions pipeline, multi-file compilation linking multiple `.java`/`.cpp` files together in Docker.

---

## 7. Prioritized 30-Day Action Plan

1. **Days 1–3 (Immediate):** Review local changes (`git status`), commit cleanly without `.env` files, and push the MySQL 8.4 migration to GitHub `origin/main`; add a GitHub Actions workflow running `mvn test`, `npm run lint`, `npm test`, and `npm run build` on pull requests.
2. **Days 4–10 (Cloud & HTTPS Verification):** Provision a modest Ubuntu 24.04 VPS + domain DNS, deploy `docker-compose.prod.yml --profile https` restricted to tester IPs via `ufw`, verify live Let's Encrypt certificate issuance, and enable automated off-host daily `backup-db.sh` + MySQL binlog archiving.
3. **Days 11–20 (Execution Isolation Upgrade):** Provision a second isolated Worker VM running **gVisor (`runsc`)** or **rootless Docker** over private VPC (`EXECUTION_WORKER_URL`), removing `/var/run/docker.sock` from the same host as MySQL before considering public signups.
4. **Days 21–30 (Multi-File Compilation & Distributed Hardening):** Add workspace-wide compilation (compiling multiple project files together inside `/code`) and move `RateLimitFilter` counters to Redis + `HttpOnly` cookie JWT transport if scaling horizontally.
