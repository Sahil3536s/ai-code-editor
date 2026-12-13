# CodeAnywhere — Final Architecture Review

This document summarizes the verified architecture of **CodeAnywhere** as implemented in the repository.

---

## 1. Overall System Architecture

```mermaid
flowchart TB
    subgraph Client["Client Tier (Browser)"]
        UI["React 19 + Monaco Editor + Vite"]
        Preview["React/HTML Preview iframe (sandbox=allow-scripts)"]
    end

    subgraph Edge["Edge / Reverse Proxy Tier (public-net)"]
        Caddy["Caddy 2.8 TLS Proxy (:80 -> :443, HSTS)"]
        Nginx["Nginx 1.27 (:80 SPA static + /api/* proxy)"]
    end

    subgraph App["Application Tier (public-net, db-net, execution-net)"]
        API["Spring Boot 3.3.4 API (Java 21, non-root appuser, read_only, NO docker.sock)"]
        Auth["SecurityConfig + JwtAuthenticationFilter + JwtService (HS256, BCrypt-12)"]
        Rate["RateLimitFilter (bounded buckets, TRUSTED_PROXIES XFF)"]
        Queue["ExecutionService (ThreadPoolExecutor max=5, queue=20)"]
    end

    subgraph Data["Data Tier (db-net internal)"]
        DB[("MySQL 8.4 LTS + Flyway (db/migration/mysql)")]
    end

    subgraph Exec["Execution Tier (execution-net internal)"]
        Worker["Spring Boot Worker Profile (:3002, X-Worker-Token, NO DB/JWT/Gemini secrets)"]
        Containers["Ephemeral Docker Language Containers (--network=none --read-only 65534:65534)"]
    end

    subgraph External["Optional External Services"]
        Gemini["Google Gemini API (server-side x-goog-api-key)"]
        Piston["Piston API (offline-Docker fallback only)"]
    end

    UI -->|"HTTPS :443"| Caddy -->|"HTTP :80"| Nginx -->|"/api/*"| Rate --> Auth --> API
    UI -.->|"Client JSX Babel.transform"| Preview
    API -->|"Spring Data JPA / HikariCP"| DB
    API -->|"HTTP + X-Worker-Token"| Queue --> Worker -->|"Docker CLI ProcessBuilder"| Containers
    Queue -.->|"Only on DockerUnavailableException"| Piston
    API -.->|"RestClient (30s timeout)"| Gemini
```

---

## 2. Core Request & Data Flows

### Frontend-to-Backend Request Flow
- In development (`vite.config.js`), Vite proxies `/api/*` from `http://localhost:5173` to `http://localhost:3001`.
- In production (`docker-compose.prod.yml --profile https`), Caddy terminates HTTPS (`443`), redirects HTTP (`80` -> `308`), injects HSTS (`max-age=31536000; includeSubDomains; preload`), and forwards to `frontend:80` (Nginx), which serves the static Vite bundle and proxies `/api/*` to `http://backend:3001/api/` (`proxy_read_timeout 45s`).
- `src/App.jsx` uses relative paths (`API_BASE = import.meta.env.VITE_API_BASE_URL || ""`), ensuring HTTPS continuity without hardcoded backend URLs in the client bundle.

### Authentication & Ownership Flow
1. `POST /api/auth/register` (`AuthController` -> `AuthService`) trims `username`, lowercases `email`, checks uniqueness, hashes passwords with `BCryptPasswordEncoder(12)`, persists `User`, and returns an HS256 JWT (`JwtService`) with `sub=userId`, `iss=codeanywhere`, `iat`, and `exp`.
2. `POST /api/auth/login` accepts email or username (`findByEmailIgnoreCase` or `findByUsernameIgnoreCase`), verifies BCrypt hash, and issues a JWT.
3. Protected requests carry `Authorization: Bearer <token>`. `JwtAuthenticationFilter` parses and verifies signature, issuer, and expiry, loads `UserPrincipal` via `CustomUserDetailsService`, and populates `SecurityContextHolder`.
4. `ProjectService` enforces `project.getOwner().getId().equals(ownerId)` on every read, update, delete, and child file mutation, returning HTTP `403 FORBIDDEN` (`ForbiddenOperationException`) on cross-user access.

### Database Interaction & Schema
- Spring Data JPA (`spring.jpa.hibernate.ddl-auto: validate`, `open-in-view: false`, `hibernate.jdbc.time_zone: UTC`) binds to three entities (`User`, `Project`, `ProjectFile`) managed via MySQL Flyway migration `db/migration/mysql/V1__init_schema.sql` (while preserving the historical PostgreSQL migration at `db/migration/V1__init_schema.sql`).
- Uses `BINARY(16)` UUID keys (`@JdbcTypeCode(SqlTypes.BINARY)`), `DATETIME(6)` UTC timestamps, `LONGTEXT` file contents (`<= 200 KB`), server collation `utf8mb4_0900_as_cs` (preserving case-sensitive `file_path`), cascading foreign keys (`projects.owner_id -> users(id) ON DELETE CASCADE`, `project_files.project_id -> projects(id) ON DELETE CASCADE`), and unique constraint `uq_project_file_path (project_id, file_path)`.
- HikariCP pool bounds configured in `application.yml`: `maximum-pool-size: 15`, `minimum-idle: 2`, `connection-timeout: 5000`, paired with `server.shutdown: graceful` (`20s` drain timeout).

### Code Execution & Worker Authentication Flow
1. `ExecutionController.execute` passes `ExecutionRequest` (`code`, `language`, `input`) to `ExecutionService`.
2. `ExecutionValidator` enforces non-empty code (`<= 102400` bytes), stdin size (`<= 8192` bytes), valid language registry match, and rejects browser-only `react` (`WEB_LANGUAGE` HTTP `400`).
3. `ExecutionService` submits a task to a bounded `ThreadPoolExecutor` (`core=5, max=5, ArrayBlockingQueue(20), AbortPolicy`). Queue exhaustion throws `ExecutionQueueFullException` -> HTTP `429`. Queued wait > `maxQueueWaitMs` (`5000ms`) throws `ExecutionTimeoutException` -> HTTP `504`.
4. When `EXECUTION_WORKER_URL` is set, `RemoteExecutionWorkerClient` sends `POST /internal/execute` with header `X-Worker-Token` over internal `execution-net`. `WorkerController` (`worker` profile only) validates the token in constant time (`MessageDigest.isEqual`) and delegates to `DockerExecutionService`.
5. `DockerExecutionService` creates an isolated directory `<base>/codeanywhere-<uuid>`, writes source files (`0644`), synchronizes first-time image inspect/pull (`imagePullLocks`), constructs a non-shell `ProcessBuilder` command (`DockerCommandBuilder`) with strict flags (`--network=none`, `--read-only`, `--tmpfs=/tmp:size=32m,nosuid,nodev,exec,uid=65534,gid=65534`, `-v ...:/code:ro`, `--user=65534:65534`, `--cap-drop=ALL`, `--security-opt=no-new-privileges`, `--memory=128m`, `--memory-swap=128m`, `--cpus=0.5`, `--pids-limit=64`, `--ulimit=nofile=512:512`), captures capped stdout/stderr on virtual threads, enforces `timeoutMs` (`10000ms`), kills/removes the container, and cleans workspace directories in `finally`.
6. Only `DockerUnavailableException` falls back to `PistonExecutionService` (if `pistonFallbackEnabled=true`). Compilation, runtime, validation, timeout, and auth errors never fall back to Piston.

### AI Request Flow
- `AiController` exposes `POST /api/ai/{chat,explain,debug,optimize,generate-tests}` backed by `GeminiService`.
- Requests are validated (`code <= 102400` bytes, `prompt <= 16384` bytes, `errorOutput <= 16384` bytes).
- When `GEMINI_API_KEY` is blank or placeholder, `GeminiService` throws `AiServiceException(SERVICE_UNAVAILABLE, "AI_NOT_CONFIGURED")` -> HTTP `503`. When configured, calls go over HTTPS (`geminiRestClient`, `30s` timeout) with header `x-goog-api-key`, bounding output at `65536` bytes.

---

## 3. Docker Networking, Persistence & Deployment Boundaries

| Network (`docker-compose.prod.yml`) | Type | Connected Services | Purpose |
|---|---|---|---|
| `public-net` | Bridge | `tls-proxy`, `frontend`, `backend` | External HTTP/HTTPS ingress and frontend-to-API routing |
| `db-net` | Internal (`internal: true`) | `backend`, `mysql` | Isolates MySQL 8.4 LTS; no host port bindings |
| `execution-net` | Internal (`internal: true`) | `backend`, `execution-worker` | Isolates worker RPC; no DB/internet egress to worker |

**Persistence Volumes:**
- `mysql_prod_data`: MySQL 8.4 database state (`/var/lib/mysql`).
- `caddy_data` / `caddy_config`: ACME TLS certificates and Caddy configuration state.

---

## 4. Key Architectural Limitations

1. **Single-Host Worker Docker Socket:** `execution-worker` mounts `/var/run/docker.sock`; strong container flags mitigate common escapes, but kernel-level multi-tenant isolation requires a separate VM with rootless Docker, gVisor (`runsc`), or Firecracker microVMs.
2. **In-Memory Rate Limiter State:** `RateLimitFilter` buckets live in JVM memory per API node (`max-tracked-buckets: 10000`); horizontal multi-node scaling requires Redis or sticky load balancing.
3. **Pending Remote Cloud TLS Verification:** Public Let's Encrypt issuance and remote VPS deployment remain unexecuted externally until a host and domain are provisioned.
