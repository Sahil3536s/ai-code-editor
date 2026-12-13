# CodeAnywhere — AI-Powered Online Code Editor & Sandboxed Runner

**CodeAnywhere** is a full-stack cloud IDE and sandboxed multi-language code execution platform built with **React 19 + Vite + Monaco Editor** and a **Java 21 + Spring Boot 3** backend, featuring an isolated Docker execution worker boundary, optional Piston fallback, server-side Google Gemini AI assistance, JWT/BCrypt authentication, and **MySQL 8.4 LTS** persistence managed by Flyway.

---

## Project Overview

CodeAnywhere separates untrusted code compilation/execution from the core web API and MySQL database:
- Users write, organize, and save multi-file coding projects in a browser Monaco IDE (`React 19`).
- The Spring Boot API tier enforces authentication, owner-scoped authorization, sliding-window rate limits, request-size validation, and bounded execution queuing—without mounting the Docker socket.
- Code runs inside ephemeral `--network=none`, `--read-only`, unprivileged (`65534:65534`) language containers orchestrated by an internal-only `execution-worker` service (`X-Worker-Token`), while React/HTML UI snippets execute locally inside a browser `<iframe sandbox="allow-scripts">` preview.

---

## Key Features

- **Multi-File Monaco Workspace:** Language-aware syntax highlighting, light/dark themes, tab state preservation, unsaved-change indicators (`*`) + `beforeunload` protection, `Ctrl/Cmd+S` save, and `Ctrl/Cmd+Enter` run shortcuts.
- **10 Sandboxed Server-Side Runtimes:** Compiles/executes Python, JavaScript, TypeScript (type-checked via `deno check`), Java, C++, C, Go, Rust, Ruby, and PHP with live custom `stdin`, separate `stdout`/`stderr`, timeout kill (`10s`), memory enforcement (`128m`), and output truncation (`64 KB`).
- **Isolated React / HTML Live Preview:** Client-side Babel + React 18 preview in a `sandbox="allow-scripts"` iframe (opaque origin, zero backend execution calls) with automatic syntax error display and state reset on re-run.
- **JWT + BCrypt Authentication & Ownership Isolation:** Stateless HS256 JWTs (`jjwt 0.12.6`), BCrypt cost-12 password hashing, and strict owner checks across all project and file endpoints (`401` unauthenticated, `403` cross-user).
- **Server-Side Gemini AI Assistant:** Dedicated endpoints (`/api/ai/chat`, `explain`, `debug`, `optimize`, `generate-tests`) keeping `GEMINI_API_KEY` strictly on the backend with prompt/response size caps and clean `HTTP 503` degradation when unconfigured.
- **Production-Hardened Operations:** Flyway SQL migrations, HikariCP connection bounds, graceful shutdown, Nginx reverse proxy headers, optional Caddy automatic HTTPS + HSTS profile, and MySQL `mysqldump --hex-blob` backup/restore scripts.

---

## Technology Stack

- **Frontend:** React 19, Vite 7, Monaco Editor (`@monaco-editor/react`), Lucide Icons, ESLint 9
- **Backend API & Worker:** Java 21, Spring Boot 3.3.4, Spring Web, Spring Validation, Spring Security (`JWT` + `BCrypt`), Spring Data JPA, Spring Boot Actuator, Springdoc OpenAPI 3, Lombok, Maven
- **Database:** MySQL 8.4 LTS (`utf8mb4_0900_as_cs`), Flyway Core + `flyway-mysql`, HikariCP
- **Execution Sandbox:** Docker CLI (`ProcessBuilder` with strict argument arrays, no shell interpolation), optional Piston REST fallback (`RestClient`)
- **AI Integration:** Google Gemini API (`RestClient`)
- **Infrastructure & CI:** Docker Compose (dev & prod), Nginx `1.27-alpine`, Caddy `2.8-alpine` (`--profile https`), GitHub Actions ([.github/workflows/ci.yml](.github/workflows/ci.yml))
- **Testing:** JUnit 5, Mockito, Spring Boot Test (`MockMvc`), H2 (`MySQL` compatibility mode), Testcontainers MySQL 8.4, Node built-in test runner (`10` helper & component tests)

---

## Architecture Diagram

```mermaid
flowchart LR
    User["Browser (React 19 + Monaco Editor)"]
    User -->|"HTTPS :443 / HSTS"| Caddy["Caddy TLS Proxy (caddy:2.8-alpine)"]
    Caddy -->|"HTTP :80 (public-net)"| Nginx["Nginx Frontend (nginx:1.27-alpine)"]
    User -.->|"React/HTML Preview"| Iframe["Browser iframe (sandbox=allow-scripts)"]

    Nginx -->|"/api/* proxy"| API["Spring Boot API (prod profile, appuser, read_only, NO docker.sock)"]
    API -->|"JPA + Flyway (db-net internal)"| DB[("MySQL 8.4 LTS + mysql_prod_data")]
    API -->|"X-Worker-Token (execution-net internal)"| Worker["Execution Worker (worker profile, NO DB/JWT/Gemini secrets)"]
    API -.->|"HTTPS (only on DockerUnavailable)"| Piston["Self-Hosted Piston Fallback (Optional)"]
    API -.->|"HTTPS + x-goog-api-key"| Gemini["Google Gemini API (Optional)"]

    Worker -->|"Docker CLI (--network=none, --read-only, 65534:65534)"| Sandbox["Ephemeral Language Containers"]
```

---

## Supported Programming Languages

| Language | Key | Docker Image | Verified Version | Execution Strategy |
|---|---|---|---|---|
| Python | `python` | `python:3.11-slim` | `3.11.18` | `python -u /code/main.py` |
| JavaScript | `javascript` | `node:20-slim` | `20.20.2` | `node /code/main.js` |
| TypeScript | `typescript` | `denoland/deno:2.1.4` | `2.1.4 (TS 5.6.2)` | `NO_COLOR=1` `deno check --no-lock` -> `deno run --no-remote --allow-read=/code` |
| Java | `java` | `eclipse-temurin:21-jdk-alpine` | `21.0.13.1` | `javac` -> `java -cp /tmp/out Main` |
| C++ | `cpp` | `gcc:12` | `12.5.0` | `g++ -O2 -Wall -o /tmp/prog` -> `/tmp/prog` |
| C | `c` | `gcc:12` | `12.5.0` | `gcc -O2 -Wall -o /tmp/prog` -> `/tmp/prog` |
| Go | `go` | `golang:1.19-alpine` | `1.19.13` | `GOMAXPROCS=1 go build -p 1 -o /tmp/prog` -> `/tmp/prog` |
| Rust | `rust` | `rust:1.84-slim` | `1.84.1` | `rustc -o /tmp/prog` -> `/tmp/prog` |
| Ruby | `ruby` | `ruby:3.3-slim` | `3.3.14` | `ruby /code/main.rb` |
| PHP | `php` | `php:8.3-cli-alpine` | `8.3.37` | `php /code/main.php` |
| React / HTML | `react` | *(Browser sandbox only)* | `React 18.3.1` | `<iframe sandbox="allow-scripts">` (`WEB_LANGUAGE` rejected on `/api/execute`) |

---

## Screenshots

### Landing Page
![CodeAnywhere Landing Page](docs/screenshots/landing-page.png)

### Authenticated Multi-File IDE & Sandboxed Java Docker Execution (`Stdin` -> `Stdout`)
![CodeAnywhere Multi-File IDE and Docker Execution](docs/screenshots/ide-docker-execution.png)

### Client-Side React Live Preview (`sandbox="allow-scripts"`)
![CodeAnywhere React Live Preview](docs/screenshots/react-live-preview.png)

---

## Local Installation

### Prerequisites
- **Java 21** (JDK), **Maven 3.9+**
- **Node.js 20+** and **npm**
- **Docker Engine / Docker Desktop** (running daemon for container execution and Testcontainers)
- **MySQL 8.4 LTS** (or run MySQL 8.4 via Docker Compose)

### Run Locally (Without Full Compose)
1. Start MySQL 8.4 (`docker compose up -d mysql` with `MYSQL_PASSWORD`, `MYSQL_ROOT_PASSWORD`, `JWT_SECRET`, and `WORKER_AUTH_TOKEN` exported).
2. Start the execution worker profile:
   ```bash
   cd backend
   export SPRING_PROFILES_ACTIVE=worker
   export WORKER_AUTH_TOKEN="local-worker-token"
   mvn spring-boot:run
   ```
3. In another terminal, start the backend API:
   ```bash
   cd backend
   export SPRING_PROFILES_ACTIVE=dev
   export SPRING_DATASOURCE_PASSWORD="your_db_password"
   export JWT_SECRET="replace-with-at-least-32-character-random-secret"
   export EXECUTION_WORKER_URL="http://localhost:3002"
   export WORKER_AUTH_TOKEN="local-worker-token"
   mvn spring-boot:run
   ```
4. Start the React/Vite frontend:
   ```bash
   npm install
   npm run dev
   ```
Open `http://localhost:5173`.

---

## Environment Configuration

Copy [backend/.env.example](backend/.env.example) for development or [.env.prod.example](.env.prod.example) for production (never commit `.env`):

| Variable | Default (`application.yml`) | Purpose |
|---|---|---|
| `MYSQL_PASSWORD` / `MYSQL_ROOT_PASSWORD` | *(required in Compose)* | Least-privilege app DB password & separate admin maintenance password |
| `MYSQL_DATABASE` / `MYSQL_USER` | `codeanywhere` / `codeanywhere` | MySQL 8.4 schema & scoped application account |
| `JWT_SECRET` | *(required, `>= 32` chars)* | HS256 JWT signing secret |
| `WORKER_AUTH_TOKEN` | *(required for worker)* | Shared secret header `X-Worker-Token` |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:5173,http://127.0.0.1:5173` | Exact allowed browser origins |
| `TRUSTED_PROXIES` | *(empty in base yml; RFC1918 in prod Compose)* | Reverse-proxy IPs/CIDRs trusted for `X-Forwarded-For` |
| `REQUIRE_AUTH_FOR_EXECUTE` | `false` (`dev`) / `true` (`prod`) | Require JWT for `/api/execute` |
| `REQUIRE_AUTH_FOR_AI` | `false` (`dev`) / `true` (`prod`) | Require JWT for `/api/ai/**` |
| `SWAGGER_ENABLED` | `true` (`dev`) / `false` (`prod`) | Toggle Swagger UI & OpenAPI docs |
| `EXECUTION_WORKER_URL` | *(empty = local Docker)* | Internal worker base URL |
| `GEMINI_API_KEY` | *(empty — returns `HTTP 503`)* | Server-side Google Gemini API key (via `x-goog-api-key`) |
| `GEMINI_MODEL` | `gemini-3.5-flash-lite` | Google Gemini model invoked at `/v1beta/models/{model}:generateContent` |
| `PISTON_FALLBACK_ENABLED` / `PISTON_API_URL` | `true` / `https://emkc.org/api/v2/piston/execute` | Docker-unavailable fallback (use self-hosted URL or key; public `emkc.org` returns `401` without whitelist) |
| `SITE_ADDRESS` / `FRONTEND_PUBLISH_PORT` | `localhost` / `127.0.0.1:8080` | Domain & host bind for Caddy TLS profile |

---

## Docker Deployment Instructions

### Development Stack
```bash
docker compose up --build -d
```

### Local/Staging Production Stack (`docker-compose.prod.yml`)
```bash
# Copy and populate production environment secrets first (never commit .env)
cp .env.prod.example .env

# Behind Caddy HTTPS termination (port 80 redirects to 443; ports 3306/3001/3002 never published)
docker compose -f docker-compose.prod.yml --profile https up --build -d
```

### Database Backup & Restore (`mysql_prod_data`)
```bash
MYSQL_ROOT_PASSWORD=<secret> ./scripts/backup-db.sh
MYSQL_ROOT_PASSWORD=<secret> ./scripts/restore-db.sh ./backups/codeanywhere_YYYYMMDD_HHMMSS.sql.gz
```

---

## API Overview

| Group | Endpoints | Auth |
|---|---|---|
| **Health & Discovery** | `GET /api/health`, `GET /api/languages`, `GET /actuator/health` | Public |
| **Auth** | `POST /api/auth/register`, `POST /api/auth/login`, `GET /api/auth/me` | Public (`me` requires JWT) |
| **Projects** | `POST/GET /api/projects`, `GET/PUT/DELETE /api/projects/{id}` | JWT (Owner-only) |
| **Files** | `POST /api/projects/{id}/files`, `PUT/DELETE /api/projects/{id}/files/{fileId}` | JWT (Owner-only) |
| **Execution** | `POST /api/execute` | `prod`: JWT (`dev`: configurable) |
| **Gemini AI** | `POST /api/ai/{chat,explain,debug,optimize,generate-tests}` | `prod`: JWT (`dev`: configurable) |
| **Worker Internal** | `GET /internal/health`, `POST /internal/execute` | `X-Worker-Token` (`execution-net` only) |

---

## Security Architecture

- **Untrusted Execution Isolation:** Sibling containers launch with `--network=none`, `--read-only`, `--tmpfs=/tmp:size=32m,nosuid,nodev,exec,uid=65534,gid=65534`, `-v <dir>:/code:ro`, `--user=65534:65534`, `--cap-drop=ALL`, `--security-opt=no-new-privileges`, `--memory=128m`, `--memory-swap=128m`, `--cpus=0.5`, `--pids-limit=64`, `--ulimit=nofile=512:512`, `--log-driver=none`, and a whitelisted `ProcessBuilder` environment (`DockerCommandBuilder.buildSafeDockerEnv()`).
- **API / Worker / DB Separation:** Internet-facing `backend` runs as non-root `appuser` with `read_only: true`, `cap_drop: [ALL]`, **zero** Docker socket mount, and isolated internal Docker networks (`db-net`, `execution-net`). `execution-worker` receives **zero** DB, JWT, or Gemini secrets.
- **Rate Limiting & Validation:** `RateLimitFilter` enforces bounded sliding-window rate limits per endpoint group (`/api/execute` `15/min`, `/api/ai/**` `20/min`, general `60/min`, bypassing `/internal/**` on worker nodes), right-to-left `X-Forwarded-For` resolution scoped to `TRUSTED_PROXIES`, and `ExecutionValidator` / Bean Validation size guards.
- **Deployment Scope Boundary:** Suitable for local demonstrations and restricted trusted-tester deployments; unrestricted anonymous public multi-tenant execution is not recommended while `execution-worker` mounts `/var/run/docker.sock` on a single host (see [docs/SECURITY_AND_LIMITATIONS.md](docs/SECURITY_AND_LIMITATIONS.md)).

---

## Known Limitations

1. **Single-Host Docker Socket on Worker:** `execution-worker` still mounts `/var/run/docker.sock` on a single host. For arbitrary untrusted multi-tenant public execution, isolate `execution-worker` on a dedicated VM with rootless Docker, gVisor (`runsc`), or Firecracker microVMs.
2. **Gemini API Key Required at Runtime:** Google Gemini endpoints (`/api/ai/*` using `gemini-3.5-flash-lite` against `generativelanguage.googleapis.com/v1beta`) require a server-side `GEMINI_API_KEY` (kept out of Git in gitignored `.env` / `backend/.env`; returns `HTTP 503 AI_NOT_CONFIGURED` when unset). Live production Compose (`2026-12-13`) and browser UI verification passed (`HTTP 200`, `574 ms` API / `1,980 ms` browser).
3. **No Remote Cloud VPS / Public Let's Encrypt Verification Yet:** HTTPS redirect + HSTS were verified locally with Caddy's internal CA (`SITE_ADDRESS=localhost`), whereas live remote Ubuntu VPS + trusted public Let's Encrypt issuance remain pending until a server and domain are provisioned.
4. **Public Piston Endpoint Requires Whitelisting:** Public `emkc.org` rejects unauthenticated requests (`HTTP 401` since Feb 2026); offline Docker fallback requires a self-hosted Piston instance or `PISTON_API_KEY`.
5. **Single-Node In-Memory Rate Limiter & Shared JWT Statelessness:** Scaling `backend` horizontally beyond 1 instance requires sticky LB sessions or Redis rate-limit storage.

---

## Testing Instructions

```bash
# Backend (JUnit 5 + Mockito + Spring Boot Test + Flyway + MySQL 8.4 Testcontainers)
cd backend && mvn test

# Frontend lint, unit tests, and production bundle
npm run lint
npm test
npm run build

# Infrastructure & config validation
docker compose -f docker-compose.prod.yml --profile https config -q
docker run --rm -e SITE_ADDRESS=editor.example.com -v "$PWD/Caddyfile:/etc/caddy/Caddyfile:ro" caddy:2.8-alpine caddy validate --config /etc/caddy/Caddyfile
```

---

## Cloud Deployment Guide & Documentation

- **Ubuntu 24.04 Cloud Guide:** [docs/CLOUD_DEPLOYMENT_UBUNTU_24.04.md](docs/CLOUD_DEPLOYMENT_UBUNTU_24.04.md)
- **Architecture Review:** [docs/FINAL_ARCHITECTURE_REVIEW.md](docs/FINAL_ARCHITECTURE_REVIEW.md)
- **Security & Limitations:** [docs/SECURITY_AND_LIMITATIONS.md](docs/SECURITY_AND_LIMITATIONS.md)
- **Database Recovery Report:** [docs/DATABASE_RECOVERY_TEST.md](docs/DATABASE_RECOVERY_TEST.md)
- **PostgreSQL -> MySQL Migration Guide:** [docs/POSTGRES_TO_MYSQL_MIGRATION.md](docs/POSTGRES_TO_MYSQL_MIGRATION.md)
- **Demo Walkthrough Script:** [docs/PROJECT_DEMO_SCRIPT.md](docs/PROJECT_DEMO_SCRIPT.md)
- **Final Acceptance Report:** [docs/FINAL_ACCEPTANCE_REPORT.md](docs/FINAL_ACCEPTANCE_REPORT.md)
- **Final Repository Audit:** [docs/FINAL_REPOSITORY_AUDIT.md](docs/FINAL_REPOSITORY_AUDIT.md)
- **Final Stabilization Report:** [docs/FINAL_STABILIZATION_REPORT.md](docs/FINAL_STABILIZATION_REPORT.md)
- **Final Interview Readiness Report:** [docs/FINAL_INTERVIEW_READINESS_REPORT.md](docs/FINAL_INTERVIEW_READINESS_REPORT.md)
- **Interview Preparation Guide:** [docs/PROJECT_INTERVIEW_PREPARATION.md](docs/PROJECT_INTERVIEW_PREPARATION.md)

---

## Future Improvements

1. Migrate `execution-worker` onto a dedicated VPC Worker VM backed by gVisor (`runsc`) or Firecracker microVMs.
2. Deploy to an Ubuntu 24.04 VPS behind a real domain to complete Let's Encrypt TLS certificate verification and remote cron backups.
3. Back `RateLimitFilter` with Redis and add refresh/revocation lists if scaling horizontally across multiple backend replicas.
