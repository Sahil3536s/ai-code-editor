# CodeAnywhere â€” Complete Project Interview Preparation Guide

This guide is built directly from the verified **CodeAnywhere** repository source code, SQL migrations, Docker/Nginx/Caddy configurations, automated test suite (`66/66` backend tests + `4/4` frontend unit tests), and live verification results. Every class name, endpoint, flag, limitation, and debugging story matches the actual implementation.

---

## Table of Contents
1. [Project Overview & Technology Stack](#1-project-overview--technology-stack)
2. [Spoken Project Introductions (30s, 1m, 2m)](#2-spoken-project-introductions-30s-1m-2m)
3. [System Architecture Diagram & Component Guide](#3-system-architecture-diagram--component-guide)
4. [11 Core Workflows Explained Step by Step](#4-11-core-workflows-explained-step-by-step)
5. [Database Schema & Migrations](#5-database-schema--migrations)
6. [Security Architecture & Honest Limitations](#6-security-architecture--honest-limitations)
7. [105 Technical Interview Questions & Answers (Categories Aâ€“I)](#7-105-technical-interview-questions--answers-categories-ai)
8. [10 Difficult & Scenario-Based Interview Questions](#8-10-difficult--scenario-based-interview-questions)
9. [Important Terminology & Final Revision Cheat Sheet](#9-important-terminology--final-revision-cheat-sheet)
10. [Speaking Practice & Readiness Checklist](#10-speaking-practice--readiness-checklist)

---

## 1. Project Overview & Technology Stack

**CodeAnywhere** is a full-stack online code editor and sandboxed multi-language code execution platform with multi-file workspace persistence and a server-side Google Gemini AI assistant.

### What Is Actually Implemented
- **Frontend IDE:** React 19 (`19.2.0`), Vite 7 (`7.3.1`), Monaco Editor (`@monaco-editor/react` `4.7.0`), Lucide icons (`0.563.0`), CSS dark/light theme support, tab management, unsaved draft tracking (`*` badge + `beforeunload` warning), `Ctrl/Cmd+S` save, `Ctrl/Cmd+Enter` run, responsive Explorer/AI drawers, and a client-side sandboxed React/HTML live preview (`<iframe sandbox="allow-scripts">`).
- **Backend API & Execution Worker:** Java 21, Spring Boot `3.3.4` (`spring-boot-starter-web`, `validation`, `security`, `actuator`, `data-jpa`), MySQL 8.4 LTS (`utf8mb4_0900_as_cs`), Flyway (`db/migration/mysql/V1__init_schema.sql`), HikariCP connection pooling (`max=15`, `minIdle=2`), `jjwt 0.12.6` (HS256 JWT), `BCryptPasswordEncoder(12)`, and Springdoc OpenAPI 3 (`2.6.0`, disabled in `prod` via `SWAGGER_ENABLED=false`).
- **Sandboxed Execution Engine:** Isolated `worker` Spring Boot profile (`WorkerController`, `DockerExecutionService`, `DockerCommandBuilder`) invoking Docker Engine CLI via `ProcessBuilder` with strict argument arrays and hardened container flags (`--network=none`, `--read-only`, `--tmpfs=/tmp:size=32m,nosuid,nodev,exec,uid=65534,gid=65534`, `-v ...:/code:ro`, `--user=65534:65534`, `--cap-drop=ALL`, `--security-opt=no-new-privileges`, `--memory=128m`, `--memory-swap=128m`, `--cpus=0.5`, `--pids-limit=64`, `--ulimit=nofile=512:512`, `--log-driver=none`).
- **Supported Runtimes (10 Server-Side Docker + 1 Client-Side Browser Sandbox):** Python `3.11.18`, JavaScript `Node 20.20.2`, TypeScript `Deno 2.1.4 (TS 5.6.2)`, Java `21.0.13.1`, C++ `GCC 12.5.0`, C `GCC 12.5.0`, Go `1.19.13`, Rust `1.84.1`, Ruby `3.3.14`, PHP `8.3.37`, and React/HTML (`React 18.3.1` + `@babel/standalone 7.26.4` inside sandboxed iframe).
- **Concurrency & Rate Limiting:** Bounded `ThreadPoolExecutor` (`core=5, max=5, ArrayBlockingQueue(20), AbortPolicy`), queue wait limit (`5000ms`), and sliding-window `RateLimitFilter` (`15/min` execute, `20/min` AI, `60/min` general) with bounded bucket eviction (`maxTrackedBuckets=10000`) and right-to-left `X-Forwarded-For` proxy trust (`TRUSTED_PROXIES`).
- **Piston Fallback:** `PistonExecutionService` triggers **only** on `DockerUnavailableException` (`PISTON_FALLBACK_ENABLED`), never on compilation or runtime errors.
- **Google Gemini AI:** `GeminiService` calling Google `generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent` server-side with header `x-goog-api-key` (never exposed in browser JS bundles or execution containers).
- **Deployment & Recovery:** Dev and prod Docker Compose (`docker-compose.yml`, `docker-compose.prod.yml`), `Nginx 1.27-alpine`, optional `Caddy 2.8-alpine` (`--profile https`, auto TLS + HSTS), and `scripts/backup-db.sh` / `scripts/restore-db.sh`.

### Explicitly Planned / Not Yet Implemented (Keep Honest in Interviews!)
- **Separate Worker VM + MicroVM Kernel Isolation:** Currently `execution-worker` mounts `/var/run/docker.sock` on a single host (`codeanywhere-worker-prod`). Separating the worker onto a dedicated VM with rootless Docker, gVisor (`runsc`), or Firecracker microVMs is documented as a future requirement before accepting arbitrary untrusted public multi-tenant execution.
- **Live Cloud VPS & Public Let's Encrypt Deployment:** Validated locally with `docker-compose.prod.yml` (`localhost`), `Caddyfile` syntax validation, and Ubuntu 24.04 runbook (`docs/CLOUD_DEPLOYMENT_UBUNTU_24.04.md`), not yet deployed on a live public VPS/domain.
- **Distributed Rate Limiting & Refresh Tokens:** `RateLimitFilter` uses JVM-local `ConcurrentHashMap`, and JWTs are stateless single access tokens (`86400s` expiry) without Redis revocation lists.

---

## 2. Spoken Project Introductions (30s, 1m, 2m)

### 30-Second Introduction (Quick Elevator Pitch)
> "I built **CodeAnywhere**, a full-stack online code editor and sandboxed multi-language compiler using **React 19, Monaco Editor, Java 21, Spring Boot 3, MySQL 8.4, and Docker**. Users can register accounts, manage multi-file projects, execute code across 10 compiled and interpreted languages inside isolated `--network=none` containers, preview React JSX live in a sandboxed iframe, and use a server-side **Google Gemini AI** assistant to explain, debug, and optimize their code — all without exposing execution containers or API keys to the browser or database."

### 1-Minute Introduction (Standard HR / Initial Technical Screening)
> "**CodeAnywhere** is a cloud-based multi-file IDE and sandboxed code execution platform that I architected with **React 19 and Monaco Editor** on the frontend, and **Java 21 + Spring Boot 3 + MySQL 8.4 LTS** on the backend.
> Users authenticate using BCrypt-hashed passwords and stateless JWT tokens to create, save, rename, and organize multi-file projects persisted via Spring Data JPA and Flyway migrations. When a user runs code — across 10 languages like Java, Python, C++, Go, Rust, or TypeScript — the Spring Boot API does not run it directly and does not even mount the Docker socket. Instead, it queues requests in a bounded `ThreadPoolExecutor` and forwards them over an internal Docker network to a dedicated execution worker service using a constant-time `X-Worker-Token`. That worker runs each submission in an ephemeral non-root Docker container with no network access, a read-only filesystem, `128 MB` memory caps, and strict PID/CPU/timeout limits. We also include a sandboxed client-side React live preview and a server-side Gemini AI integration keeping the API key strictly on the backend."

### 2-Minute Detailed Technical Introduction (Technical Deep-Dive Opening)
> "**CodeAnywhere** is a full-stack online coding platform modeled on separation of untrusted execution from application state.
> On the frontend, built with **React 19 and Vite**, the IDE integrates **Monaco Editor**, maintains per-tab unsaved drafts alongside dirty-state indicators (`*`) and `beforeunload` protection, and infers languages by file extension. Web snippets (`React / HTML`) never touch our execution servers — they transpile client-side inside an opaque-origin `<iframe sandbox="allow-scripts">` so user scripts cannot read the parent's `localStorage` JWT tokens.
> On the backend, I used **Java 21 and Spring Boot 3.3.4** with a layered MVC architecture backed by **MySQL 8.4 LTS** and **Flyway** SQL migrations (`users`, `projects`, `project_files` with `BINARY(16)` UUID keys, `LONGTEXT` content, and cascading foreign keys). Authentication uses **Spring Security** in stateless mode with **BCrypt** cost 12 and **HS256 JWTs**, and `ProjectService` validates ownership (`project.owner.id == principal.id`) on every project and file mutation.
> For code executionâ€”which is the highest-risk partâ€”we enforce bounded sliding-window rate limiting (`RateLimitFilter` with trusted proxy parsing) and a bounded `ThreadPoolExecutor` (`5` workers, `20` queue capacity) so concurrency spikes return clean HTTP `429` or `504` responses rather than exhausting threads. In production Compose, the API container runs non-root with `read_only: true`, `cap_drop: [ALL]`, and **no** Docker socket. It sends jobs over an internal `execution-net` to an isolated worker profile that holds no DB, JWT, or Gemini secrets. That worker builds argument-array `ProcessBuilder` commands (`DockerCommandBuilder`â€”zero shell concatenation) to launch containers with `--network=none`, `--read-only`, `--tmpfs=/tmp`, `--user=65534:65534`, `128 MB` RAM, and a `10s` hard timeout with `docker kill` cleanup. If Docker is genuinely unavailable, it falls back cleanly to Piston, while keeping compilation and runtime errors distinct. Finally, our Gemini AI endpoints (`/api/ai/*`) call Google's `gemini-3.5-flash-lite` model purely server-side with `RestClient` and size/timeout guards."

---

## 3. System Architecture Diagram & Component Guide

```mermaid
flowchart TB
    subgraph Client["Client Tier (Browser)"]
        UI["React 19 + Monaco Editor (src/App.jsx)"]
        Preview["React/HTML iframe (sandbox=allow-scripts)"]
    end

    subgraph Edge["Edge / Reverse Proxy Tier (public-net)"]
        Caddy["Caddy 2.8 TLS Proxy (:80 -> :443, HSTS)"]
        Nginx["Nginx 1.27 (:80 static dist + /api/* proxy)"]
    end

    subgraph API["Spring Boot API Container (prod profile: appuser, read_only, NO docker.sock)"]
        Filter["RateLimitFilter -> JwtAuthenticationFilter -> SecurityConfig"]
        Controllers["AuthController | ProjectController | ExecutionController | AiController | HealthController"]
        Services["AuthService | ProjectService | ExecutionService (ThreadPool 5/20) | GeminiService | PistonExecutionService"]
    end

    subgraph Data["Data Tier (db-net internal)"]
        MYSQL[("MySQL 8.4 LTS + Flyway mysql/V1__init_schema.sql")]
    end

    subgraph Exec["Execution Tier (execution-net internal)"]
        Worker["Worker Spring Profile (:3002, X-Worker-Token, NO DB/JWT/Gemini secrets)"]
        Containers["Ephemeral Language Containers (--network=none --read-only 65534:65534 128m)"]
    end

    subgraph External["External APIs (Server-Side Egress Only)"]
        Gemini["Google Gemini API (gemini-3.5-flash-lite)"]
        Piston["Piston REST API (DockerUnavailableException fallback only)"]
    end

    UI -->|"HTTPS :443 / HTTP :80"| Caddy -->|"HTTP :80"| Nginx -->|"/api/*"| Filter --> Controllers --> Services
    UI -.->|"buildReactPreviewHtml()"| Preview
    Services -->|"Spring Data JPA + HikariCP"| MYSQL
    Services -->|"HTTP + X-Worker-Token"| Worker -->|"ProcessBuilder Docker CLI"| Containers
    Services -.->|"Only if Docker unavailable"| Piston
    Services -.->|"RestClient + x-goog-api-key"| Gemini
```

### Major Components Summary

| Component | What It Does & Why It Exists | Key Files |
|---|---|---|
| **React + Monaco IDE** | Multi-file editor, syntax highlighting, theme toggle, tab drafts, `stdin` panel, AI sidebar, auth modal, Explorer project/file tree. | [src/App.jsx](../src/App.jsx), [src/ideHelpers.js](../src/ideHelpers.js), [src/index.css](../src/index.css) |
| **Vite / Nginx / Caddy** | Dev proxy (`vite.config.js`), static serving + `/api/*` reverse proxy (`nginx.conf`), optional HTTPS auto-TLS + HSTS (`Caddyfile`). | [vite.config.js](../vite.config.js), [nginx.conf](../nginx.conf), [Caddyfile](../Caddyfile) |
| **Security & Rate Limiting** | Sliding-window per-IP throttling (`RateLimitFilter`), stateless JWT parsing (`JwtAuthenticationFilter`), route/method gating + CSP (`SecurityConfig`). | [RateLimitFilter.java](../backend/src/main/java/com/codeanywhere/config/RateLimitFilter.java), [SecurityConfig.java](../backend/src/main/java/com/codeanywhere/config/SecurityConfig.java), [JwtService.java](../backend/src/main/java/com/codeanywhere/security/JwtService.java) |
| **Auth & Project Persistence** | User registration/login (BCrypt-12), owner-scoped project & multi-file CRUD, path traversal sanitization, MySQL 8.4 persistence via Flyway (`mysql/`). | [AuthService.java](../backend/src/main/java/com/codeanywhere/service/AuthService.java), [ProjectService.java](../backend/src/main/java/com/codeanywhere/service/ProjectService.java), [V1__init_schema.sql](../backend/src/main/resources/db/migration/mysql/V1__init_schema.sql) |
| **Execution Queue & Worker Boundary** | Validates requests, queues in bounded pool (`5` workers / `20` queue), dispatches RPC over `execution-net` with constant-time `X-Worker-Token`. | [ExecutionService.java](../backend/src/main/java/com/codeanywhere/service/ExecutionService.java), [RemoteExecutionWorkerClient.java](../backend/src/main/java/com/codeanywhere/service/RemoteExecutionWorkerClient.java), [WorkerController.java](../backend/src/main/java/com/codeanywhere/controller/WorkerController.java) |
| **Docker Sandbox Engine** | Prepares unique `codeanywhere-<uuid>` temp workspace, pulls missing images once safely, builds non-shell CLI args, streams capped stdout/stderr, kills timed-out containers, cleans files in `finally`. | [DockerExecutionService.java](../backend/src/main/java/com/codeanywhere/service/DockerExecutionService.java), [DockerCommandBuilder.java](../backend/src/main/java/com/codeanywhere/util/DockerCommandBuilder.java), [LanguageService.java](../backend/src/main/java/com/codeanywhere/service/LanguageService.java) |
| **Piston Fallback** | RestClient fallback invoked **only** when `DockerUnavailableException` occurs (supporting `PISTON_API_URL` and optional `PISTON_API_KEY`). | [PistonExecutionService.java](../backend/src/main/java/com/codeanywhere/service/PistonExecutionService.java) |
| **Gemini AI Service** | Structured prompt builder (`chat`, `explain`, `debug`, `optimize`, `generate-tests`), byte caps (`maxCode`, `maxPrompt`, `maxError`, `maxResponse`), `x-goog-api-key` auth, `429`/`502`/`503`/`504` error handling. | [AiController.java](../backend/src/main/java/com/codeanywhere/controller/AiController.java), [GeminiService.java](../backend/src/main/java/com/codeanywhere/service/GeminiService.java), [GeminiConfig.java](../backend/src/main/java/com/codeanywhere/config/GeminiConfig.java) |

---

## 4. 11 Core Workflows Explained Step by Step

### Workflow 1: User Registration & Login
1. User submits **Sign Up** (`username`, `email`, `password`) or **Sign In** (`identifier`, `password`) in `AuthModal` (`src/App.jsx`), calling `POST /api/auth/register` or `POST /api/auth/login`.
2. Bean validation (`@Valid` on `RegisterRequest` / `LoginRequest` in `AuthController`) validates constraints before reaching `AuthService`.
3. **Register (`AuthService.register`):** Trims `username`, trims & lowercases `email`, checks `existsByEmailIgnoreCase` and `existsByUsernameIgnoreCase` (throwing `ConflictException` -> HTTP `409`), hashes password with `BCryptPasswordEncoder(12)`, saves `User` to MySQL, generates an HS256 JWT (`JwtService`), and returns `HTTP 201` with `AuthResponse`.
4. **Login (`AuthService.login`):** Looks up user via `findByEmailIgnoreCase(identifier).or(() -> findByUsernameIgnoreCase(identifier))`, checks `passwordEncoder.matches(...)`, and throws the exact same `UnauthorizedException("Invalid credentials.")` (`401`) on both missing user and wrong password to prevent account enumeration.
5. Frontend stores the token in `localStorage` (`codeanywhere_token`) and fetches `/api/projects`.

### Workflow 2: JWT Authentication
1. On startup, `JwtService.init()` (`@PostConstruct`, `@Profile("!worker")`) verifies `JWT_SECRET` is present and at least `32` UTF-8 bytesâ€”failing fast on weak config.
2. When signed in, frontend attaches `Authorization: Bearer <token>` on API calls.
3. On incoming requests, `RateLimitFilter` runs, then `JwtAuthenticationFilter` (`OncePerRequestFilter`) reads the `Authorization` header.
4. `JwtService.parseAndValidate(token)` verifies the HMAC-SHA256 signature, issuer (`codeanywhere`), and expiration timestamp (`exp`).
5. `CustomUserDetailsService.loadUserById(userId)` fetches the user from MySQL and stores `UserPrincipal` inside `SecurityContextHolder` (session policy is `STATELESS`). Invalid/expired tokens clear the context; protected routes then return HTTP `401` JSON via `SecurityConfig`'s `authenticationEntryPoint`.

### Workflow 3: Project Creation
1. In Explorer, typing a project name in `New project...` and clicking `+` calls `handleCreateProject` (`src/App.jsx`).
2. `POST /api/projects` hits `ProjectController.createProject`, extracting `principal.getId()` via `@AuthenticationPrincipal UserPrincipal`.
3. `ProjectService.createProject` loads the owner `User`, saves the new `Project` in MySQL (`HTTP 201`), and `App.jsx` automatically issues `POST /api/projects/{id}/files` to seed an initial file (e.g., `main.js` or `Main.java`) matching the active language template.

### Workflow 4: Creating, Switching, and Saving Files
1. **Create File:** `POST /api/projects/{id}/files` hits `ProjectService.addFile`, which calls `loadOwnedProject(ownerId, projectId)` (verifies `project.getOwner().getId().equals(ownerId)`, throwing HTTP `403` otherwise), runs `sanitizeFilePath` and `sanitizeFileName` (blocking `..`, backslashes, control chars, `.`), checks uniqueness (`existsByProjectIdAndFilePath` -> HTTP `409`), and inserts into `project_files`.
2. **Switch Tabs Without Losing Edits:** `App.jsx` stores unpersisted edits per `fileId` in `draftContents` state and tracks `dirtyFiles[fileId] = true` (rendering `*` on the tab and `Save *` button), while a `beforeunload` listener warns before closing a dirty tab.
3. **Save (`Ctrl/Cmd+S`):** `handleSaveActiveFile` sends `PUT /api/projects/{projectId}/files/{fileId}`, updating `content` and clearing `dirtyFiles[fileId]`.

### Workflow 5: Running Java / Python / C++ Code
1. Clicking **Run** (or pressing `Ctrl/Cmd+Enter`) sends `POST /api/execute` with `{ code, language, input }`.
2. `ExecutionController.execute` passes `ExecutionRequest` to `ExecutionService.execute`:
   - `ExecutionValidator.validate` checks non-empty `code` (`<= 102,400` bytes), `input` (`<= 8,192` bytes), valid registry key in `LanguageService`, and rejects `isWeb=true` (`react` -> HTTP `400 WEB_LANGUAGE`).
   - Generates UUID `executionId` and submits to bounded `ThreadPoolExecutor` (`core=5, max=5, queue=20`). If full, `AbortPolicy` triggers `RejectedExecutionException` -> `ExecutionQueueFullException` (`HTTP 429`).
   - Once dequeued, checks `waitedMs <= maxQueueWaitMs` (`5000ms`), else throws `ExecutionTimeoutException` (`HTTP 504`).
   - Resolves `ExecutionWorker`: if `EXECUTION_WORKER_URL` is configured (Compose dev & prod), `RemoteExecutionWorkerClient` posts `/internal/execute` over `execution-net` with `X-Worker-Token`. Otherwise it runs local `DockerExecutionService`.

### Workflow 6: How Docker Executes Untrusted Code
1. `WorkerController.executeOnWorker` verifies `X-Worker-Token` in constant time (`MessageDigest.isEqual`)â€”protected against timing side-channels and only enabled when `worker-enabled=true`.
2. `DockerExecutionService.execute` checks `docker info` health (5s cached TTL), creates unique directory `<tempDir>/codeanywhere-<uuid>` (`0755` permissions) and writes `<filename>` (`0644` permissions so non-root UID `65534` inside the container can read `/code`).
3. `ensureImage` synchronizes per-image first-use pulls via `imagePullLocks` (`ConcurrentHashMap`) so concurrent requests do not race `docker pull`.
4. `DockerCommandBuilder.buildRunCommand` creates a fixed `List<String>` CLI invocation (never shell string interpolation) and `startProcess` calls `pb.environment().clear()` before copying only `SAFE_ENV_KEYS` (`PATH`, `DOCKER_*`, etc. — never `JWT_SECRET`, `MYSQL_PASSWORD`, `MYSQL_ROOT_PASSWORD`, or `GEMINI_API_KEY`).
5. `cleanupWorkspace` deletes the temp workspace recursively and issues `docker rm -f <containerName>` in a `finally` block regardless of success, error, timeout, or thread interruption.

### Workflow 7: How `stdin`, `stdout`, and `stderr` Are Handled
1. If custom `stdin` exists, `-i` is added to `docker run`. After `pb.start()`, `DockerExecutionService` writes `stdinData` UTF-8 bytes to `process.getOutputStream()` and immediately closes it (`try-with-resources`) so programs reading until EOF (`Scanner`, `fgets`, Python `sys.stdin`) do not hang.
2. Two Java 21 virtual threads (`Thread.ofVirtual().start(...)`) read `stdout` and `stderr` concurrently up to `2 * maxOutputBytes` (`readStreamCapped`) so reading never deadlocks a full OS pipe buffer.
3. Outputs are UTF-8 decoder truncated cleanly at `maxOutputBytes` (`65,536` bytes) with `\n\n[Output truncated â€” exceeded maximum output size]`.
4. For compiled languages (`LanguageService.compileAndRun`), compile output is captured into `/tmp/cerr`; if compilation exits non-zero, it prints `Compilation error:\n` followed by `/tmp/cerr` and exits `1`. `ExecutionService.formatResponse` detects `Compilation error:\n` to return `errorType="COMPILATION_ERROR"`, distinguishing it cleanly from `RUNTIME_ERROR`.

### Workflow 8: How Execution Timeouts & Memory Limits Work
1. **Container Memory/CPU/Process Caps:** `--memory=128m --memory-swap=128m` disables swap escape so allocating >128 MB triggers OOM kill (exit `137`). `--cpus=0.5` throttles CPU, `--pids-limit=64` blocks fork bombs, `--ulimit=nofile=512:512` caps file descriptors.
2. **Hard Timeout Enforcement:** `process.waitFor(timeoutMs, TimeUnit.MILLISECONDS)` waits `10,000 ms`. If expired:
   - `killContainer(containerName)` invokes `docker kill <containerName>` (best-effort `5s` timeout),
   - `process.destroyForcibly()` terminates the local CLI client,
   - returns `timedOut=true, exitCode=124` (`errorType="TIMEOUT"`), and `finally` removes any leftover container/files.
3. **Caller Thread Guard:** `ExecutionService.execute` uses `future.get(maxQueueWaitMs + timeoutMs + 5000ms)` and cancels with `future.cancel(true)` on timeout or client interruption (`InterruptedException` kills the active container cleanly inside `DockerExecutionService.runContainer`).

### Workflow 9: How React Live Preview Works
1. Selecting `React / HTML` (`isWeb: true`) switches the bottom output panel to an `<iframe>` preview and triggers zero requests to `/api/execute` (if someone manually posts `language: "react"` to `/api/execute`, `ExecutionValidator` rejects it with HTTP `400 WEB_LANGUAGE`).
2. `buildReactPreviewHtml(rawCode)` (`src/ideHelpers.js`) passes raw HTML documents through directly or rewrites ES module `import React...` / `export default` syntax into UMD globals, escaping `</script` and storing source safely inside `<script id="user-jsx-source" type="text/plain">`.
3. Inside the iframe (`sandbox="allow-scripts"`â€”notice `allow-same-origin` is omitted so the iframe has an opaque `null` origin), `@babel/standalone@7.26.4` compiles the JSX inside a `try/catch` block and mounts `App` into `#root` using `ReactDOM.createRoot`. Compile or runtime errors display safely via `element.textContent` inside `.preview-error`. Clicking **Run** increments `previewNonce` to remount the iframe and reset React component state.

### Workflow 10: How Gemini AI Requests Reach Google & Return Responses
1. In the AI sidebar, clicking **Explain**, **Debug**, **Optimize**, **Tests**, or **Send** calls `callAiEndpoint` (`src/App.jsx`), sending `POST /api/ai/{endpoint}` (`code`, `language`, `prompt`, plus `errorOutput` on `debug`) with the user's JWT (required in `prod`).
2. `AiController` delegates to `GeminiService`, which enforces byte limits (`maxCodeBytes=102,400`, `maxPromptBytes=16,384`, `maxErrorBytes=16,384`) and builds a task-specific prompt.
3. If `GEMINI_API_KEY` is blank or placeholder, `GeminiService` throws `AiServiceException(503, "AI_NOT_CONFIGURED")` before making any network call.
4. Otherwise `geminiRestClient` posts JSON (`contents` + `generationConfig.temperature=0.4`, `30s` read timeout) to `https://generativelanguage.googleapis.com/v1beta/models/{model}:generateContent` (`gemini-3.5-flash-lite`) with header `x-goog-api-key`.
5. `GeminiService` maps upstream errors without leaking keys or stack traces: HTTP `429` -> `429 AI_RATE_LIMITED`; `401/403` -> `502 AI_AUTH_ERROR`; other `4xx/5xx` -> `502 AI_UPSTREAM_ERROR`; `RestClientException` with `SocketTimeoutException`/`HttpTimeoutException`/timeout message -> `504 AI_TIMEOUT`; unreachable upstream -> `502 AI_UNAVAILABLE`; and truncates oversized outputs cleanly at `65,536` bytes.

### Workflow 11: How Database Backup & Recovery Work
1. **Backup (`scripts/backup-db.sh`):** Streams `mysqldump --single-transaction --add-drop-table --routines --triggers --events --no-tablespaces --hex-blob --default-character-set=utf8mb4` (via `MYSQL_PWD`, zero CLI password leaks) out of `codeanywhere-mysql-prod` and compresses it to `backups/codeanywhere_<timestamp>.sql.gz`.
2. **Restore (`scripts/restore-db.sh`):** Streams the compressed `.sql.gz` (or `.sql`) archive cleanly into the `mysql` CLI inside `codeanywhere-mysql-prod`, recreating tables, `BINARY(16)` primary/foreign keys cleanly via `0x...` hex blobs, indexes, constraints, and UTF-8 row data.

---

## 5. Database Schema & Migrations

Managed strictly by Flyway (`spring.jpa.hibernate.ddl-auto: validate`, active MySQL 8.4 DDL in [db/migration/mysql/V1__init_schema.sql](../backend/src/main/resources/db/migration/mysql/V1__init_schema.sql), with historical PostgreSQL [V1__init_schema.sql](../backend/src/main/resources/db/migration/V1__init_schema.sql) preserved untouched for migration traceability) — no Hibernate auto-DDL in production:

```mermaid
erDiagram
    users ||--o{ projects : owns
    projects ||--o{ project_files : contains

    users {
        binary_16 id PK
        varchar_50 username UK
        varchar_120 email UK
        varchar_255 password_hash
        datetime_6 created_at
        datetime_6 updated_at
    }
    projects {
        binary_16 id PK
        varchar_120 name
        varchar_1000 description
        binary_16 owner_id FK "ON DELETE CASCADE, indexed"
        datetime_6 created_at
        datetime_6 updated_at
    }
    project_files {
        binary_16 id PK
        binary_16 project_id FK "ON DELETE CASCADE, indexed"
        varchar_255 file_name
        varchar_500 file_path "UNIQUE (project_id, file_path)"
        longtext content
        datetime_6 created_at
        datetime_6 updated_at
    }
```

---

## 6. Security Architecture & Honest Limitations

- **Implemented Controls:**
  - **API / Worker / DB Network Isolation:** In `docker-compose.prod.yml`, MySQL 8.4 sits on `db-net` (`internal: true`, zero published host ports) using a least-privilege application account (`MYSQL_USER=codeanywhere` vs separate root password), `execution-worker` sits on `execution-net` (`internal: true`, authenticates via constant-time `X-Worker-Token`, zero DB/JWT/Gemini env vars), and `backend` runs as non-root `appuser` with `read_only: true`, `cap_drop: [ALL]`, and **no** Docker socket mount (`Mounts=[]`).
  - **Container Execution Hardening:** `--network=none`, `--read-only`, `--tmpfs=/tmp:size=32m,nosuid,nodev,exec,uid=65534,gid=65534`, `-v <dir>:/code:ro`, `--user=65534:65534`, `--cap-drop=ALL`, `--security-opt=no-new-privileges`, `--memory=128m`, `--memory-swap=128m`, `--cpus=0.5`, `--pids-limit=64`, `--ulimit=nofile=512:512`, `--log-driver=none`.
  - **Web & Auth Hardening:** `BCryptPasswordEncoder(12)`, `HS256` JWT (`>= 32`-byte secret enforced on startup), owner verification on every project/file operation (`403`), `TRUSTED_PROXIES` right-to-left XFF parsing in `RateLimitFilter`, CORS strict origin allowlist, `REQUIRE_AUTH_FOR_EXECUTE=true` & `REQUIRE_AUTH_FOR_AI=true` in `prod`, `SWAGGER_ENABLED=false`, Nginx/Caddy HSTS headers, and opaque `sandbox="allow-scripts"` preview iframe.
- **Residual Risks (Discuss Honestly!):**
  1. **Single-Host Worker Docker Socket:** `codeanywhere-worker-prod` still mounts `/var/run/docker.sock` on the same host VM. While the API cannot reach the socket and user containers run unprivileged with `--network=none --cap-drop=ALL`, a Linux kernel or container-runtime zero-day inside a sandbox container + access to the shared Docker daemon means it is **safe for local demos and restricted trusted testers, NOT unrestricted arbitrary public multi-tenant execution**. Public scale requires moving `execution-worker` to a dedicated VPC Worker VM running rootless Docker, gVisor (`runsc`), or Firecracker microVMs.
  2. **JWT Stored in `localStorage`:** Convenient for SPA REST calls and insulated against preview code via opaque iframe origin, though switching to `HttpOnly; Secure; SameSite=Strict` cookies would further harden token theft mitigation if XSS ever occurred in the main app.
  3. **JVM-Local Rate Limiting & Public Piston Auth:** `RateLimitFilter` stores sliding-window timestamps per JVM (`maxTrackedBuckets=10000`), requiring Redis if horizontally scaling `backend`; public `emkc.org` Piston requires authorization since Feb 2026, so offline-Docker fallback needs a self-hosted Piston instance or `PISTON_API_KEY`.

---

## 7. 105 Technical Interview Questions & Answers (Categories Aâ€“I)

### A. Project Fundamentals (Q1â€“Q10)

#### Q1. What is CodeAnywhere?
- **Simple Answer:** CodeAnywhere is an online code editor where users can write code in multiple languages, organize saved multi-file projects, run programs securely in Docker containers, preview React snippets live, and get help from an AI assistant directly in the browser.
- **Technical Explanation:** It is a decoupled full-stack web IDE built with React 19 + Monaco Editor on the client, a stateless Java 21 Spring Boot 3 REST API handling auth/persistence/queuing, MySQL 8.4 LTS + Flyway for storage, an isolated execution-worker tier launching ephemeral Docker sandboxes, and server-side Google Gemini integration.
- **CodeAnywhere Example:** A user signs in, creates a project containing `Main.java` and `calc.py`, runs Java with `stdin`, and clicks **Explain** in the AI panel without installing any local SDK.
- **Source File / Implementation:** [src/App.jsx](../src/App.jsx), [CodeAnywhereApplication.java](../backend/src/main/java/com/codeanywhere/CodeAnywhereApplication.java)
- **Follow-up Question:** How do you prevent untrusted user code from harming your Spring Boot server?

#### Q2. Why did you build CodeAnywhere?
- **Simple Answer:** Beginners and students often waste hours installing Java, GCC, Rust, or Python locally or debugging broken environment variables, and I wanted to learn real-world backend systems engineering beyond standard CRUD apps.
- **Technical Explanation:** Building an online compiler forces you to solve non-trivial distributed-systems problems: process isolation, container lifecycle management, concurrency bounding, reverse proxies, multi-tenant authorization, and safe external API proxying.
- **CodeAnywhere Example:** Implementing the migration to Spring Boot with `ThreadPoolExecutor`, MySQL 8.4 persistence, worker separation, and Docker CLI argument builders.
- **Source File / Implementation:** [ExecutionService.java](../backend/src/main/java/com/codeanywhere/service/ExecutionService.java), [DockerExecutionService.java](../backend/src/main/java/com/codeanywhere/service/DockerExecutionService.java)
- **Follow-up Question:** What was the biggest mindset shift moving from a basic CRUD project to a code execution platform?

#### Q3. What problem does CodeAnywhere solve?
- **Simple Answer:** It removes setup friction for coding across 11 languages, keeps saved multi-file projects accessible from any browser, and provides safe sandboxed execution plus AI debugging help.
- **Technical Explanation:** It solves four practical problems together: zero-setup reproducible runtimes (`10` pinned Docker images + browser React sandbox), persistent user-scoped workspaces, controlled multi-user resource bounding, and protecting paid AI credentials on the backend.
- **CodeAnywhere Example:** Selecting TypeScript automatically runs `deno check` + `deno run` inside `denoland/deno:2.1.4` (`TS 5.6.2`) without local Deno setup.
- **Source File / Implementation:** [LanguageService.java](../backend/src/main/java/com/codeanywhere/service/LanguageService.java)
- **Follow-up Question:** How does separating `React / HTML` from server languages solve a real architectural issue?

#### Q4. What makes CodeAnywhere different from a basic online compiler?
- **Simple Answer:** Most basic student compilers just call a third-party execution API directly or run shell commands insecurely on the server. CodeAnywhere runs its own Docker worker boundary, separates compilation errors from runtime errors, persists multi-file MySQL workspaces per user, and protects Gemini keys server-side.
- **Technical Explanation:** It enforces defense-in-depth (`worker-enabled` split, `read_only` API container, `--network=none` containers), sliding-window rate limits behind trusted proxies, bounded queuing (`5` concurrent / `20` queue), and client-side iframe sandboxing for web code.
- **CodeAnywhere Example:** Checking `Compilation error:\n` in `ExecutionService.formatResponse` vs calling Piston only when `DockerUnavailableException` is thrown.
- **Source File / Implementation:** [ExecutionService.java](../backend/src/main/java/com/codeanywhere/service/ExecutionService.java), [docker-compose.prod.yml](../docker-compose.prod.yml)
- **Follow-up Question:** When would CodeAnywhere actually use Piston instead of Docker?

#### Q5. What was your individual contribution across the stack?
- **Simple Answer:** I worked end-to-end across React frontend state management, Spring Boot REST APIs, JWT security, MySQL Flyway schema design, Docker execution isolation, testing, and Docker Compose deployment.
- **Technical Explanation:** Specifically, I structured the layered backend (`config`, `controller`, `service`, `repository`, `security`, `exception`, `util`), implemented multi-file draft preservation and sandboxed preview helpers on React, added `66` JUnit/MockMvc/Testcontainers backend tests plus Node UI helper tests, and configured Nginx + Caddy TLS production Compose.
- **CodeAnywhere Example:** Wiring `App.jsx` tab drafts + `Ctrl+S` directly to `ProjectController`'s `PUT /api/projects/{id}/files/{fileId}` and securing `/internal/execute` with `X-Worker-Token`.
- **Source File / Implementation:** [ProjectController.java](../backend/src/main/java/com/codeanywhere/controller/ProjectController.java), [WorkerController.java](../backend/src/main/java/com/codeanywhere/controller/WorkerController.java)
- **Follow-up Question:** Which part required the most careful design trade-offs?

#### Q6. Why did you choose Java 21 + Spring Boot 3 for the backend instead of Node.js/Express?
- **Simple Answer:** Java provides strong static typing, structured concurrency primitives, mature security (`Spring Security`), and clean enterprise layering for managing queues, validation, and database transactions.
- **Technical Explanation:** Spring Boot gives production-grade `ThreadPoolExecutor` tuning, Java 21 virtual threads (`Thread.ofVirtual()`) for non-blocking stdout/stderr stream draining, Bean Validation, Spring Data JPA + Flyway integration, and strict profile isolation (`dev`, `prod`, `worker`) inside one cohesive codebase.
- **CodeAnywhere Example:** Using `@Profile("!worker")` vs `@ConditionalOnProperty(... worker-enabled)` so the exact same Maven artifact runs as either the DB/Auth API or the secret-free execution worker.
- **Source File / Implementation:** [ExecutionWorker](../backend/src/main/java/com/codeanywhere/service/ExecutionWorker.java), [WorkerController.java](../backend/src/main/java/com/codeanywhere/controller/WorkerController.java)
- **Follow-up Question:** How do virtual threads help inside `DockerExecutionService`?

#### Q7. Explain the high-level request path from browser click to code output.
- **Simple Answer:** When the user clicks Run, React sends code and `stdin` to Nginx, which proxies `/api/execute` to Spring Boot, which validates, queues, forwards to the Docker worker, runs the container, and returns stdout/stderr.
- **Technical Explanation:** In production Compose, the browser sends HTTPS to Caddy (:443) -> Nginx (:80) -> `RateLimitFilter` -> `JwtAuthenticationFilter` -> `ExecutionController` -> `ExecutionValidator` -> `ExecutionService` bounded pool -> `RemoteExecutionWorkerClient` (`/internal/execute`) -> `WorkerController` -> `DockerExecutionService` (`ProcessBuilder`) -> ephemeral language container.
- **CodeAnywhere Example:** Pressing `Ctrl+Enter` on `Main.java` triggers `handleRun` in `App.jsx` and displays `Finished in <ms>` with the `ðŸ³ Docker` badge.
- **Source File / Implementation:** [App.jsx](../src/App.jsx), [ExecutionController.java](../backend/src/main/java/com/codeanywhere/controller/ExecutionController.java)
- **Follow-up Question:** What changes in this flow when running `React / HTML` instead of Java?

#### Q8. How are non-functional requirements like reliability and observability addressed?
- **Simple Answer:** We added health checks for every service, graceful shutdown, request timeouts, connection pool bounds, rate limits, and structured error JSON so failures don't hang threads or leak stack traces.
- **Technical Explanation:** `server.shutdown: graceful` (`20s`), HikariCP bounds (`max=15`, `minIdle=2`, `connection-timeout=5000`), Spring Actuator (`/actuator/health`), Docker Compose healthchecks, `RateLimitFilter` bucket eviction, and `GlobalExceptionHandler` cover reliability and clean failure modes.
- **CodeAnywhere Example:** `/api/health` exposes live worker mode, Docker availability, active running/queued counts, and security limits without exposing secrets.
- **Source File / Implementation:** [application.yml](../backend/src/main/resources/application.yml), [HealthController.java](../backend/src/main/java/com/codeanywhere/controller/HealthController.java)
- **Follow-up Question:** Why hide `/actuator/health` details (`show-details: never`) in `application-prod.yml`?

#### Q9. What automated testing strategy covers this project?
- **Simple Answer:** We combine JUnit 5 backend unit and MockMvc tests, H2 and Testcontainers MySQL 8.4 database tests, frontend Vite/Node unit tests + ESLint, and live Docker/browser E2E checks.
- **Technical Explanation:** `mvn test` runs `66` tests (Mockito service mocks, Spring Security `MockMvc` across `prod`/`worker`/`default` profiles, `MockRestServiceServer` for Gemini/Piston/Worker HTTP, Flyway H2 `MODE=MySQL` checks, plus live MySQL 8.4 Testcontainers). Frontend checks cover ESLint, `node --test src/ideHelpers.test.js` (`4/4`), and `vite build`.
- **CodeAnywhere Example:** `MySqlTestcontainersIntegrationTest` spins up real `mysql:8.4` (`utf8mb4_0900_as_cs`) to verify Flyway `db/migration/mysql/V1__init_schema.sql`, `BINARY(16)` UUIDs, `LONGTEXT`, and case-sensitive paths rather than relying solely on H2.
- **Source File / Implementation:** [GeminiServiceTest.java](../backend/src/test/java/com/codeanywhere/service/GeminiServiceTest.java), [ideHelpers.test.js](../src/ideHelpers.test.js)
- **Follow-up Question:** Why is Testcontainers better than testing MySQL features only on H2?

#### Q10. Why keep backend API contracts compatible with relative frontend URLs (`API_BASE`)?
- **Simple Answer:** Using relative paths like `/api/execute` means the same React build works locally with Vite proxy and in production behind Nginx/Caddy without hardcoding `localhost` URLs.
- **Technical Explanation:** In `App.jsx`, `API_BASE = import.meta.env.VITE_API_BASE_URL || ""`. During dev, `vite.config.js` proxies `/api/*` to `backend:3001`; in prod Compose, `nginx.conf` proxies `/api/*` over the internal bridge. This preserves same-origin HTTPS behavior automatically.
- **CodeAnywhere Example:** Running `npm run build` produces `dist/assets/index-*.js` with zero `localhost:3001` strings inside the bundle.
- **Source File / Implementation:** [App.jsx](../src/App.jsx), [nginx.conf](../nginx.conf), [vite.config.js](../vite.config.js)
- **Follow-up Question:** What would break if `http://localhost:3001` had been hardcoded in React?

---

### B. Java & Spring Boot (Q11â€“Q25)

#### Q11. Explain Dependency Injection (DI) and Inversion of Control (IoC).
- **Simple Answer:** IoC means the Spring framework creates and manages objects (beans) for you instead of your classes calling `new` everywhere. DI means Spring automatically passes the required dependencies into a class, typically through its constructor.
- **Technical Explanation:** Spring's `ApplicationContext` builds the bean dependency graph at startup. Using constructor injection makes dependencies `final` (immutable), guarantees non-null initialization, and makes unit testing trivial with Mockito or plain constructors.
- **CodeAnywhere Example:** `ExecutionService` receives `ExecutionValidator`, `DockerExecutionService`, `RemoteExecutionWorkerClient`, `PistonExecutionService`, and `ExecutionProperties` via constructor injection.
- **Source File / Implementation:** [ExecutionService.java](../backend/src/main/java/com/codeanywhere/service/ExecutionService.java)
- **Follow-up Question:** Why prefer constructor injection over field `@Autowired`?

#### Q12. Why does CodeAnywhere use Spring Profiles (`dev`, `prod`, `worker`)?
- **Simple Answer:** Profiles let the same Spring Boot JAR behave differently depending on environmentâ€”relaxing execution auth locally in `dev`, enforcing strict JWT/HSTS/no-Swagger in `prod`, and disabling database/JWT components on the isolated `worker`.
- **Technical Explanation:** `application-dev.yml`, `application-prod.yml`, and `application-worker.yml` swap properties at runtime, paired with `@Profile("!worker")` on DB/Auth/Project beans and `@ConditionalOnProperty(... worker-enabled=true)` on `WorkerController`.
- **CodeAnywhere Example:** When `SPRING_PROFILES_ACTIVE=worker`, `application-worker.yml` excludes `DataSourceAutoConfiguration`, `HibernateJpaAutoConfiguration`, and `FlywayAutoConfiguration` so the worker container doesn't crash without MySQL credentials.
- **Source File / Implementation:** [application-prod.yml](../backend/src/main/resources/application-prod.yml), [application-dev.yml](../backend/src/main/resources/application-dev.yml)
- **Follow-up Question:** How do you ensure `RateLimitFilter` doesn't throttle all backend RPC calls behind a single Docker bridge IP on the worker?

#### Q13. Explain the Controller, Service, and Repository layers in your backend.
- **Simple Answer:** Controllers handle HTTP routes and input parsing, Services hold business rules and orchestration, and Repositories talk to MySQL tables.
- **Technical Explanation:** Strict layering prevents SQL queries in controllers or HTTP concerns in repositories. DTO records decouple external JSON contracts from internal JPA `@Entity` classes (`User`, `Project`, `ProjectFile`).
- **CodeAnywhere Example:** `ProjectController` extracts `UserPrincipal`, delegates to `ProjectService` (which enforces ownership and path validation), which reads/writes via `ProjectRepository` and `ProjectFileRepository`.
- **Source File / Implementation:** [ProjectController.java](../backend/src/main/java/com/codeanywhere/controller/ProjectController.java), [ProjectService.java](../backend/src/main/java/com/codeanywhere/service/ProjectService.java)
- **Follow-up Question:** Why map entities to DTOs instead of returning JPA `@Entity` objects directly from controllers?

#### Q14. How does global exception handling work in CodeAnywhere?
- **Simple Answer:** Instead of repeating `try/catch` in every controller, one centralized `@RestControllerAdvice` class catches custom and Spring exceptions and turns them into consistent JSON error responses.
- **Technical Explanation:** `GlobalExceptionHandler` maps domain exceptions (`ExecutionQueueFullException` -> `429`, `ExecutionTimeoutException` -> `504`, `AiServiceException` -> upstream status, `ForbiddenOperationException` -> `403`, `ConflictException` -> `409`) and catches unexpected `Exception` as generic `500 INTERNAL_ERROR` so stack traces never leak to clients.
- **CodeAnywhere Example:** Throwing `ConflictException` on duplicate email or file path automatically returns structured `ApiError` with status `409` and `errorType="CONFLICT"`.
- **Source File / Implementation:** [GlobalExceptionHandler.java](../backend/src/main/java/com/codeanywhere/exception/GlobalExceptionHandler.java)
- **Follow-up Question:** Why separate `ExecutionResponse.error(...)` vs `ApiError` handlers in `GlobalExceptionHandler`?

#### Q15. How does request validation work?
- **Simple Answer:** We validate simple field rules with Jakarta Bean Validation annotations (`@Valid`, `@NotBlank`, `@Size`, `@Email`) and validate domain rules like UTF-8 byte sizes and language support in dedicated validator classes.
- **Technical Explanation:** `@Valid` rejects invalid `RegisterRequest` / `ProjectFileRequest` payloads with `MethodArgumentNotValidException` -> HTTP `400`. `ExecutionValidator` and `GeminiService.validateCommon` compute exact UTF-8 byte lengths (`getBytes(UTF_8).length`) rather than only Java `.length()` (char count) to protect against multi-byte UTF-8 payload bypasses.
- **CodeAnywhere Example:** Sending `17,000` bytes in `/api/ai/chat` returns HTTP `400` (`"Prompt exceeds maximum allowed size of 16384 bytes."`).
- **Source File / Implementation:** [ExecutionValidator.java](../backend/src/main/java/com/codeanywhere/util/ExecutionValidator.java), [GeminiService.java](../backend/src/main/java/com/codeanywhere/service/GeminiService.java)
- **Follow-up Question:** Why check `.getBytes(UTF_8).length` instead of `String.length()`?

#### Q16. Why use Java 21 `record` classes for DTOs and configs like `LanguageConfig`?
- **Simple Answer:** Java `record` gives us concise, immutable data carriers with automatic getters, constructors, `equals`, and `hashCode` without boilerplate.
- **Technical Explanation:** Immutability makes DTOs and execution results (`ExecutionResult`, `ExecutionResponse`, `LanguageConfig`, `AiRequest`, `ApiError`) thread-safe when passed between Tomcat handler threads, worker pool threads, and virtual reader threads.
- **CodeAnywhere Example:** `LanguageConfig` holds metadata + `Supplier<List<String>>` command builders cleanly in an unmodifiable registry map.
- **Source File / Implementation:** [LanguageService.java](../backend/src/main/java/com/codeanywhere/service/LanguageService.java), [WorkerController.java](../backend/src/main/java/com/codeanywhere/controller/WorkerController.java)
- **Follow-up Question:** Why store `Supplier<List<String>>` or immutable `List<String>` instead of a raw array inside `LanguageConfig`?

#### Q17. Explain how `RestClient` is used in Spring Boot 3 compared to `RestTemplate`.
- **Simple Answer:** `RestClient` is Spring Boot 3's modern synchronous HTTP client with a fluent API, replacing older `RestTemplate` patterns cleanly.
- **Technical Explanation:** Built over `SimpleClientHttpRequestFactory` with configured connect/read timeouts (`GeminiConfig` `30s` read timeout; `RemoteExecutionWorkerClient` `3s` connect / `timeoutMs+10s` read), `RestClient` gives readable chaining (`.post().uri(...).header(...).body(...).retrieve().body(...)`) and clean `MockRestServiceServer` testing support.
- **CodeAnywhere Example:** `geminiRestClient` posts to `/models/{model}:generateContent` with `x-goog-api-key` and maps `HttpStatusCodeException` cleanly to 429/502.
- **Source File / Implementation:** [GeminiConfig.java](../backend/src/main/java/com/codeanywhere/config/GeminiConfig.java), [RemoteExecutionWorkerClient.java](../backend/src/main/java/com/codeanywhere/service/RemoteExecutionWorkerClient.java)
- **Follow-up Question:** What bug did you find in `GeminiService` around `RestClientException` timeouts?

#### Q18. How does `@ConfigurationProperties` improve configuration management?
- **Simple Answer:** It binds related environment-driven YAML properties cleanly into type-safe Java objects instead of scattering `@Value` annotations everywhere.
- **Technical Explanation:** Classes like `ExecutionProperties`, `DockerConfig`, `GeminiConfig`, `JwtProperties`, and `RateLimitProperties` group limits, timeouts, and thresholds under prefixes (`app.execution`, `app.docker`, `app.gemini`, etc.), supporting defaults, IDE autocomplete, and easy unit-test instantiation (`new GeminiConfig()`).
- **CodeAnywhere Example:** Injecting `ExecutionProperties` into `ExecutionService` cleanly configures `maxConcurrent`, `maxQueueSize`, and `maxQueueWaitMs`.
- **Source File / Implementation:** [application.yml](../backend/src/main/resources/application.yml), [GeminiConfig.java](../backend/src/main/java/com/codeanywhere/config/GeminiConfig.java)
- **Follow-up Question:** Why keep `application-dev.yml` optional `.env` import separate from `application.yml`?

#### Q19. Why use `@Transactional(readOnly = true)` vs `@Transactional` on services?
- **Simple Answer:** Writing methods mutate data inside an atomic database transaction, while `readOnly = true` hints Hibernate/MySQL not to dirty-check entities for better read performance.
- **Technical Explanation:** `AuthService.register` and `ProjectService` mutations run inside `@Transactional` so failures roll back atomically (no partial rows), whereas `listUserProjects`, `getProject`, and `login` use `readOnly = true` and `spring.jpa.open-in-view: false` prevents lazy queries leaking into controller JSON serialization.
- **CodeAnywhere Example:** `ProjectService.getProject` calls `projectRepository.findWithFilesById` inside `readOnly = true` so files load eagerly in one controlled transaction.
- **Source File / Implementation:** [ProjectService.java](../backend/src/main/java/com/codeanywhere/service/ProjectService.java)
- **Follow-up Question:** What happens if you turn off `open-in-view` (`false`) and try accessing a lazy association outside `@Transactional`?

#### Q20. Explain how `ExecutionService` uses `ThreadPoolExecutor` + `ArrayBlockingQueue`.
- **Simple Answer:** It limits how many code executions run at the exact same time and puts extra bursts into a fixed waiting queue so the server cannot crash from creating unlimited threads.
- **Technical Explanation:** Configured with `corePoolSize = maxPoolSize = 5`, a bounded `ArrayBlockingQueue<>(20)`, daemon threads named `exec-worker-N`, and `ThreadPoolExecutor.AbortPolicy`. When all 5 workers and 20 queue slots are full, `submit()` throws `RejectedExecutionException`, immediately returning HTTP `429 QUEUE_FULL`.
- **CodeAnywhere Example:** Sending 10 concurrent Python requests clears all 10 (`5` running + `5` queued, then next batch), whereas sending >25 simultaneous slow jobs rejects overflow cleanly with `429`.
- **Source File / Implementation:** [ExecutionService.java](../backend/src/main/java/com/codeanywhere/service/ExecutionService.java)
- **Follow-up Question:** Why use `AbortPolicy` with a bounded `ArrayBlockingQueue` instead of `Executors.newCachedThreadPool()`?

#### Q21. How do Java 21 virtual threads (`Thread.ofVirtual()`) work here?
- **Simple Answer:** Virtual threads are lightweight JVM-managed threads that block cheaply on container I/O (`stdout`/`stderr` pipes) without tying up heavy OS threads.
- **Technical Explanation:** Inside `DockerExecutionService.runContainer` and `runQuickCommand`, two virtual threads concurrently drain `process.getInputStream()` and `process.getErrorStream()` via `readStreamCapped` so a noisy program cannot deadlock on OS pipe buffers while the worker thread awaits `process.waitFor(timeoutMs)`.
- **CodeAnywhere Example:** Printing thousands of lines to `stderr` while printing to `stdout` never stalls the container exit.
- **Source File / Implementation:** [DockerExecutionService.java](../backend/src/main/java/com/codeanywhere/service/DockerExecutionService.java)
- **Follow-up Question:** Why couldn't you just read `stdout` completely first and `stderr` afterward sequentially?

#### Q22. How does `@PreDestroy` support graceful shutdown?
- **Simple Answer:** When the backend stops, Spring calls `@PreDestroy` hooks to stop background thread pools cleanly instead of leaving orphan worker threads running.
- **Technical Explanation:** Combined with `server.shutdown: graceful` (`20s` lifecycle drain), `ExecutionService.shutdown()` calls `executor.shutdownNow()` (interrupting waiting execution tasks cleanly so `DockerExecutionService` runs `killContainer` in `InterruptedException` catch) and `RateLimitFilter` shuts down its `cleanupScheduler`.
- **CodeAnywhere Example:** Restarting the container via `docker compose restart backend` drains inflight requests and shuts down clean executors cleanly.
- **Source File / Implementation:** [ExecutionService.java](../backend/src/main/java/com/codeanywhere/service/ExecutionService.java), [RateLimitFilter.java](../backend/src/main/java/com/codeanywhere/config/RateLimitFilter.java)
- **Follow-up Question:** What happens to an active Docker execution container if the future executing it is interrupted during shutdown?

#### Q23. How does `ExecutionWorker` interface apply the Strategy / Dependency Inversion principle?
- **Simple Answer:** `ExecutionService` depends on a simple `ExecutionWorker` interface rather than caring whether execution runs locally via Docker CLI or remotely via HTTP.
- **Technical Explanation:** Both `DockerExecutionService` and `RemoteExecutionWorkerClient` implement `ExecutionWorker` (`execute(...)` and `isAvailable()`). `ExecutionService.resolveWorker()` selects `RemoteExecutionWorkerClient` if `EXECUTION_WORKER_URL` is set, otherwise `DockerExecutionService`â€”making worker isolation swappable with zero controller or queue changes.
- **CodeAnywhere Example:** In unit tests or local standalone mode `EXECUTION_WORKER_URL` is blank (`local-docker`), while in Compose it switches seamlessly to `http://execution-worker:3002` (`remote-worker`).
- **Source File / Implementation:** [ExecutionWorker.java](../backend/src/main/java/com/codeanywhere/service/ExecutionWorker.java), [RemoteExecutionWorkerClient.java](../backend/src/main/java/com/codeanywhere/service/RemoteExecutionWorkerClient.java)
- **Follow-up Question:** How would adding a future gVisor VM worker fit into this design?

#### Q24. Why does `Spring Boot` use `ObjectProvider<JwtAuthenticationFilter>` in `SecurityConfig`?
- **Simple Answer:** Because the `worker` profile disables JWT services cleanly (`@Profile("!worker")`), `SecurityConfig` uses `ObjectProvider` so startup doesn't crash when the JWT filter bean isn't loaded.
- **Technical Explanation:** Injecting a direct `JwtAuthenticationFilter` dependency would fail bean wiring in worker mode. `ObjectProvider.getIfAvailable()` returns `null` cleanly when `!worker` is inactive, keeping `SecurityConfig` unified across profiles.
- **CodeAnywhere Example:** `WorkerControllerTest` runs with `@ActiveProfiles("worker")` cleanly without needing MySQL or `JwtService`.
- **Source File / Implementation:** [SecurityConfig.java](../backend/src/main/java/com/codeanywhere/config/SecurityConfig.java)
- **Follow-up Question:** Why keep `worker` security enabled (`X-Worker-Token`) even though `/internal/**` is `permitAll()` in `SecurityConfig`?

#### Q25. Explain HikariCP database connection pooling configuration in `application.yml`.
- **Simple Answer:** Creating a new MySQL connection on every API request is slow and exhausts DB RAM, so HikariCP keeps a small reusable pool of open connections ready.
- **Technical Explanation:** Configured with `maximum-pool-size: 15`, `minimum-idle: 2`, and `connection-timeout: 5000` (ms), preventing connection storms while failing fast (`5s`) instead of hanging Tomcat threads indefinitely if MySQL becomes unreachable.
- **CodeAnywhere Example:** Running concurrent login and project CRUD requests reuses the `15` Hikari connections smoothly under MySQL's connection cap (`max_connections`).
- **Source File / Implementation:** [application.yml](../backend/src/main/resources/application.yml)
- **Follow-up Question:** What happens if all 15 database connections are busy for more than 5 seconds?

---

### C. Authentication & Security (Q26â€“Q38)

#### Q26. Explain JWT (JSON Web Token) and why you chose stateless tokens.
- **Simple Answer:** A JWT is a digitally signed JSON string containing user ID, expiry, and issuer that the server sends on login; the client includes it in `Authorization: Bearer <token>` headers so the server trusts who is calling without storing session state in RAM.
- **Technical Explanation:** Tokens use HS256 (HMAC-SHA256) signed with `JWT_SECRET` (`>= 32` bytes), carrying `sub` (UUID user ID), `username`, `email`, `iss=codeanywhere`, `iat`, and `exp`. `SessionCreationPolicy.STATELESS` eliminates server-side HTTP sessions and makes API instances easy to scale horizontally.
- **CodeAnywhere Example:** `JwtService.generateToken` builds the compact token and `parseAndValidate` verifies signature, `issuer`, and expiration cleanly.
- **Source File / Implementation:** [JwtService.java](../backend/src/main/java/com/codeanywhere/security/JwtService.java)
- **Follow-up Question:** Why can't someone forge a token by decoding the Base64 payload and editing the `sub` user ID?

#### Q27. How is a JWT validated on every incoming API request?
- **Simple Answer:** A servlet filter reads the `Authorization: Bearer` header, checks the token's signature and expiration using the server secret, loads the user, and sets Spring Security's authenticated context for that single request.
- **Technical Explanation:** `JwtAuthenticationFilter` extends `OncePerRequestFilter`, extracts the token, calls `jwtService.parseAndValidate(token)`, loads `UserPrincipal` via `CustomUserDetailsService.loadUserById(userId)` (so deleted/missing users are still rejected), and sets `SecurityContextHolder`. Invalid tokens clear context so protected routes return JSON `401`.
- **CodeAnywhere Example:** Sending an expired or signature-tampered token to `/api/projects` hits `authenticationEntryPoint` (`401 UNAUTHORIZED`).
- **Source File / Implementation:** [JwtAuthenticationFilter.java](../backend/src/main/java/com/codeanywhere/security/JwtAuthenticationFilter.java)
- **Follow-up Question:** Why load the user via `userDetailsService.loadUserById` instead of trusting only JWT claims?

#### Q28. Why use BCrypt with work factor 12 for passwords instead of SHA-256?
- **Simple Answer:** SHA-256 is built to be ultra-fast so attackers with GPUs can brute-force billions of passwords per second. BCrypt is intentionally slow and automatically adds a random per-user salt.
- **Technical Explanation:** `BCryptPasswordEncoder(12)` performs $2^{12}$ key-expansion rounds and stores the algorithm prefix (`$2a$12$`), cost, and 128-bit salt inside the 60-character hash (`users.password_hash`), resisting rainbow tables and brute force even if the database leaks.
- **CodeAnywhere Example:** Registered accounts persist `$2a$12$...` hashes, verified directly via `psql` during database checks.
- **Source File / Implementation:** [SecurityConfig.java](../backend/src/main/java/com/codeanywhere/config/SecurityConfig.java), [AuthService.java](../backend/src/main/java/com/codeanywhere/service/AuthService.java)
- **Follow-up Question:** Why return the exact same `"Invalid credentials."` `401` message for wrong email and wrong password?

#### Q29. How do you prevent IDOR (Insecure Direct Object Reference) / cross-user project access?
- **Simple Answer:** Even if User B guesses User A's project UUID, every read, rename, delete, or file endpoint checks whether the logged-in user ID actually owns that project and rejects it with `403 Forbidden`.
- **Technical Explanation:** `ProjectController` never trusts an `ownerId` from JSON request bodies; it reads `principal.getId()` from the verified JWT. `ProjectService.verifyOwnership(project, ownerId)` checks `project.getOwner().getId().equals(ownerId)` before returning or modifying the project or any child `ProjectFile` (`findByIdAndProjectId`).
- **CodeAnywhere Example:** User B calling `GET /api/projects/{aliceProjectId}` or `DELETE /api/projects/{aliceProjectId}/files/{fileId}` receives HTTP `403 Forbidden`.
- **Source File / Implementation:** [ProjectService.java](../backend/src/main/java/com/codeanywhere/service/ProjectService.java)
- **Follow-up Question:** Why do we use UUIDs (`java.util.UUID`) instead of sequential auto-incrementing integer IDs (`1, 2, 3`)?

#### Q30. Why is CSRF disabled in `SecurityConfig` and why is that safe here?
- **Simple Answer:** CSRF exploits browsers automatically sending session cookies with cross-site requests. Since CodeAnywhere sends explicit `Authorization: Bearer` headers in JavaScript rather than browser cookies, another website cannot forge authenticated requests automatically.
- **Technical Explanation:** Stateless bearer-token authentication (`SessionCreationPolicy.STATELESS`) is immune to classic cookie-based CSRF, paired with explicit origin whitelisting in `CorsConfig` (`allowCredentials=false`) and opaque `sandbox="allow-scripts"` preview isolation so untrusted JSX cannot read parent `localStorage`.
- **CodeAnywhere Example:** Disabling CSRF prevents `403` errors on stateless REST `POST`/`PUT`/`DELETE` calls while maintaining strict bearer verification.
- **Source File / Implementation:** [SecurityConfig.java](../backend/src/main/java/com/codeanywhere/config/SecurityConfig.java)
- **Follow-up Question:** What would we have to turn back ON if we migrated JWT from `localStorage` into an `HttpOnly` cookie?

#### Q31. Explain how CORS is configured in CodeAnywhere.
- **Simple Answer:** CORS controls which frontend website domains are allowed to read responses from our backend API in a browser. We allow only explicitly configured URLs rather than `*`.
- **Technical Explanation:** `CorsConfig` reads comma-separated `CORS_ALLOWED_ORIGINS` (defaulting locally to `http://localhost:5173,http://127.0.0.1:5173` and required via `:?` in `docker-compose.prod.yml`), permitting only `GET, POST, PUT, DELETE, OPTIONS` and `Content-Type, Authorization`. Disallowed origins receive browser CORS rejections.
- **CodeAnywhere Example:** `ProdProfileSecurityTest` and integration tests verify allowed vs disallowed origin headers.
- **Source File / Implementation:** [CorsConfig.java](../backend/src/main/java/com/codeanywhere/config/CorsConfig.java), [docker-compose.prod.yml](../docker-compose.prod.yml)
- **Follow-up Question:** Does CORS protect an API against direct `curl` or Postman attacks? Why or why not?

#### Q32. How does `RateLimitFilter` stop IP spoofing and unbounded memory leaks?
- **Simple Answer:** Attackers often fake `X-Forwarded-For` headers or flood random IPs to crash an in-memory map. We only trust `X-Forwarded-For` from explicitly trusted proxy IPs, parse it from right to left, and evict old/excess entries.
- **Technical Explanation:** `RateLimitFilter.resolveClientIp` inspects `X-Forwarded-For` **only** if `request.getRemoteAddr()` matches `TRUSTED_PROXIES` (supporting CIDR/IP ranges), walking right-to-left (`hops.length - 1` down to `0`) to pick the first untrusted hop. Buckets use synchronized sliding-window timestamps capped by `maxTrackedBuckets=10,000` plus scheduled expiry cleanup (`bucketExpiryMs=300,000ms`), returning HTTP `429` with `X-RateLimit-Limit`, `X-RateLimit-Remaining`, and `Retry-After`.
- **CodeAnywhere Example:** Spoofing `X-Forwarded-For: 1.2.3.4` directly against the backend without matching `TRUSTED_PROXIES` still charges the attacker's actual socket `remoteAddr`.
- **Source File / Implementation:** [RateLimitFilter.java](../backend/src/main/java/com/codeanywhere/config/RateLimitFilter.java)
- **Follow-up Question:** Why walk `X-Forwarded-For` from **right to left** instead of reading the leftmost entry?

#### Q33. How do you prevent Path Traversal attacks when users name project files?
- **Simple Answer:** If a user enters `../../etc/passwd`, `ProjectService` rejects `..`, backslashes, and control characters before ever saving or mounting the file.
- **Technical Explanation:** `ProjectService.sanitizeFileName` and `sanitizeFilePath` trim whitespace, normalize `\` to `/`, strip leading `/`, and reject empty strings, `.`, `..`, `//`, or ISO control chars (`ExecutionValidationException` -> HTTP `400`). Additionally, `DockerExecutionService.prepareWorkspace` verifies `workDir.resolve(filename).normalize().startsWith(workDir)`.
- **CodeAnywhere Example:** Submitting `filePath: "../bad.txt"` to `/api/projects/{id}/files` fails validation with HTTP `400`.
- **Source File / Implementation:** [ProjectService.java](../backend/src/main/java/com/codeanywhere/service/ProjectService.java), [DockerExecutionService.java](../backend/src/main/java/com/codeanywhere/service/DockerExecutionService.java)
- **Follow-up Question:** Why check `.normalize().startsWith(...)` in `DockerExecutionService` too, even though `LanguageConfig.filename()` comes from our own registry?

#### Q34. How is `X-Worker-Token` validated and why use `MessageDigest.isEqual`?
- **Simple Answer:** `MessageDigest.isEqual` compares secret tokens in constant time so attackers can't guess characters one by one by measuring tiny timing differences.
- **Technical Explanation:** Standard `String.equals()` returns `false` on the very first mismatched character (timing side-channel). `WorkerController.isAuthorized` compares UTF-8 byte arrays via `MessageDigest.isEqual`, rejecting empty configured secrets or invalid tokens with HTTP `401` on `/internal/execute` and `/internal/health`.
- **CodeAnywhere Example:** Calling worker `:3002/internal/execute` without or with a wrong `X-Worker-Token` returns `401`.
- **Source File / Implementation:** [WorkerController.java](../backend/src/main/java/com/codeanywhere/controller/WorkerController.java)
- **Follow-up Question:** Why isn't `execution-worker` published on any host port in `docker-compose.prod.yml`?

#### Q35. How do you prevent Command Injection when launching Docker CLI commands?
- **Simple Answer:** We never build a shell command string like `"docker run ... " + userLang` and pass it to `sh -c`. Instead we pass exact separate arguments to Java `ProcessBuilder` and clear untrusted environment variables.
- **Technical Explanation:** `DockerCommandBuilder.buildRunCommand` returns an immutable `List<String>` where image names and run commands come solely from `LanguageService`'s server-side allowlist (never user input). `startProcess` clears `pb.environment()` and copies only `SAFE_ENV_KEYS`.
- **CodeAnywhere Example:** Passing `language: "python; rm -rf /"` fails `ExecutionValidator` (`UNSUPPORTED_LANGUAGE` HTTP `400`) before reaching Docker.
- **Source File / Implementation:** [DockerCommandBuilder.java](../backend/src/main/java/com/codeanywhere/util/DockerCommandBuilder.java)
- **Follow-up Question:** Even if container commands like `javac` use `sh -c` internally inside `LanguageService`, why is that safe?

#### Q36. How are React Preview XSS attacks mitigated?
- **Simple Answer:** User JSX runs inside an `<iframe sandbox="allow-scripts">` that lacks same-origin permissions, so malicious scripts inside the preview cannot read the user's JWT from `localStorage` or access the parent page DOM.
- **Technical Explanation:** Omitting `allow-same-origin` forces the iframe into a unique opaque (`null`) origin; `allow-top-navigation` and `allow-forms` are also absent. Additionally, `buildReactPreviewHtml` escapes `</script` and stores code in `<script type="text/plain">`, while runtime errors render using `element.textContent` rather than HTML interpolation.
- **CodeAnywhere Example:** Running `window.parent.localStorage` inside HTML preview throws `SecurityError`, verified live in browser tests.
- **Source File / Implementation:** [ideHelpers.js](../src/ideHelpers.js), [App.jsx](../src/App.jsx)
- **Follow-up Question:** Why keep `sandbox="allow-scripts"` WITHOUT `allow-same-origin` instead of both?

#### Q37. What security headers are applied across Spring Boot, Nginx, and Caddy?
- **Simple Answer:** Our stack adds `X-Content-Type-Options`, `X-Frame-Options`, `Referrer-Policy`, strict JSON CSP, `Permissions-Policy`, and `Strict-Transport-Security` (HSTS), while stripping `Server` banners.
- **Technical Explanation:** `SecurityConfig` configures `nosniff`, `DENY`, `no-referrer`, and locked-down API CSP (`script-src 'none'`, `frame-src 'none'` when Swagger is off). Nginx and Caddy add `HSTS: max-age=31536000; includeSubDomains; preload`, disable camera/mic/geo via `Permissions-Policy`, and remove `Server` headers.
- **CodeAnywhere Example:** `ProdProfileSecurityTest` asserts security headers and blocked `/swagger-ui.html` (`401`) in `prod` mode.
- **Source File / Implementation:** [SecurityConfig.java](../backend/src/main/java/com/codeanywhere/config/SecurityConfig.java), [nginx.conf](../nginx.conf), [Caddyfile](../Caddyfile)
- **Follow-up Question:** Why do we enforce HTTPS + HSTS at the Caddy edge instead of inside Spring Boot?

#### Q38. Why fail fast at startup if `JWT_SECRET` is missing or short?
- **Simple Answer:** Better to fail immediately at startup than accidentally boot a production server with a weak hardcoded fallback secret that anyone reading GitHub could forge tokens with.
- **Technical Explanation:** `JwtService.init()` (`@PostConstruct`) enforces `secret != null && !secret.isBlank()` and `keyBytes.length >= 32` for HMAC-SHA256. Similarly, Compose files use `:?` (`JWT_SECRET:?Set JWT_SECRET (>=32 chars)`).
- **CodeAnywhere Example:** Starting `docker compose up` without `.env` immediately aborts with an explicit secret error.
- **Source File / Implementation:** [JwtService.java](../backend/src/main/java/com/codeanywhere/security/JwtService.java)
- **Follow-up Question:** Why minimum `32` bytes specifically for HS256?

---

### D. Database, MySQL 8.4 & SQL (Q39–Q50)

#### Q39. Explain the CodeAnywhere database schema and entity relationships.
- **Simple Answer:** We have three main tables in MySQL 8.4: `users` owns zero or more `projects` (`1:N`), and each `project` contains zero or more `project_files` (`1:N`), linked by `BINARY(16)` UUID foreign keys.
- **Technical Explanation:** Defined in `db/migration/mysql/V1__init_schema.sql`: `users(id, username, email, password_hash, created_at, updated_at)`, `projects(id, name, description, owner_id, created_at, updated_at)`, and `project_files(id, project_id, file_name, file_path, content, created_at, updated_at)` on `ENGINE=InnoDB` with `ON DELETE CASCADE` foreign keys and indexed FK columns (`idx_projects_owner_id`, `idx_project_files_project_id`).
- **CodeAnywhere Example:** Deleting a user or project cascades cleanly in MySQL InnoDB to remove orphaned projects/files automatically.
- **Source File / Implementation:** [V1__init_schema.sql](../backend/src/main/resources/db/migration/mysql/V1__init_schema.sql)
- **Follow-up Question:** What does constraint `uq_project_file_path` prevent, and why is `utf8mb4_0900_as_cs` critical?

#### Q40. What is Flyway and why did you use it instead of Hibernate `ddl-auto: update`?
- **Simple Answer:** Flyway tracks versioned `.sql` migration scripts cleanly in a `flyway_schema_history` table so every database environment runs the exact same audited schema changes.
- **Technical Explanation:** `ddl-auto: update` can make unpredictable or unsafe table alterations in production and cannot handle complex data migrations or clean rollbacks. CodeAnywhere sets `spring.jpa.hibernate.ddl-auto: validate` and points `spring.flyway.locations` to `classpath:db/migration/mysql`, keeping legacy PostgreSQL `V1__init_schema.sql` untouched while letting Hibernate validate MySQL `BINARY(16)` (`@JdbcTypeCode(SqlTypes.BINARY)`) and `LONGTEXT` column definitions on startup.
- **CodeAnywhere Example:** On a fresh MySQL 8.4 container, Flyway automatically executes `db/migration/mysql/V1__init_schema.sql` (`success=1`) before JPA bootstraps.
- **Source File / Implementation:** [application.yml](../backend/src/main/resources/application.yml), [V1__init_schema.sql](../backend/src/main/resources/db/migration/mysql/V1__init_schema.sql)
- **Follow-up Question:** What happens if someone manually edits `V1__init_schema.sql` after Flyway has already applied it to production?

#### Q41. Why did you migrate from PostgreSQL to MySQL 8.4 LTS (and why relational DB over MongoDB)?
- **Simple Answer:** Users, projects, and files have clear relational ownership (`user -> projects -> files`) where strict foreign-key integrity, unique constraints, and ACID transactions fit naturally, and migrating to **MySQL 8.4 LTS** aligns with InnoDB production operational tooling while keeping identical API semantics.
- **Technical Explanation:** MySQL 8.4 LTS on `InnoDB` gives full ACID transactions, cascade foreign keys, compact 16-byte binary UUID primary/foreign keys (`BINARY(16)`), `DATETIME(6)` microsecond UTC storage, `LONGTEXT` for large files (`>64 KB`), and `utf8mb4_0900_as_cs` case-sensitive collation (keeping `src/Main.java` and `src/main.java` distinct while case-insensitive email/username queries use `UPPER()`). We also built an automated, verified data-migration utility (`scripts/migrate-postgres-to-mysql.py`).
- **CodeAnywhere Example:** Enforcing unique `(project_id, file_path)` at the DB level catches concurrent duplicate-file race conditions cleanly (`DataIntegrityViolationException` -> `409 CONFLICT`), while `src/Main.java` and `src/main.java` coexist safely under `utf8mb4_0900_as_cs`.
- **Source File / Implementation:** [GlobalExceptionHandler.java](../backend/src/main/java/com/codeanywhere/exception/GlobalExceptionHandler.java), [POSTGRES_TO_MYSQL_MIGRATION.md](./POSTGRES_TO_MYSQL_MIGRATION.md)
- **Follow-up Question:** What happens if you leave MySQL's default `utf8mb4_0900_ai_ci` collation when users save `Main.java` and `main.java` in the same project?

#### Q42. Why add explicit indexes (`idx_projects_owner_id`, `idx_project_files_project_id`) on foreign keys?
- **Simple Answer:** Even when InnoDB creates an internal index for foreign keys, explicit named indexes make loading a user's projects or a project's files predictable, self-documenting, and portable across Flyway/H2/SQL environments without full table scans.
- **Technical Explanation:** `findAllByOwnerIdOrderByUpdatedAtDesc` and `findWithFilesById` filter on `owner_id` and `project_id`; B-tree indexes (`idx_projects_owner_id`, `idx_project_files_project_id`) keep lookups logarithmic ($O(\log N)$) as projects grow.
- **CodeAnywhere Example:** Opening a project executes an indexed lookup on `project_files.project_id`.
- **Source File / Implementation:** [V1__init_schema.sql](../backend/src/main/resources/db/migration/mysql/V1__init_schema.sql)
- **Follow-up Question:** What is the cost of adding too many indexes on a write-heavy table?

#### Q43. How do you prevent SQL Injection in CodeAnywhere?
- **Simple Answer:** Spring Data JPA automatically uses parameterized prepared statements (`?` placeholders) rather than concatenating user inputs into SQL strings.
- **Technical Explanation:** Repository methods (`findByEmailIgnoreCase`, `findWithFilesById`, `existsByProjectIdAndFilePath`) bind user inputs cleanly as JDBC parameters, so even a project name containing `' OR '1'='1` is stored literally as text and cannot alter SQL syntax.
- **CodeAnywhere Example:** `UserRepository.findByEmailIgnoreCase` safely binds attacker input in login/registration.
- **Source File / Implementation:** `backend/src/main/java/com/codeanywhere/repository/*.java`
- **Follow-up Question:** Can SQL injection ever still happen in JPA if someone writes a custom `@Query`?

#### Q44. Explain `@EntityGraph` or `findWithFilesById` and the N+1 query problem.
- **Simple Answer:** Without eager loading, fetching 1 project and then looping over its files in Java could trigger 1 query for the project plus N extra queries for files; fetching them together avoids extra round trips.
- **Technical Explanation:** When opening a project (`getProject`), `projectRepository.findWithFilesById(projectId)` fetches the project and its `files` collection in a single joined query cleanly inside `@Transactional(readOnly = true)` (critical since `open-in-view` is `false`).
- **CodeAnywhere Example:** `listUserProjects` returns `ProjectDto.summary` (without files), while `getProject` calls `findWithFilesById` for `ProjectDto.detail`.
- **Source File / Implementation:** [ProjectService.java](../backend/src/main/java/com/codeanywhere/service/ProjectService.java)
- **Follow-up Question:** Why doesn't `listUserProjects` load all file contents for every project on login?

#### Q45. How is MySQL 8.4 isolated in `docker-compose.prod.yml`?
- **Simple Answer:** In production Compose, MySQL publishes **zero** ports (`3306`) to the host/internet, separates root (`MYSQL_ROOT_PASSWORD`) from the least-privilege application account (`MYSQL_USER=codeanywhere`), and sits on an internal-only Docker network accessible solely by the Spring Boot API container.
- **Technical Explanation:** `db-net` is marked `internal: true`. Neither `frontend`, `tls-proxy`, `execution-worker`, nor sandboxed user code containers attach to `db-net`, blocking lateral network access to MySQL even if a user program tries scanning `127.0.0.1:3306` or container IPs. Meanwhile, `SHOW GRANTS FOR 'codeanywhere'@'%'` grants only `codeanywhere.*` schema privileges, keeping admin/root credentials separate.
- **CodeAnywhere Example:** Verified live via MySQL user privilege audit and container network segmentation (`codeanywhere-mysql-prod` connected solely to `db-net` with no host ports).
- **Source File / Implementation:** [docker-compose.prod.yml](../docker-compose.prod.yml)
- **Follow-up Question:** Why was `127.0.0.1:3306:3306` bound only in dev `docker-compose.yml`?

#### Q46. How does your database backup and restore mechanism work?
- **Simple Answer:** `backup-db.sh` creates a compressed `mysqldump` gzip SQL archive (with `--hex-blob` for binary UUID safety), and `restore-db.sh` streams it cleanly back into the running MySQL container using the `MYSQL_PWD` environment variable so passwords never appear in `ps` output.
- **Technical Explanation:** `mysqldump --single-transaction --add-drop-table --routines --triggers --events --no-tablespaces --hex-blob --default-character-set=utf8mb4` takes a consistent non-blocking InnoDB snapshot. Passing `--hex-blob` is essential because `BINARY(16)` UUID bytes `>= 0x80` would otherwise corrupt into UTF-8 replacement characters (`U+FFFD` -> `ERROR 1062`) during text-stream restores. Data lives in named Docker volume `mysql_prod_data`.
- **CodeAnywhere Example:** Verified live on `codeanywhere-mysql-prod`: backed up `BackupVerifyProj` (`2,363` bytes compressed), deleted it (`DELETE /api/projects/{id}`), restored via `restore-db.sh`, and confirmed `GET /api/projects/{id}` returned `HTTP 200` with `BackupVerifyProj` and its `2` files intact (and surviving a `backend` restart).
- **Source File / Implementation:** [backup-db.sh](../scripts/backup-db.sh), [restore-db.sh](../scripts/restore-db.sh), [DATABASE_RECOVERY_TEST.md](./DATABASE_RECOVERY_TEST.md)
- **Follow-up Question:** What happened during initial backup/restore testing before adding `--hex-blob` to `mysqldump`?

#### Q47. Why use `DATETIME(6)` + JDBC `serverTimezone=UTC` (`hibernate.jdbc.time_zone: UTC`) in MySQL?
- **Simple Answer:** Storing timestamps in `UTC` with microsecond precision ensures created/updated times stay consistent across developer laptops, Docker containers, and cloud VMs without daylight-saving shifts.
- **Technical Explanation:** MySQL's legacy `TIMESTAMP` type wraps at year 2038 (`2038-01-19`) and implicitly binds `DEFAULT CURRENT_TIMESTAMP` behavior; `DATETIME(6)` combined with `serverTimezone=UTC` in the JDBC URL and `hibernate.jdbc.time_zone: UTC` cleanly persists `java.time.Instant` at microsecond precision beyond 2038.
- **CodeAnywhere Example:** `created_at` and `updated_at` use `DATETIME(6)` across `users`, `projects`, and `project_files`.
- **Source File / Implementation:** [V1__init_schema.sql](../backend/src/main/resources/db/migration/mysql/V1__init_schema.sql), [application.yml](../backend/src/main/resources/application.yml)
- **Follow-up Question:** What happens to MySQL data during `docker compose down` vs `docker compose down -v`?

#### Q48. How do you handle transaction rollback on database failures?
- **Simple Answer:** Methods annotated with `@Transactional` automatically roll back uncommitted writes if a runtime exception is thrown before completion.
- **Technical Explanation:** Spring's transaction proxy opens a MySQL InnoDB transaction and commits on normal return or rolls back on `RuntimeException`, ensuring failed operations never leave half-updated records.
- **CodeAnywhere Example:** Verified inside `MySqlTestcontainersIntegrationTest` (`TestTransaction.flagForRollback()`) and in `ProjectService.addFile` (`ConflictException` / `DataIntegrityViolationException`).
- **Source File / Implementation:** [ProjectService.java](../backend/src/main/java/com/codeanywhere/service/ProjectService.java), [MySqlTestcontainersIntegrationTest.java](../backend/src/test/java/com/codeanywhere/repository/MySqlTestcontainersIntegrationTest.java)
- **Follow-up Question:** By default in Spring, does `@Transactional` roll back on checked exceptions (`Exception`)?

#### Q49. How do you verify MySQL compatibility if unit tests use H2?
- **Simple Answer:** H2 in MySQL mode isn't 100% identical to real MySQL 8.4, so we also run a Testcontainers integration test against an actual `mysql:8.4` Docker container.
- **Technical Explanation:** `MySqlTestcontainersIntegrationTest` spins up an ephemeral `mysql:8.4` container (`--character-set-server=utf8mb4 --collation-server=utf8mb4_0900_as_cs`), applies Flyway `db/migration/mysql/V1__init_schema.sql`, and tests `BINARY(16)` UUIDs, `>120 KB` `LONGTEXT`, simultaneous `Main.java`/`main.java`, duplicate unique key rejection, rollback, and 4-thread concurrency, while fast unit/MockMvc tests use H2 (`MODE=MySQL`).
- **CodeAnywhere Example:** Running `mvn test` exercises both H2 suite tests and `MySqlTestcontainersIntegrationTest` (`66/66` passing).
- **Source File / Implementation:** [MySqlTestcontainersIntegrationTest.java](../backend/src/test/java/com/codeanywhere/repository/MySqlTestcontainersIntegrationTest.java), [application.yml](../backend/src/test/resources/application.yml)
- **Follow-up Question:** What MySQL column bug did our `TEXT` vs `LONGTEXT` schema check catch that PostgreSQL didn't have?

#### Q50. Why use `LONGTEXT` in MySQL and enforce `maxCodeBytes` / content guards in Java?
- **Simple Answer:** Standard MySQL `TEXT` silently caps at only `64 KB` (`65,535` bytes) — smaller than CodeAnywhere's `200 KB` file upload limit! Using `LONGTEXT` lifts the column limit safely while API validation stops anyone from uploading giant payloads.
- **Technical Explanation:** Both `ExecutionValidator` (`100 KB` execution code limit) and `ProjectFileRequest` (`@Size` / `200 KB` stored file limit) bound memory allocations cleanly in Java, while `ProjectFile.content` declares `columnDefinition = "LONGTEXT"` in `ProjectFile.java` and `V1__init_schema.sql` so valid `65 KB–200 KB` saved files succeed cleanly under `ddl-auto: validate`.
- **CodeAnywhere Example:** Uploading a `210,000`-byte file to `/api/projects/{id}/files` is rejected with `HTTP 400`, while a `120 KB` file saves cleanly into `LONGTEXT`.
- **Source File / Implementation:** [ProjectFile.java](../backend/src/main/java/com/codeanywhere/entity/ProjectFile.java), [ExecutionValidator.java](../backend/src/main/java/com/codeanywhere/util/ExecutionValidator.java)
- **Follow-up Question:** Why did `@JdbcTypeCode(SqlTypes.BINARY)` become important when keeping Hibernate `ddl-auto: validate` strict on both H2 (`MODE=MySQL`) and MySQL 8.4?

---

### E. Docker & Code Execution (Q51â€“Q65)

#### Q51. Why execute code inside Docker containers instead of calling `Runtime.exec("javac ...")` directly on the backend host?
- **Simple Answer:** Running untrusted user code directly on the backend host lets a single malicious line delete host files, read environment secrets (`GEMINI_API_KEY`, `JWT_SECRET`), or crash the Spring Boot JVM.
- **Technical Explanation:** Linux namespaces (PID, Mount, Network, User) and cgroups inside Docker isolate user processes from host processes, host networking, host filesystems, and application environment variables, while setting deterministic hard CPU/RAM/process caps.
- **CodeAnywhere Example:** Running Python code printing `os.environ` inside the sandbox prints only safe defaults (`HOME=/tmp`), with zero database or API keys.
- **Source File / Implementation:** [DockerCommandBuilder.java](../backend/src/main/java/com/codeanywhere/util/DockerCommandBuilder.java)
- **Follow-up Question:** What can still happen inside a container if you mount the host's `/var/run/docker.sock`?

#### Q52. Explain how the execution worker separates the Docker socket from the main API.
- **Simple Answer:** In production Compose, the public Spring Boot API container has **zero** access to Docker. It sends execution jobs over a private internal network (`execution-net`) with a shared secret token to a separate worker container that holds the Docker socket and zero DB/AI secrets.
- **Technical Explanation:** If an attacker exploited an HTTP bug in the public `backend` tier, they wouldn't find `/var/run/docker.sock` (`Mounts=[]`, `appuser`, `read_only`, `cap_drop=[ALL]`). Conversely, the `execution-worker` holds no MySQL credentials, `JWT_SECRET`, or `GEMINI_API_KEY`, and `/internal/execute` is unreachable from the internet.
- **CodeAnywhere Example:** `RemoteExecutionWorkerClient` sends `X-Worker-Token` to `http://execution-worker:3002/internal/execute` validated by `WorkerController`.
- **Source File / Implementation:** [docker-compose.prod.yml](../docker-compose.prod.yml), [WorkerController.java](../backend/src/main/java/com/codeanywhere/controller/WorkerController.java)
- **Follow-up Question:** Why does mounting `/var/run/docker.sock` on the worker still pose a host risk?

#### Q53. List and explain every security flag passed in `DockerCommandBuilder.buildRunCommand`.
- **Simple Answer:** We disable networking, limit RAM/CPU/processes/files, make the root filesystem read-only, run as non-root `65534:65534`, drop Linux capabilities, and prevent privilege escalation.
- **Technical Explanation:**
  - `--rm` + `--name=codeanywhere-<uuid>`: automatic cleanup & unique tracking.
  - `--network=none`: completely disables network interfaces (only loopback).
  - `--memory=128m --memory-swap=128m`: fixed 128 MB RAM, zero swap.
  - `--cpus=0.5`, `--pids-limit=64`, `--ulimit=nofile=512:512`: stops CPU hogs, fork bombs, and FD exhaustion.
  - `--read-only`, `--tmpfs=/tmp:size=32m,nosuid,nodev,exec,uid=65534,gid=65534`, `-v hostCodeDir:/code:ro`: immutable OS layers, read-only user code, tiny writable `/tmp` allowing compiled binaries (`exec`) without SUID/device nodes.
  - `--user=65534:65534`, `--cap-drop=ALL`, `--security-opt=no-new-privileges`, `--log-driver=none`.
- **CodeAnywhere Example:** Verified live in Python inside sandbox: writing to `/code` raised `OSError` and reading `/etc/shadow` raised `PermissionError`.
- **Source File / Implementation:** [DockerCommandBuilder.java](../backend/src/main/java/com/codeanywhere/util/DockerCommandBuilder.java)
- **Follow-up Question:** Why does `/tmp` have `exec` enabled while `nosuid` and `nodev` remain enforced?

#### Q54. Why set `--memory-swap` equal to `--memory` (`128m`)?
- **Simple Answer:** If `--memory-swap` is unset or larger than `--memory`, Docker lets a container overflow into disk swap memory and bypass the intended `128m` limit!
- **Technical Explanation:** In Docker, `--memory-swap` represents the total sum of RAM + Swap. Setting `--memory=128m --memory-swap=128m` sets available swap to $128 - 128 = 0$ MB, triggering an immediate cgroup OOM kill (exit code `137`) above 128 MB.
- **CodeAnywhere Example:** Tested memory-intensive programs cleanly terminate with OOM exit `137` without thrashing host swap.
- **Source File / Implementation:** [DockerCommandBuilder.java](../backend/src/main/java/com/codeanywhere/util/DockerCommandBuilder.java)
- **Follow-up Question:** How does the worker protect itself from Docker image/container log bloat?

#### Q55. How does timeout killing reliably clean up infinite loops (e.g., `while(true)`)?
- **Simple Answer:** After 10 seconds, Java's `process.waitFor(10s)` expires, sends `docker kill` to the named container, forcibly kills the CLI process, and removes any leftover workspace/container in a `finally` block.
- **Technical Explanation:** Notice why `destroyForcibly()` on `Process` alone isn't enough: killing the `docker run` CLI client on the host doesn't automatically kill the detached container inside the Docker daemon! Calling `docker kill codeanywhere-<uuid>` + `docker rm -f` in `cleanupWorkspace` guarantees zero zombie containers survive.
- **CodeAnywhere Example:** Running an infinite Python/Java loop returns `timedOut=true`, `errorType="TIMEOUT"`, and leaves `0` running containers (`docker ps -a`).
- **Source File / Implementation:** [DockerExecutionService.java](../backend/src/main/java/com/codeanywhere/service/DockerExecutionService.java)
- **Follow-up Question:** Why run `Thread.interrupted()` save/restore around `killContainer` and `cleanupWorkspace`?

#### Q56. Why does `cleanupWorkspace` clear and restore `Thread.interrupted()`?
- **Simple Answer:** If an execution request is cancelled, the thread's interrupt flag is set (`true`), which would cause `docker kill` or `Files.delete` commands inside `finally` to immediately fail before finishing cleanup!
- **Technical Explanation:** Saving `wasInterrupted = Thread.interrupted()` temporarily clears the flag so `killContainer` and `runQuickCommand(rm -f)` execute `waitFor` reliably, and `finally` re-sets `Thread.currentThread().interrupt()` so higher layers still know cancellation happened.
- **CodeAnywhere Example:** Tested via `DockerExecutionServiceTest` (`cancelsAndCleansContainerWhenThreadInterrupted`).
- **Source File / Implementation:** [DockerExecutionService.java](../backend/src/main/java/com/codeanywhere/service/DockerExecutionService.java)
- **Follow-up Question:** What else happens in `cleanupWorkspace` besides removing the container?

#### Q57. How does `hostCodeDir` (`DOCKER_HOST_TEMP_DIR`) solve Docker-in-Docker sibling volume mounting?
- **Simple Answer:** The worker itself runs inside a container talking to the host Docker daemon, so `-v <dir>:/code:ro` must use the **host's** path (`/tmp/codeanywhere-workspaces`), not an unknown path private to the worker container!
- **Technical Explanation:** Both `docker-compose.yml` and `docker-compose.prod.yml` bind-mount `/tmp/codeanywhere-workspaces:/tmp/codeanywhere-workspaces` into the worker and set `DOCKER_TEMP_DIR` + `DOCKER_HOST_TEMP_DIR` identically. `resolveHostCodeDir` resolves the host-visible path so sibling compiler containers launched by the host daemon find `/code/main.py` reliably.
- **CodeAnywhere Example:** Setting both env vars cleanly allows sibling container mounts on both Linux hosts and Docker Desktop.
- **Source File / Implementation:** [DockerExecutionService.java](../backend/src/main/java/com/codeanywhere/service/DockerExecutionService.java), [docker-compose.prod.yml](../docker-compose.prod.yml)
- **Follow-up Question:** Why write files with POSIX `0644` permissions (`FILE_PERMS`) and directories with `0755` (`DIR_PERMS`)?

#### Q58. How does TypeScript work without needing `tsc` / Node build overhead?
- **Simple Answer:** Instead of un-typechecked transpilation, TypeScript runs inside `denoland/deno:2.1.4` (`TS 5.6.2`), running `deno check --no-lock` first to catch real type errors and `deno run --no-remote` to execute safely.
- **Technical Explanation:** `LanguageService` sets `NO_COLOR=1 DENO_DIR=/tmp/deno` (because `--read-only` forbids writing Deno cache to root `/`, redirecting it to writable `/tmp/deno`) and passes `--allow-read=/code` so user TS code cannot access outside directories or network imports (`--no-remote`).
- **CodeAnywhere Example:** Writing `const x: number = "bad";` triggers `TS2322` (`COMPILATION_ERROR`) cleanly before runtime.
- **Source File / Implementation:** [LanguageService.java](../backend/src/main/java/com/codeanywhere/service/LanguageService.java)
- **Follow-up Question:** Why set `NO_COLOR=1` in Deno's command?

#### Q59. How does compiled language error detection (`COMPILATION_ERROR` vs `RUNTIME_ERROR`) work across Java, C++, C, Go, Rust, and TypeScript?
- **Simple Answer:** For compiled languages, our shell wrapper runs the compiler first redirecting output to `/tmp/cerr`; if compilation fails, it prefixes `"Compilation error:\n"` before exiting with code 1 so Java can tell compile errors apart from runtime crashes.
- **Technical Explanation:** `LanguageService.compileAndRun` outputs `Compilation error:\n` followed by `cat /tmp/cerr` if compile fails. In `ExecutionService.formatResponse`, detecting `COMPILE_ERR_MARKER` sets `errorType = "COMPILATION_ERROR"`; otherwise non-zero exit sets `errorType = "RUNTIME_ERROR"`.
- **CodeAnywhere Example:** Missing a semicolon in `Main.java` displays `COMPILATION_ERROR`, whereas `1 / 0` in Python displays `RUNTIME_ERROR`.
- **Source File / Implementation:** [LanguageService.java](../backend/src/main/java/com/codeanywhere/service/LanguageService.java), [ExecutionService.java](../backend/src/main/java/com/codeanywhere/service/ExecutionService.java)
- **Follow-up Question:** What special environment variables were needed for `Go 1.19` inside a `--read-only` `65534:65534` container?

#### Q60. How is `Go` configured to run cleanly inside `128m` RAM + `64` PIDs + `--read-only`?
- **Simple Answer:** Go tries to spawn many compiler threads and write build caches to `$HOME`, which crashes in tight `--read-only` PID-limited containersâ€”so we set `HOME=/tmp GOPATH=/tmp/go GOCACHE=/tmp/gocache GOMAXPROCS=1 go build -p 1`.
- **Technical Explanation:** Limiting Go's build parallelism (`-p 1`) and scheduler threads (`GOMAXPROCS=1`) keeps process/thread count well under `--pids-limit=64` and RSS under `128 MB`, while routing caches to `/tmp` complies with `--read-only`.
- **CodeAnywhere Example:** `go: 1.19.13` compiles and executes `Hello from Go!` with stdin in ~`1.1s` inside the tight sandbox.
- **Source File / Implementation:** [LanguageService.java](../backend/src/main/java/com/codeanywhere/service/LanguageService.java)
- **Follow-up Question:** Why does `docker run` add `-i` ONLY when `hasStdin` is true?

#### Q61. Why avoid pulling the same Docker image simultaneously across multiple requests?
- **Simple Answer:** If 5 users run Rust at the exact same second when the image isn't cached yet, 5 redundant `docker pull` downloads would fight each otherâ€”so we cache `pulledImages` in a set and lock per image name.
- **Technical Explanation:** `DockerExecutionService.ensureImage` maintains `pulledImages` (`ConcurrentHashMap.newKeySet()`) and `imagePullLocks` (`ConcurrentHashMap<String, Object>`). Only one thread inspects/pulls `rust:1.84-slim` while others for that image wait cleanly without blocking threads pulling *other* images like `python:3.11-slim`.
- **CodeAnywhere Example:** Verified in `DockerExecutionServiceTest` (`pullsImageOnlyOnceAcrossConcurrentInvocations`).
- **Source File / Implementation:** [DockerExecutionService.java](../backend/src/main/java/com/codeanywhere/service/DockerExecutionService.java)
- **Follow-up Question:** Should production servers wait for first user execution to pull compiler images?

#### Q62. How does output truncation protect backend memory and browser stability?
- **Simple Answer:** If a user prints an infinite loop of text (`while True: print("A"*1000)`), reading unlimited bytes into RAM could crash the Spring Boot worker with an `OutOfMemoryError`. So we cap both pipe reading and returned UTF-8 output at `64 KB`.
- **Technical Explanation:** `readStreamCapped` reads chunks up to `2 * maxOutputBytes` from container streams and discards further bytes cleanly without breaking the pipe; `truncateOutput` uses a `CharsetDecoder` (`CodingErrorAction.IGNORE`) at `65,536` bytes so multi-byte UTF-8 emojis are never sliced mid-character!
- **CodeAnywhere Example:** Truncated output appends `\n\n[Output truncated â€” exceeded maximum output size]`.
- **Source File / Implementation:** [DockerExecutionService.java](../backend/src/main/java/com/codeanywhere/service/DockerExecutionService.java)
- **Follow-up Question:** Why decode truncated bytes via `CharsetDecoder` instead of calling `new String(bytes, 0, maxBytes)`?

#### Q63. How does `PistonExecutionService` fallback work, and when is it strictly forbidden?
- **Simple Answer:** Piston is used **only** when Docker itself is offline/unavailable (`DockerUnavailableException`)â€”never when a user's code has a syntax error, runtime bug, timeout, or validation failure.
- **Technical Explanation:** In `ExecutionService.runWithFallback`, only `catch (DockerUnavailableException)` triggers `pistonExecutionService.execute(...)` when `pistonFallbackEnabled=true`. `ExecutionResponse.engine` tells the UI whether `"docker"` or `"piston"` ran the program (`ðŸ³ Docker` vs `â˜ï¸ Cloud (Piston)`).
- **CodeAnywhere Example:** Tested by stopping the execution worker (`DockerUnavailableException` -> Piston attempted) vs sending broken Python (`1/0` -> returns Docker `RUNTIME_ERROR` directly, never retries Piston).
- **Source File / Implementation:** [ExecutionService.java](../backend/src/main/java/com/codeanywhere/service/ExecutionService.java), [PistonExecutionService.java](../backend/src/main/java/com/codeanywhere/service/PistonExecutionService.java)
- **Follow-up Question:** Why does the public `emkc.org` Piston URL fail without `PISTON_API_KEY` or a self-hosted Piston instance?

#### Q64. How does `DockerExecutionService` avoid calling `docker info` on every single run?
- **Simple Answer:** Running `docker info` on every code execution adds unnecessary latency, so `assertDockerAvailable()` caches `dockerReady=true` for 5 seconds (`DOCKER_CHECK_TTL_MS = 5_000L`) and resets to `false` if any connectivity error occurs.
- **Technical Explanation:** Fast-path volatility checks `(now - lastDockerCheckMs) < 5_000L` cut daemon round trips during bursts while still catching daemon pauses (`isDaemonConnectivityFailure(stderr)`) cleanly.
- **CodeAnywhere Example:** Burst runs execute directly without 5s overhead, while stopping Docker marks `dockerReady = false` cleanly for health reporting and Piston fallback.
- **Source File / Implementation:** [DockerExecutionService.java](../backend/src/main/java/com/codeanywhere/service/DockerExecutionService.java)
- **Follow-up Question:** What if Docker pauses within that 5-second window right before a user clicks Run?

#### Q65. How do `maxTotalWaitMs` and `maxQueueWaitMs` stop requests from hanging forever?
- **Simple Answer:** If a request sits queued longer than `5 seconds` (`maxQueueWaitMs`) or waits past `queueWait + execTimeout + 5s`, `ExecutionService` cancels the task and returns a clean `504` timeout.
- **Technical Explanation:** Checked at two points: `future.get(maxTotalWaitMs, MILLISECONDS)` bounds Tomcat HTTP threads, and `waitedMs > maxQueueWaitMs` at task dequeue fails stale queued jobs immediately without wasting Docker container startups for impatient disconnected clients.
- **CodeAnywhere Example:** Exhausting queue wait raises `ExecutionTimeoutException` -> `GlobalExceptionHandler` HTTP `504`.
- **Source File / Implementation:** [ExecutionService.java](../backend/src/main/java/com/codeanywhere/service/ExecutionService.java)
- **Follow-up Question:** What happens if the user's browser closes the HTTP connection while execution is still running?

---

### F. React, Monaco & Frontend (Q66â€“Q77)

#### Q66. Why did you choose React 19 + Vite over plain HTML/JS or heavier meta-frameworks?
- **Simple Answer:** An IDE has complex interactive states (open tabs, active file, draft contents per file, sidebar panels, theme, auth modal, execution status) where React's declarative UI updates and Vite's fast HMR make development and production builds clean and tiny.
- **Technical Explanation:** `vite build` bundles the client into lightweight static files (`dist/assets/index-*.js` ~`265 kB` / `82 kB` gzip) served directly by Nginx without needing a Node SSR server in production. Dev proxies `/api` cleanly via `vite.config.js`.
- **CodeAnywhere Example:** Switching tabs or typing in Monaco updates dirty `*` badges without reloading the page.
- **Source File / Implementation:** [package.json](../package.json), [vite.config.js](../vite.config.js)
- **Follow-up Question:** Why separate utility functions into `src/ideHelpers.js`?

#### Q67. Why extract pure helper functions into `src/ideHelpers.js`?
- **Simple Answer:** Moving formatting and preview logic out of UI components keeps `App.jsx` cleaner and lets us test logic quickly with Node's built-in test runner without launching a browser!
- **Technical Explanation:** Pure functions (`inferLanguageFromFilename`, `buildRenamedFilePath`, `formatExecutionResult`, `buildReactPreviewHtml`) have zero DOM side effects, making deterministic assertions via `node --test src/ideHelpers.test.js` (`4/4` tests) fast and reliable.
- **CodeAnywhere Example:** `buildReactPreviewHtml` and `formatExecutionResult` are tested directly in `src/ideHelpers.test.js`.
- **Source File / Implementation:** [src/ideHelpers.js](../src/ideHelpers.js), [src/ideHelpers.test.js](../src/ideHelpers.test.js)
- **Follow-up Question:** What bug in `buildReactPreviewHtml` was caught during browser testing and covered by helpers?

#### Q68. How is Monaco Editor integrated and configured in React?
- **Simple Answer:** We use the `@monaco-editor/react` Editor componentâ€”the exact open-source editor core that powers VS Codeâ€”bound to the active file's language mode, theme, and code state.
- **Technical Explanation:** Configured with `automaticLayout: true` (resizes cleanly when panels toggle or viewport changes), `wordWrap: "on"`, `smoothScrolling: true`, `fontLigatures: true`, and controlled `value`/`onChange` handlers synced to React state and draft caches.
- **CodeAnywhere Example:** Renaming `app.js` to `calc.py` infers `.py` via `inferLanguageFromFilename`, immediately flipping Monaco's syntax highlighter to `python`.
- **Source File / Implementation:** [src/App.jsx](../src/App.jsx)
- **Follow-up Question:** Why keep Monaco's language property dynamically synced to file extensions?

#### Q69. How do you preserve unsaved edits when switching tabs and warn before losing work?
- **Simple Answer:** Whenever you click another file tab, the current editor text is saved into an in-memory `draftContents` dictionary keyed by file ID, marked dirty (`*`), and guarded on page unload with a `beforeunload` browser prompt.
- **Technical Explanation:** `selectProjectFile` and `handleAddFile` snapshot `draftContents[activeFile.id] = code` before switching `activeFile`. `dirtyFiles` tracks modified files (`hasUnsavedChanges = Object.values(dirtyFiles).some(Boolean)`), driving both `Save *` visual indicators, `window.confirm` on **Back Home**, and native `beforeunload`.
- **CodeAnywhere Example:** Editing `Main.java`, clicking `calc.py`, and switching back shows your unsaved Java edits intact.
- **Source File / Implementation:** [src/App.jsx](../src/App.jsx)
- **Follow-up Question:** What happens to `dirtyFiles[fileId]` when `handleSaveActiveFile` completes?

#### Q70. How does browser refresh restoration work (`sessionStorage` + `localStorage`)?
- **Simple Answer:** Your login JWT token stays in `localStorage`, and your active view, language, project ID, and open file ID sync to `sessionStorage`, so pressing `F5` re-authenticates via `/api/auth/me` and reloads the exact saved file!
- **Technical Explanation:** `saveSession` stores `{ view, langId, projectId, fileId }` cleanly in `sessionStorage` (`loadSavedSession` on mount). On mount, `useEffect` verifies the stored JWT via `GET /api/auth/me`; if `401`, `handleLogout` clears stale tokens cleanly; if valid, `EditorPage` calls `openProject(initialProjectId, initialFileId)`.
- **CodeAnywhere Example:** Refreshing after saving `AliceProj / Main.java` reopens `Main.java` directly in Monaco.
- **Source File / Implementation:** [src/App.jsx](../src/App.jsx)
- **Follow-up Question:** Why verify stored `localStorage` tokens via `/api/auth/me` on startup instead of blindly trusting them?

#### Q71. Explain keyboard shortcut handling (`Ctrl/Cmd+S` and `Ctrl/Cmd+Enter`).
- **Simple Answer:** A global `keydown` listener detects `Ctrl` (Windows/Linux) or `Cmd` (Mac) + `S` to save the active file or `Enter` to run code cleanly without refreshing/submitting forms.
- **Technical Explanation:** Registered with `e.preventDefault()` on `window` (`useEffect` cleanup prevents duplicate listeners) and `Escape` closes `AuthModal`. Save shortcut invokes `handleSaveActiveFile()`, Run shortcut triggers `handleRun()`.
- **CodeAnywhere Example:** Pressing `Ctrl+S` on a modified file removes the `*` badge cleanly.
- **Source File / Implementation:** [src/App.jsx](../src/App.jsx)
- **Follow-up Question:** Why always wrap global `addEventListener` inside `useEffect` with a `removeEventListener` cleanup?

#### Q72. How are execution errors, timeouts, and queue limits rendered clearly in the Output panel?
- **Simple Answer:** `formatExecutionResult` formats exit status, error messages, `[Error type: ...]` tags, and timing, while HTTP `400`, `401`, `429`, and `503` responses show specific human-friendly messages instead of crashing.
- **Technical Explanation:** `handleRun` uses `AbortSignal.timeout(30_000)` to avoid infinite client spinners, handles `401` by triggering session expiry, `429` for queue/rate-limit notices, `503 + dockerUnavailable` for execution outage, and sets `statusBadge` (`Idle`/`Running`/`Success`/`Timeout`/`Error`) + `execEngine` (`ðŸ³ Docker` vs `â˜ï¸ Cloud (Piston)`).
- **CodeAnywhere Example:** Timeout returns amber `Timeout` status; division by zero returns red `Error` + `RUNTIME_ERROR`.
- **Source File / Implementation:** [src/App.jsx](../src/App.jsx), [src/ideHelpers.js](../src/ideHelpers.js)
- **Follow-up Question:** Why separate `Error: Execution request timed out` (frontend `AbortSignal`) from backend `504`?

#### Q73. How does `React / HTML` preview support both React JSX components and raw HTML documents?
- **Simple Answer:** If your code starts with `<!DOCTYPE html>` or `<html>`, it renders as HTML directly; otherwise it strips ES imports/exports cleanly and compiles React JSX in the browser using `@babel/standalone`.
- **Technical Explanation:** `buildReactPreviewHtml` checks `/^<!doctype\s+html|^<html[\s>]/i`, else extracts `function App`/`const App` cleanly into a plain-text `<script id="user-jsx-source" type="text/plain">`, injects `React@18.3.1`, `ReactDOM@18.3.1`, and `Babel@7.26.4`, destructures common hooks (`useState`, `useEffect`, etc.), transforms JSX inside `try/catch`, and renders with `ReactDOM.createRoot`.
- **CodeAnywhere Example:** Pasting a counter component with `export default function App()` renders an interactive `Increment` button with `Count: 0`.
- **Source File / Implementation:** [src/ideHelpers.js](../src/ideHelpers.js)
- **Follow-up Question:** Why store user code inside `<script type="text/plain">` instead of embedding raw JSX directly inside a JavaScript template string?

#### Q74. Why re-mount the preview `<iframe>` using `previewNonce` (`key={previewNonce}`) on every Run?
- **Simple Answer:** Changing React's `key` forces a clean fresh iframe DOM, resetting old component state, timers, and DOM listeners cleanly on each Run click.
- **Technical Explanation:** Without incrementing `previewNonce` in `handleRun`, pressing Run with the same `srcDoc` or edited JSX could reuse stale iframe state or skip fresh execution cleanly.
- **CodeAnywhere Example:** Incrementing the counter to `Count: 2` and clicking **Run** cleanly resets it back to `Count: 0`.
- **Source File / Implementation:** [src/App.jsx](../src/App.jsx)
- **Follow-up Question:** What security attribute stops iframe code from accessing parent cookies/storage?

#### Q75. How did you handle responsive layout and accessibility in `src/App.jsx` and `src/index.css`?
- **Simple Answer:** Icon buttons use semantic `<button>` tags with clear `aria-label` and `title` text, keyboard focus outlines (`:focus-visible`) are visible, and mobile/tablet viewports collapse sidebars into slide-over drawers.
- **Technical Explanation:** Evaluated cleanly across desktop (`1280x800`), tablet (`768x1024`), and mobile (`375x812`) with zero clipped controls, accessible form inputs (`aria-label="New project name"`, `New file name`, `Rename project`), and `Escape` modal dismissal.
- **CodeAnywhere Example:** Clicking the collapse/sidebar icons toggles Explorer or AI Assistant smoothly on mobile widths.
- **Source File / Implementation:** [src/App.jsx](../src/App.jsx), [src/index.css](../src/index.css)
- **Follow-up Question:** Why use native `<button>` elements instead of clickable `<div onClick=...>` elements?

#### Q76. Explain React `useCallback` and `useMemo` usage in `EditorPage`.
- **Simple Answer:** They memoize callbacks (`handleRun`, `handleSaveActiveFile`, `openProject`) and computed values (`authHeaders`, `hasUnsavedChanges`) so effects and keyboard listeners don't detach/re-attach unnecessarily on every keystroke.
- **Technical Explanation:** Stabilizing `openProject` and `onSessionExpired` avoids infinite fetch loops inside the initial project-loading `useEffect` (`[authToken, initialProjectId, initialFileId, openProject, onSessionExpired]`), while keeping `Ctrl+S` / `Ctrl+Enter` bound to fresh closures.
- **CodeAnywhere Example:** Typing in Monaco updates `code` cleanly without re-fetching `/api/projects`.
- **Source File / Implementation:** [src/App.jsx](../src/App.jsx)
- **Follow-up Question:** Why include `lastError` in the `debug` AI call payload in `App.jsx`?

#### Q77. How does the `Docker` vs `Piston` badge appear in the UI?
- **Simple Answer:** After backend execution finishes, `formatExecutionResult` reads `data.engine` (`"docker"` or `"piston"`) so the UI displays either `ðŸ³ Docker` or `â˜ï¸ Cloud (Piston)`.
- **Technical Explanation:** This gives users full transparency into whether isolated local Docker or remote Piston executed their submission, clearing back to `null` when **Clear** is clicked or an execution error fails before reaching an engine.
- **CodeAnywhere Example:** Running Python shows `ðŸ³ Docker` cleanly beside `Success` and `Finished in 523ms`.
- **Source File / Implementation:** [src/App.jsx](../src/App.jsx), [src/ideHelpers.js](../src/ideHelpers.js)
- **Follow-up Question:** Why didn't we keep fake UI extensions or broken mock language cards from early templates?

---

### G. Gemini AI Integration (Q78â€“Q87)

#### Q78. Why did you integrate Google Gemini into CodeAnywhere?
- **Simple Answer:** Beginners often get cryptic compiler/runtime errors or want code reviews right next to their editorâ€”integrating AI lets them explain, debug (using the last observed runtime error), optimize, or generate unit tests seamlessly.
- **Technical Explanation:** Five task-specific endpoints (`/api/ai/chat`, `explain`, `debug`, `optimize`, `generate-tests`) send context-rich structured prompts pairing language, current code, user question, and `lastError` (when debugging).
- **CodeAnywhere Example:** Clicking **Debug** after a Python `ZeroDivisionError` sends both code and the exact captured error message to `GeminiService`.
- **Source File / Implementation:** [AiController.java](../backend/src/main/java/com/codeanywhere/controller/AiController.java), [GeminiService.java](../backend/src/main/java/com/codeanywhere/service/GeminiService.java)
- **Follow-up Question:** How is the `debug` prompt different from `chat`?

#### Q79. Why should the Gemini API key NEVER be kept in React / Vite frontend code?
- **Simple Answer:** Any secret compiled into React (`VITE_GEMINI_API_KEY`) is shipped in plain text to every visitor's browser DevTools, where anyone can steal it and rack up massive bills!
- **Technical Explanation:** `GeminiService` keeps `GEMINI_API_KEY` solely on the Spring Boot backend, sending it server-to-server over HTTPS in header `x-goog-api-key`. Even inside the server infrastructure, `DockerCommandBuilder` and Compose ensure execution containers and the worker tier never see `GEMINI_API_KEY`.
- **CodeAnywhere Example:** Verified via regex scans: `0` key occurrences in `dist/assets/*.js`, browser network requests, DOM, or execution containers.
- **Source File / Implementation:** [GeminiService.java](../backend/src/main/java/com/codeanywhere/service/GeminiService.java), [App.jsx](../src/App.jsx)
- **Follow-up Question:** How can you also stop unauthorized users from exhausting your backend's Gemini quota in production?

#### Q80. How does `GeminiService` construct structured prompts securely?
- **Simple Answer:** It picks a clear role instruction (`explain`, `debug`, `optimize`, `generate-tests`, or `chat`), checks strict byte caps first, and wraps the user's code and error output cleanly inside fenced Markdown blocks.
- **Technical Explanation:** `buildPrompt` switches on `action` to prepend domain-focused instructions, embeds `Language`, fenced ```` ```lang ```` code blocks, optional `Observed Error / Output`, and `User Request`, after enforcing `maxCodeBytes=102,400`, `maxPromptBytes=16,384`, and `maxErrorBytes=16,384`.
- **CodeAnywhere Example:** Live `/api/ai/generate-tests` on Python `sq(x)` returned structured `unittest` unit tests using `gemini-3.5-flash-lite`.
- **Source File / Implementation:** [GeminiService.java](../backend/src/main/java/com/codeanywhere/service/GeminiService.java)
- **Follow-up Question:** Why pass `temperature = 0.4` in `generationConfig`?

#### Q81. Why pass the Gemini API key in header `x-goog-api-key` rather than URL query parameter `?key=...`?
- **Simple Answer:** Putting secrets in URLs makes them accidentally appear in web server access logs, proxy logs, and exception messages containing URLs.
- **Technical Explanation:** `GeminiService` attaches `.header("x-goog-api-key", apiKey.trim())` via HTTPS, keeping logs (`log.warn("Gemini API returned HTTP {} for action={}", statusCode, action)`) completely free of URLs containing keys.
- **CodeAnywhere Example:** Checked container logs during both live and invalid-key tests: `0` keys or headers logged.
- **Source File / Implementation:** [GeminiService.java](../backend/src/main/java/com/codeanywhere/service/GeminiService.java)
- **Follow-up Question:** What else does `GeminiService` avoid logging besides the API key?

#### Q82. How does CodeAnywhere behave when `GEMINI_API_KEY` is missing or empty?
- **Simple Answer:** The backend does NOT crash at startupâ€”code execution, projects, and login still work normally, while AI calls cleanly return HTTP `503 Service Unavailable`.
- **Technical Explanation:** Keeping Gemini optional makes deployments resilient. Checking blank/placeholder keys inside `invokeGemini` throws `AiServiceException(503, "AI_NOT_CONFIGURED", ...)` immediately with zero wasted network calls.
- **CodeAnywhere Example:** Verified live via empty-key probe container returning HTTP `503`.
- **Source File / Implementation:** [GeminiService.java](../backend/src/main/java/com/codeanywhere/service/GeminiService.java)
- **Follow-up Question:** Why require an explicit JWT on `/api/ai/**` (`REQUIRE_AUTH_FOR_AI=true`) in production?

#### Q83. How does `GeminiService` handle rate limits (`429`), server errors (`5xx`), and timeouts?
- **Simple Answer:** It translates Google HTTP status codes and client exceptions into clean user-friendly JSON errors (`429` rate limit, `502` upstream error, `504` timeout) without leaking raw provider details.
- **Technical Explanation:** `HttpStatusCodeException` maps `429` -> `429 AI_RATE_LIMITED`, `401/403` -> `502 AI_AUTH_ERROR`, other `4xx/5xx` -> `502 AI_UPSTREAM_ERROR`. `RestClientException` calls `hasTimeoutCause(ex)` (`SocketTimeoutException` / `HttpTimeoutException` / `"timed out"`) -> `504 AI_TIMEOUT`, otherwise `502 AI_UNAVAILABLE`.
- **CodeAnywhere Example:** Verified live in prod Compose with stubbed `429`, `500`, `1500ms` timeout (`504`), and closed port (`502`).
- **Source File / Implementation:** [GeminiService.java](../backend/src/main/java/com/codeanywhere/service/GeminiService.java)
- **Follow-up Question:** What if Google returns HTTP `200` with an empty `candidates` array (e.g., safety filter)?

#### Q84. How are Gemini response sizes bounded?
- **Simple Answer:** To prevent multi-megabyte generated responses from blowing up backend memory or browser rendering, responses exceeding `64 KB` (`65,536` bytes) are truncated cleanly on UTF-8 boundaries.
- **Technical Explanation:** `truncateResponse(text)` decodes at most `maxResponseBytes` (`CharsetDecoder` with `CodingErrorAction.IGNORE` so characters aren't corrupted) and appends `[AI response truncated â€” exceeded maximum response size]`.
- **CodeAnywhere Example:** Covered deterministically by `GeminiServiceTest` (`handlesUpstreamTimeoutAndTruncatesOversizedResponse`).
- **Source File / Implementation:** [GeminiService.java](../backend/src/main/java/com/codeanywhere/service/GeminiService.java)
- **Follow-up Question:** Why also add `aiPerMinute=20` inside `RateLimitFilter` on top of Google's own rate limits?

#### Q85. What Gemini model is currently used and why isn't the model name hardcoded everywhere?
- **Simple Answer:** It currently uses `gemini-3.5-flash-lite` configured via `GEMINI_MODEL` in `application.yml`, so updating to a newer model later requires changing an env var instead of recompiling Java.
- **Technical Explanation:** `GeminiConfig` binds `${GEMINI_MODEL:gemini-3.5-flash-lite}`, which `GeminiService` injects dynamically into `.uri("/models/{model}:generateContent", model)`. When `gemini-2.5-flash` returned HTTP `404` for new users, switching cleanly via config + `ListModels` verified `gemini-3.5-flash-lite` immediately.
- **CodeAnywhere Example:** Changing `GEMINI_MODEL` in `.env` updates all 5 endpoints seamlessly.
- **Source File / Implementation:** [GeminiConfig.java](../backend/src/main/java/com/codeanywhere/config/GeminiConfig.java), [application.yml](../backend/src/main/resources/application.yml)
- **Follow-up Question:** How do you configure `geminiRestClient`'s connect and read timeouts?

#### Q86. How are `Gemini` unit tests isolated so `mvn test` doesn't require live API keys or spend quota?
- **Simple Answer:** `GeminiServiceTest` uses Spring's `MockRestServiceServer` to intercept `RestClient` HTTP calls in memory and simulate `200`, `429`, `500`, empty key, and `SocketTimeoutException` deterministically.
- **Technical Explanation:** `IntegrationTest`s mock `@MockBean GeminiService` while `GeminiServiceTest` tests real serialization, headers (`x-goog-api-key`), prompt assembly, truncation, and exception mapping cleanly offline (`6/6` tests), complemented by separate live integration checks when `GEMINI_API_KEY` is provided.
- **CodeAnywhere Example:** `mvn test` runs offline cleanly at `0` cost, while live prod verification confirmed real end-to-end Google connectivity (`574ms`).
- **Source File / Implementation:** [GeminiServiceTest.java](../backend/src/test/java/com/codeanywhere/service/GeminiServiceTest.java)
- **Follow-up Question:** What bug did `MockRestServiceServer` NOT catch that real live testing uncovered?

#### Q87. How do you ensure AI error testing doesn't accidentally expose `GEMINI_API_KEY` in production logs?
- **Simple Answer:** `GeminiService` only logs the action name and HTTP status code (`log.warn("Gemini API returned HTTP {} for action={}", statusCode, action)`)â€”never request headers, query strings, keys, or raw user code!
- **Technical Explanation:** Verified by scanning container logs during both live calls and invalid-key tests (`0` occurrences of Google API key prefixes or `x-goog-api-key`).
- **CodeAnywhere Example:** Failed invalid-key live test logged only `HTTP 400`, returning clean sanitized JSON `502` to the caller.
- **Source File / Implementation:** [GeminiService.java](../backend/src/main/java/com/codeanywhere/service/GeminiService.java)
- **Follow-up Question:** Why return generic `"Gemini AI service returned an upstream error (400)."` to the user rather than Google's raw error JSON body?

---

### H. Deployment & DevOps (Q88â€“Q97)

#### Q88. Explain Docker Compose and the difference between `docker-compose.yml` and `docker-compose.prod.yml`.
- **Simple Answer:** Docker Compose defines multi-container services, networks, volumes, and health checks in YAML. Our dev Compose exposes `:5173`/`:3001`/`:3306` for local debugging, while prod Compose locks down MySQL and backend internally, serves built static Vite files via Nginx, adds an optional Caddy HTTPS proxy, and runs the backend read-only as non-root.
- **Technical Explanation:** `docker-compose.prod.yml` splits `public-net`, `db-net` (`internal: true`), and `execution-net` (`internal: true`), uses multi-stage Docker builds (`Dockerfile.frontend` building Vite -> `nginx:1.27-alpine`, `backend/Dockerfile` building JAR -> `eclipse-temurin:21-jre-alpine`), removes MySQL/API/worker host ports, enables `prod` profile (`REQUIRE_AUTH_*=true`, `SWAGGER_ENABLED=false`), and adds `--profile https` with `caddy:2.8-alpine`.
- **CodeAnywhere Example:** `docker compose -f docker-compose.prod.yml --profile https up -d` starts the full 5-container encrypted stack cleanly.
- **Source File / Implementation:** [docker-compose.yml](../docker-compose.yml), [docker-compose.prod.yml](../docker-compose.prod.yml)
- **Follow-up Question:** What does `depends_on: condition: service_healthy` prevent at startup?

#### Q89. Explain the multi-stage Dockerfiles (`backend/Dockerfile` and `Dockerfile.frontend`).
- **Simple Answer:** Stage 1 builds the code using Maven or Node build tools, and Stage 2 copies **only** the final JAR or `dist/` HTML/CSS/JS bundle into a tiny runtime image (`JRE` or `Nginx`), dropping source code and compilers to shrink image size and attack surface.
- **Technical Explanation:** `backend/Dockerfile` caches dependencies first (`COPY pom.xml` -> `mvn dependency:go-offline`) before copying `src`, compiles `app.jar`, and runs as unprivileged `appuser:appgroup` on Alpine JRE 21 (`docker-cli` + `curl` included for worker/health).
- **CodeAnywhere Example:** Editing `GeminiService.java` rebuilds Layer 5+ cleanly in seconds without re-downloading Maven Central dependencies.
- **Source File / Implementation:** [backend/Dockerfile](../backend/Dockerfile), [Dockerfile.frontend](../Dockerfile.frontend)
- **Follow-up Question:** Why copy `pom.xml` before `COPY src` inside `backend/Dockerfile`?

#### Q90. What role does Nginx play in production Compose?
- **Simple Answer:** Nginx serves the compiled React UI (`dist/`) super fast and reverse-proxies `/api/*` requests cleanly to the Spring Boot backend on the internal Docker network, avoiding CORS complexity and keeping the backend hidden.
- **Technical Explanation:** [nginx.conf](../nginx.conf) serves `index.html` with SPA fallback (`try_files $uri $uri/ /index.html;` so browser routes work on refresh), forwards `/api/` to `http://backend:3001/api/` (`proxy_read_timeout 45s` covering 10s exec + 30s Gemini), and emits security headers.
- **CodeAnywhere Example:** Browsing `http://127.0.0.1:8080/api/health` hits Nginx, which forwards transparently to `backend:3001`.
- **Source File / Implementation:** [nginx.conf](../nginx.conf)
- **Follow-up Question:** Why set `proxy_read_timeout 45s` in `nginx.conf` instead of a short 5s timeout?

#### Q91. What is Caddy and how does HTTPS work in `Caddyfile`?
- **Simple Answer:** Caddy is a modern reverse proxy with automatic HTTPS. When given a real domain, it automatically fetches and renews free Let's Encrypt TLS certificates over ACME, redirects HTTP `:80` to HTTPS `:443`, and injects HSTS headers.
- **Technical Explanation:** `Caddyfile` terminates TLS on `{$SITE_ADDRESS:localhost}` (`tls-proxy` profile), proxies clean HTTP to `frontend:80`, adds `Strict-Transport-Security`, strips `-Server`, and persists ACME certificates in `caddy_data` volume so container redeploys don't hit Let's Encrypt rate limits.
- **CodeAnywhere Example:** Validated locally with `SITE_ADDRESS=localhost` (`HTTP 308` redirect + HSTS) and `caddy validate` for `editor.example.com`.
- **Source File / Implementation:** [Caddyfile](../Caddyfile), [docker-compose.prod.yml](../docker-compose.prod.yml)
- **Follow-up Question:** Why must `caddy_data` be a persistent Docker volume?

#### Q92. How would you deploy CodeAnywhere onto a real Ubuntu 24.04 cloud VPS (e.g., AWS EC2 / DigitalOcean)?
- **Simple Answer:** Provision an Ubuntu 24.04 VM (`2 vCPU / 4 GB RAM`), configure UFW firewall (open only SSH `22`, HTTP `80`, HTTPS `443`), point a domain DNS `A` record to the VM IP, generate cryptographic secrets in `.env`, pre-pull compiler images, and run `docker compose -f docker-compose.prod.yml --profile https up --build -d`.
- **Technical Explanation:** Ensure `TRUSTED_PROXIES` matches Docker's bridge CIDR (`172.16.0.0/12,10.0.0.0/8`), set exact `CORS_ALLOWED_ORIGINS=https://editor.example.com`, keep ports `3306`/`3001`/`3002`/`8080` unexposed (`127.0.0.1` only), and schedule daily `backup-db.sh` cron snapshots copied off-host. Complete steps are documented in our deployment runbook.
- **CodeAnywhere Example:** Full copy-paste Ubuntu 24.04 deployment, rollback, and firewall runbook exists ready to execute.
- **Source File / Implementation:** [CLOUD_DEPLOYMENT_UBUNTU_24.04.md](./CLOUD_DEPLOYMENT_UBUNTU_24.04.md), [.env.prod.example](../.env.prod.example)
- **Follow-up Question:** Why pre-pull all 9 compiler Docker images on the VPS before opening traffic?

#### Q93. How would you horizontally scale execution workers as traffic grows?
- **Simple Answer:** Since `execution-worker` is completely stateless and talks over HTTP (`X-Worker-Token`), we can spin up multiple dedicated Worker VMs behind an internal private load balancer on VPC and point `EXECUTION_WORKER_URL` to it!
- **Technical Explanation:** Moving `execution-worker` off the App VM solves both scalability and single-host socket security: each Worker VM runs only the worker profile + Docker/gVisor (`no DB/JWT/Gemini secrets`), strictly firewalled to `:3002` from the App VPC subnet (`maxConcurrent` tuned per VM vCPU/RAM).
- **CodeAnywhere Example:** The separate-worker-VM plan (`App VM` + `Worker VM`) works out of the box with zero Java code edits via `EXECUTION_WORKER_URL`.
- **Source File / Implementation:** [CLOUD_DEPLOYMENT_UBUNTU_24.04.md](./CLOUD_DEPLOYMENT_UBUNTU_24.04.md), [RemoteExecutionWorkerClient.java](../backend/src/main/java/com/codeanywhere/service/RemoteExecutionWorkerClient.java)
- **Follow-up Question:** If we also scaled `backend` to 3 replicas, what two stateful assumptions would break unless addressed?

#### Q94. How do you perform a zero-data-loss rolling update or rollback?
- **Simple Answer:** First take a fresh `backup-db.sh` snapshot, pull tested code (`git pull --ff-only`), run `docker compose ... up --build -d` (never `-v`!), and if something fails, check out the previous tag and redeploy (restoring the dump only if a breaking DB migration occurred).
- **Technical Explanation:** Because `mysql_prod_data` and `caddy_data` live in external persistent named Docker volumes, recreating `backend` or `frontend` containers preserves all users, projects, files, and TLS certificates.
- **CodeAnywhere Example:** Verified during staging persistence tests where `backend` recreation retained existing project/file rows cleanly.
- **Source File / Implementation:** [CLOUD_DEPLOYMENT_UBUNTU_24.04.md](./CLOUD_DEPLOYMENT_UBUNTU_24.04.md)
- **Follow-up Question:** Why is `docker compose down -v` dangerous in production?

#### Q95. Explain what happens with `TRUSTED_PROXIES` behind Caddy / Nginx (`172.16.0.0/12`).
- **Simple Answer:** Behind Nginx and Caddy in Docker, Spring Boot sees the container bridge IP (like `172.18.0.4`) as `remoteAddr`, not the user's real IPâ€”so trusting the internal Docker CIDR lets `RateLimitFilter` read the real client IP appended by Nginx/Caddy!
- **Technical Explanation:** Setting `TRUSTED_PROXIES=172.16.0.0/12,10.0.0.0/8` matches private Docker bridge networks cleanly so right-to-left XFF inspection extracts the true public caller IP rather than throttling every user under one proxy bucket.
- **CodeAnywhere Example:** Checked in `.env.prod.example` and tested via `RateLimitFilterTest`.
- **Source File / Implementation:** [RateLimitFilter.java](../backend/src/main/java/com/codeanywhere/config/RateLimitFilter.java), [.env.prod.example](../.env.prod.example)
- **Follow-up Question:** What breaks if you forget `TRUSTED_PROXIES` completely behind Nginx?

#### Q96. Why run `backend` with `read_only: true`, `cap_drop: [ALL]`, and `tmpfs: /tmp` in `docker-compose.prod.yml`?
- **Simple Answer:** It locks down the Spring Boot API container itself so even if an attacker exploited an app bug, they couldn't overwrite binaries or install tools on disk.
- **Technical Explanation:** Applying least privilege (`user: appuser`, `read_only: true`, `noexec,nosuid` on `/tmp` tmpfs, `cap_drop: [ALL]`, `no-new-privileges:true`) hardens the API service itself while allowing Tomcat/JVM temporary files inside `/tmp`.
- **CodeAnywhere Example:** Verified `codeanywhere-backend-prod` starts healthy under full read-only + zero capability restrictions.
- **Source File / Implementation:** [docker-compose.prod.yml](../docker-compose.prod.yml)
- **Follow-up Question:** Why does `tmpfs` on the API container have `noexec`, whereas compiler sandboxes need `exec`?

#### Q97. How do you ensure secrets never leak into Git repositories or Docker images?
- **Simple Answer:** All secrets live exclusively in `.env` files ignored by `.gitignore`, Docker Compose injects them at runtime via environment variables (not `COPY .env` in Dockerfiles), and `.dockerignore` excludes local files.
- **Technical Explanation:** `ARG`/`ENV` baking secrets into `Dockerfile` exposes them in image layers (`docker history`), so we inject runtime secrets solely via Compose environment sections, paired with regex secret scans across tracked files, `git diff`, and `dist/assets/*.js`.
- **CodeAnywhere Example:** Both `.env.prod.example` and `backend/.env.example` hold blank/placeholder values, while real `.env` stays outside Git (`GIT_VISIBLE_KEY_LEAKS=0`).
- **Source File / Implementation:** [.gitignore](../.gitignore), [backend/Dockerfile](../backend/Dockerfile)
- **Follow-up Question:** What if someone accidentally commits a key once and removes it in the next commit?

---

### I. Real Challenges & Debugging Stories (Q98â€“Q105)

#### Q98. Challenge 1: React Preview Iframe Went Blank on JSX Syntax Errors
- **Original Problem:** Typing broken JSX like `<broken>` in the `React / HTML` editor rendered a completely blank preview instead of displaying an error message.
- **Why It Happened:** Raw user JSX was interpolated directly inside a `<script type="text/babel">` / inline script block; when `@babel/standalone` threw a compile-time `SyntaxError` before runtime script execution, our inner runtime `try/catch` never ran!
- **How It Was Diagnosed:** Inspected browser preview output (`""` in `#root`) and examined how `buildReactPreviewHtml` injected user code into `iframe srcDoc`.
- **Solution Implemented:** Placed user source safely inside `<script id="user-jsx-source" type="text/plain">`, invoked `Babel.transform(...)` and `new Function(...)` explicitly inside `try/catch`, rendered errors safely with `element.textContent` inside `.preview-error`, and re-verified with 0 console errors.
- **What I Learned:** Never mix untrusted/broken code directly inside active `<script>` execution tagsâ€”isolate code as inert text first, transform programmatically inside `try/catch`, and use `textContent` for error UIs.
- **Source File / Implementation:** [src/ideHelpers.js](../src/ideHelpers.js)
- **Follow-up Question:** What about `</script>` inside a user's JSX string literal breaking the `<script type="text/plain">` tag?

#### Q99. Challenge 2: Live Gemini Returned HTTP `404` on `gemini-2.5-flash`
- **Original Problem:** Once a real `GEMINI_API_KEY` was configured, every live call to `/api/ai/*` returned HTTP `502` because Google upstream returned `404`.
- **Why It Happened:** Google retired `gemini-2.5-flash` for new keys (`"This model models/gemini-2.5-flash is no longer available to new users. Please update your code to use models/gemini-3.5-flash-lite..."`), which unit mocks (`MockRestServiceServer`) couldn't reveal!
- **How It Was Diagnosed:** Inspected backend container WARN logs (`Gemini API returned HTTP 404`), queried Google's `GET /v1beta/models` endpoint to discover active models, and confirmed `gemini-3.5-flash-lite` succeeded live.
- **Solution Implemented:** Updated `GEMINI_MODEL` default cleanly across `GeminiConfig`, `application.yml`, Compose files, `.env*example`, and tests to `gemini-3.5-flash-lite` and verified all 5 AI endpoints + browser UI returned `200 OK`.
- **What I Learned:** Mock tests verify code logic, not external API lifecyclesâ€”always smoke-test external model names against live provider discovery endpoints (`ListModels`) and keep model IDs environment-configurable.
- **Source File / Implementation:** [GeminiConfig.java](../backend/src/main/java/com/codeanywhere/config/GeminiConfig.java), [application.yml](../backend/src/main/resources/application.yml)
- **Follow-up Question:** Why shouldn't model names be hardcoded directly in `GeminiService.java`?

#### Q100. Challenge 3: Real Gemini Timeout Returned `502` Instead of `504`
- **Original Problem:** During live error-handling verification against a delayed HTTP stub (`1500ms` read timeout), Spring Boot returned HTTP `502` (`"Unable to reach Gemini AI service."`) instead of HTTP `504` (`AI_TIMEOUT`).
- **Why It Happened:** `GeminiServiceTest` had mocked `ResourceAccessException(SocketTimeoutException)` directly, so it passed; however, Spring Boot's real `RestClient` caught a `RestClientException` wrapping the timeout outside `ResourceAccessException`, hitting our generic `catch (RestClientException ex)` block which didn't call `hasTimeoutCause(ex)`!
- **How It Was Diagnosed:** Checked container logs (`WARN GeminiService: Gemini API client error` right after `1635ms` elapsed) and compared `catch (ResourceAccessException)` vs `catch (RestClientException)` in `GeminiService.java`.
- **Solution Implemented:** Unified `catch (RestClientException ex)` cleanly to invoke `hasTimeoutCause(ex)` (checking `SocketTimeoutException`, `HttpTimeoutException`, and `"timed out"`), added a `RestClientException` timeout regression test in `GeminiServiceTest`, and re-verified HTTP `504` cleanly against the live timeout stub.
- **What I Learned:** Always verify exception hierarchies with real HTTP clients, not only injected mock exceptions, and avoid duplicate catch blocks that diverge in behavior.
- **Source File / Implementation:** [GeminiService.java](../backend/src/main/java/com/codeanywhere/service/GeminiService.java), [GeminiServiceTest.java](../backend/src/test/java/com/codeanywhere/service/GeminiServiceTest.java)
- **Follow-up Question:** Why keep `ResourceAccessException` logging slightly different (`unreachable` vs `client error`) while still sharing `hasTimeoutCause`?

#### Q101. Challenge 4: Compose Frontend Container Crashed With `sh: vite: not found`
- **Original Problem:** Running `docker compose up` in dev started MySQL, Worker, and Backend, but `codeanywhere-frontend` exited with `sh: vite: not found`.
- **Why It Happened:** `docker-compose.yml` mounted an anonymous Docker volume at `/app/node_modules`, so checking `if [ ! -d node_modules ]; then npm install; fi` saw the empty mounted directory existed and skipped `npm install`!
- **How It Was Diagnosed:** Inspected `docker logs codeanywhere-frontend` and spotted the empty volume directory vs `[ ! -d node_modules ]` check.
- **Solution Implemented:** Changed the startup guard to `if [ ! -x node_modules/.bin/vite ]; then npm ci || npm install; fi` so an empty mounted volume automatically installs dependencies and launches Vite cleanly on `:5173`.
- **What I Learned:** Empty Docker volumes create mountpoint directories automatically; startup checks must test for a real executable artifact (`node_modules/.bin/vite`), not directory existence.
- **Source File / Implementation:** [docker-compose.yml](../docker-compose.yml)
- **Follow-up Question:** Why mount `/app/node_modules` as a container volume in dev Compose at all?

#### Q102. Challenge 5: Running Go, Deno TypeScript, and Compilers Inside `--read-only` + Tight PIDs
- **Original Problem:** Compiled languages like Go (`go build`), Deno (`deno check/run`), and C++/Rust fail inside a `--read-only --user=65534:65534` container if they try writing caches or binaries to `/` or `$HOME`, or spawn excessive OS threads hitting `--pids-limit=64`.
- **Why It Happened:** By default Go writes `GOCACHE`/`GOPATH` to `/root` or `HOME` and spawns parallel compiler processes; Deno attempts to write lockfiles/caches to `$DENO_DIR` and read network imports; `--tmpfs` without `exec` blocks executing compiled `/tmp/prog`!
- **How It Was Diagnosed:** Tested each of the 10 runtimes live against hardened container flags and inspected stderr behavior.
- **Solution Implemented:** Configured `--tmpfs=/tmp:size=32m,nosuid,nodev,exec,uid=65534,gid=65534`, set `-e HOME=/tmp`, scoped Go (`HOME=/tmp GOPATH=/tmp/go GOCACHE=/tmp/gocache GOMAXPROCS=1 go build -p 1 -o /tmp/prog`), scoped Deno (`NO_COLOR=1 DENO_DIR=/tmp/deno deno check --no-lock` -> `deno run --no-remote`), and verified all 10 runtimes pass cleanly.
- **What I Learned:** Strict container hardening requires testing every real runtime (not just Python!) because compilers allocate temporary directories, caches, threads, and executable pages very differently.
- **Source File / Implementation:** [LanguageService.java](../backend/src/main/java/com/codeanywhere/service/LanguageService.java), [DockerCommandBuilder.java](../backend/src/main/java/com/codeanywhere/util/DockerCommandBuilder.java)
- **Follow-up Question:** How do you prevent compiled binaries in `/tmp` from containing SUID privilege escalation?

#### Q103. Challenge 6: Public Piston Fallback Returned `HTTP 401` Since Feb 2026
- **Original Problem:** Testing offline-Docker fallback against the default public `emkc.org/api/v2/piston/execute` URL returned `HTTP 401 Unauthorized` without a key, breaking fallback silently if unmonitored.
- **Why It Happened:** The public Piston instance restricted unauthenticated requests behind authorization/whitelisting.
- **How It Was Diagnosed:** Tested real worker-outage behavior against `emkc.org` (`HTTP 401`) and inspected `PistonExecutionService` error logs.
- **Solution Implemented:** Added explicit `401/403` warning diagnostics instructing admins to configure `PISTON_API_KEY` or a self-hosted `PISTON_API_URL`, mapped upstream failure cleanly to `PistonUnavailableException` -> HTTP `503 DOCKER_UNAVAILABLE` (`dockerUnavailable: true`) so frontend surfaces a clear message, and documented it honestly rather than pretending public `emkc.org` works unauthenticated.
- **What I Learned:** Never silently fall back or trust unauthenticated public third-party APIs; handle auth rejections explicitly and make fallback URLs/keys configurable.
- **Source File / Implementation:** [PistonExecutionService.java](../backend/src/main/java/com/codeanywhere/service/PistonExecutionService.java)
- **Follow-up Question:** What if the code fails due to a user syntax error while Docker IS healthyâ€”does CodeAnywhere fall back to Piston?

#### Q104. Challenge 7: Rate-Limit IP Spoofing & Unbounded `ConcurrentHashMap`
- **Original Problem:** Reading `X-Forwarded-For` directly allowed any caller to spoof `"X-Forwarded-For: 1.2.3.4"` per request to bypass rate limits indefinitely while filling up the JVM heap with infinite map entries.
- **Why It Happened:** Naive header trusting without proxy validation and lack of bucket eviction.
- **How It Was Diagnosed:** Audited `RateLimitFilter` against OWASP IP-spoofing and memory-exhaustion scenarios.
- **Solution Implemented:** Restricted XFF parsing to `remoteAddr` matching `TRUSTED_PROXIES` (right-to-left hop resolution), capped total entries at `maxTrackedBuckets=10,000` with batch LRU-style fallback eviction (`ensureCapacity`), added daemon scheduled expiry eviction (`evictExpiredBuckets`), and exempted internal worker traffic (`workerMode && path.startsWith("/internal/")`).
- **What I Learned:** Trust HTTP forwarding headers ONLY from known reverse proxies, and every in-memory cache/rate-limiter MUST have both TTL eviction and a hard size ceiling.
- **Source File / Implementation:** [RateLimitFilter.java](../backend/src/main/java/com/codeanywhere/config/RateLimitFilter.java)
- **Follow-up Question:** Why skip `RateLimitFilter` for `/internal/**` when `workerMode=true`?

#### Q105. Challenge 8: Inter-Container Communication Fails on Single `internal: true` Bridge
- **Original Problem:** During error testing, launching an isolated test backend attached **only** to `db-net` (`internal: true`) prevented both host port mapping ingress and external Google API calls.
- **Why It Happened:** Docker networks flagged `internal: true` deliberately drop external routing and host ingress (`db-net` & `execution-net`).
- **How It Was Diagnosed:** Verified that only containers attached to `public-net` + `db-net` (matching `docker-compose.prod.yml`'s `backend` topology) can talk to both MySQL (`db-net`) and external APIs/Nginx (`public-net`), while `mysql` (`db-net` only) and `execution-worker` (`execution-net` only) stay completely boxed in!
- **Solution Implemented:** Kept `docker-compose.prod.yml`'s multi-network segmentation strict (`frontend` -> `public-net`; `backend` -> `public-net, db-net, execution-net`; `mysql` -> `db-net`; `execution-worker` -> `execution-net`) and documented the topology in `FINAL_ARCHITECTURE_REVIEW.md`.
- **What I Learned:** Network segmentation in Docker Compose isn't just decorativeâ€”`internal: true` physically enforces network boundaries, and verifying it directly confirms defense-in-depth actually works.
- **Source File / Implementation:** [docker-compose.prod.yml](../docker-compose.prod.yml), [FINAL_ARCHITECTURE_REVIEW.md](./FINAL_ARCHITECTURE_REVIEW.md)
- **Follow-up Question:** How can `execution-worker` pull a missing compiler image from Docker Hub if `execution-worker` is on `execution-net` (`internal: true`)? *(Hint: The host's Docker daemon pulls images on behalf of the CLI over `/var/run/docker.sock`, NOT inside `execution-worker` itselfâ€”another reason to isolate the worker onto its own Worker VM for multi-tenant public launches!)*

---

## 8. 10 Difficult & Scenario-Based Interview Questions

### 1. "Why should we use CodeAnywhere instead of VS Code?"
- **Honest Framing:** *"CodeAnywhere isn't trying to replace a full local desktop IDE like VS Code for million-line enterprise monorepos. VS Code requires installing language toolchains locally (JDK 21, Rust `rustc`, Deno, GCC, Python) and keeping laptop hardware provisioned. CodeAnywhere solves zero-install instant accessibility in any browser — for coding practice, quick snippets, multi-file coursework demos, and live React prototyping — pairing pinned server sandboxes, persistent MySQL projects, and context-aware Gemini debugging."*

### 2. "What happens if 100 users click Run at the exact same second?"
- **Real Behavior (`RateLimitFilter` + `ExecutionService`):**
  1. Requests arriving from **1 IP** hit `RateLimitFilter` after `15` calls/min (`HTTP 429` + `Retry-After`).
  2. Requests across **100 distinct IPs** pass `RateLimitFilter` and enter `ExecutionService`'s bounded `ThreadPoolExecutor` (`core=max=5` concurrent workers, `ArrayBlockingQueue(20)`).
  3. **`5`** execute immediately in Docker, **`20`** wait in the queue (`maxQueueWaitMs=5000ms`), and the remaining **`75`** hit `AbortPolicy` immediately and receive **`HTTP 429 QUEUE_FULL`** without crashing the JVM with OOM/unlimited threads.
  4. Any queued task waiting longer than `5000ms` fails fast on dequeue with **`HTTP 504`** (`ExecutionTimeoutException`), preventing wasted CPU on stale jobs.

### 3. "How do you prevent malicious code execution (fork bombs, crypto miners, network scanners)?"
- **Real Controls (`DockerCommandBuilder`):**
  - **Fork bombs (`:(){ :|:& };:`):** Stopped by `--pids-limit=64`.
  - **Memory exhaustion:** Stopped by `--memory=128m --memory-swap=128m` (OOM kill exit `137`).
  - **Crypto miners / CPU hogs:** Throttled by `--cpus=0.5` and terminated at `10,000ms` by `docker kill` + `destroyForcibly`.
  - **Network scanning / data exfiltration:** Blocked completely by `--network=none`.
  - **Host filesystem tampering / SUID escalation:** Blocked by `--read-only`, `-v ...:/code:ro`, `--tmpfs=...nosuid,nodev`, `--user=65534:65534`, `--cap-drop=ALL`, `--security-opt=no-new-privileges`, and stripped container `env`.
  - **Browser XSS / JWT theft (React preview):** Blocked by `<iframe sandbox="allow-scripts">` (no `allow-same-origin`).

### 4. "Is your application completely secure?"
- **Honest Answer:** *"No system is 100% immune, and I should be completely transparent about our boundary. CodeAnywhere implements strong defense-in-depth at the web, auth, API, database, and container-flag layers, and the public-facing backend has zero Docker socket access (`Mounts=[]`). **However**, on our single-host Compose deployment, `execution-worker` still mounts `/var/run/docker.sock`. Because sharing a single Linux kernel and Docker daemon socket on the same host as MySQL creates residual container-escape risk, I classify the current single-host setup as **ready for local demonstration and restricted trusted-tester deployment**, not unrestricted anonymous public multi-tenant execution."*

### 5. "What are the limitations of your current Docker architecture?"
1. **Single-host Docker socket on `execution-worker`:** Kernel/runc escapes inside a worker container could affect the host VM; public multi-tenant SaaS requires isolating workers onto separate VMs running **rootless Docker**, **gVisor (`runsc`)**, or **Firecracker microVMs** (hardware virtualization boundaries).
2. **Cold start latency:** Compiled languages like Java (`javac` ~`2â€“3s`) and Rust (`rustc` ~`1.7s`) pay container boot + compilation latency per run compared to warm pre-forked microVMs.
3. **Ephemeral stateless containers:** No interactive pseudo-TTY REPL/streaming terminal over WebSockets (`stdin` is sent upfront before execution).

### 6. "What happens if `execution-worker` crashes?"
- **Real Behavior:**
  - `RemoteExecutionWorkerClient` times out cleanly on `3s` connect / `timeoutMs+10s` read (or receives connection refused) and throws `DockerUnavailableException`.
  - Notice `ExecutionService` **never** crashes the Spring Boot API tier! Instead, `ExecutionService` checks `pistonFallbackEnabled`: if configured with a reachable Piston service (`PISTON_API_URL` + key), it executes via Piston (`engine="piston"`); if Piston is also unavailable/unauthorized, `GlobalExceptionHandler` returns `HTTP 503 DOCKER_UNAVAILABLE` (`dockerUnavailable: true`) and React shows a clear outage banner while Auth, Projects, File editing, Gemini AI, and React Preview stay 100% operational. In Docker Compose, `restart: always`/`unless-stopped` + `/internal/health` automatically restarts the crashed worker.

### 7. "How would you evolve this architecture to support millions of users?"
1. **Stateless Execution Fleet:** Move `execution-worker` onto dedicated Autoscaling Worker VMs using **Firecracker microVMs** or **gVisor** (eliminating shared host socket + strong VM isolation), fronted by an internal message queue (RabbitMQ/SQS/Kafka) instead of synchronous HTTP RPC for burst absorption, plus warm container pools.
2. **Distributed Rate Limiting & Auth:** Replace in-memory `ConcurrentHashMap` in `RateLimitFilter` with **Redis** (`INCR`/`ZSET` Lua scripts) across load-balanced Spring Boot replicas, and add short-lived access tokens + refresh token rotation (`HttpOnly; Secure; SameSite=Strict` cookies).
3. **Database & Object Storage:** Move large workspace files to **S3 / MinIO** while keeping metadata indexed in MySQL 8.4 with read replicas + connection routing (**ProxySQL** / MySQL Router) and automated binary-log Point-in-Time Recovery (PITR).
4. **CDN & Self-Hosted Web Assets:** Serve Vite static assets from a global CDN, self-hosting pinned `react`/`babel` UMD bundles with Subresource Integrity (`SRI`) hashes.

### 8. "What happens if Google Gemini becomes unavailable, rate-limited, or unconfigured?"
- Core IDE workflows (editing, saving, Docker execution, React preview) continue with zero degradation (`GeminiConfig` has zero startup fail-fast requirement).
- If `GEMINI_API_KEY` is unset -> `HTTP 503 AI_NOT_CONFIGURED`.
- If Google returns `429` -> `HTTP 429 AI_RATE_LIMITED`.
- If Google times out past `30s` -> `HTTP 504 AI_TIMEOUT` (`SocketTimeoutException` / `HttpTimeoutException`).
- If Google returns `5xx` or is unreachable -> `HTTP 502` (`AI_UPSTREAM_ERROR` / `AI_UNAVAILABLE`). No API key or raw stack trace leaves the backend, verified live.

### 9. "What would you improve if you had another month?"
1. Move `execution-worker` to a dedicated VPC VM using **gVisor (`runsc`)** or **Firecracker** so arbitrary anonymous public execution becomes safe.
2. Add **WebSocket streaming I/O** (`xterm.js`) so long interactive programs stream line-by-line output and interactive prompts cleanly.
3. Back `RateLimitFilter` with **Redis** and move JWTs into `HttpOnly; SameSite=Strict` cookies with refresh-token revocation.
4. Add **multi-file compilation** per project (compiling multiple `.java` classes or `.cpp`/`.h` files from the MySQL workspace together instead of only the active file).
5. Provision a real Ubuntu 24.04 VPS + domain DNS to verify public Let's Encrypt issuance and automated off-host WAL/cron backups.

### 10. "What was the most difficult technical bug or problem you diagnosed and solved?"
- Pick either **Bug A (Real Timeout Bug Caught Beyond Unit Mocks)** or **Bug B (React Preview Iframe Blank on JSX `SyntaxError`)**:
  - **Best Backend Story:** *"During live Gemini verification, all mocked tests in `GeminiServiceTest` passed (`5/5`), yet when I tested a real 1.5s read timeout against a delayed HTTP stub, Spring Boot returned HTTP `502` instead of `504`! Inspecting container logs showed `RestClient` wrapped the timeout in a non-`ResourceAccessException` subclass of `RestClientException`, bypassing our `hasTimeoutCause(ex)` check. Unifying exception handling in `catch (RestClientException ex)` cleanly restored proper `504 AI_TIMEOUT` responses and proved why testing real wire behavior catches blind spots that unit mocks miss."*

---

## 9. Important Terminology & Final Revision Cheat Sheet

| Term | Concise Definition & Where Used in CodeAnywhere |
|---|---|
| **Cgroups (Control Groups)** | Linux kernel mechanism bounding memory (`--memory=128m`), swap (`--memory-swap=128m`), CPU (`--cpus=0.5`), and PIDs (`--pids-limit=64`) per execution container. |
| **Linux Namespaces** | Kernel isolation giving each container its own PID tree, mount table, user UID/GID (`65534:65534`), and empty network stack (`--network=none`). |
| **Opaque Origin Sandbox** | `<iframe sandbox="allow-scripts">` omitting `allow-same-origin` so React preview JSX runs JavaScript without reading parent `localStorage` tokens (`SecurityError`). |
| **HS256 JWT** | Symmetric HMAC-SHA256 signed token (`JwtService`, `jjwt 0.12.6`) requiring `>= 32`-byte `JWT_SECRET` checked at `@PostConstruct`. |
| **BCrypt (Cost 12)** | Adaptive password hashing (`BCryptPasswordEncoder(12)`) storing per-user salt and $2^{12}$ rounds to defeat GPU brute-force attacks. |
| **Constant-Time Compare** | Comparing secret byte arrays via `MessageDigest.isEqual` (`WorkerController`) to prevent timing side-channel leaks on `X-Worker-Token`. |
| **IDOR** | Accessing another user's resource by ID; defeated via `project.getOwner().getId().equals(ownerId)` in `ProjectService` (`403 Forbidden`). |
| **Flyway Migration** | Immutable versioned SQL history (`db/migration/mysql/V1__init_schema.sql` + `flyway_schema_history`) enforcing exact schema reproducibility with `ddl-auto: validate`. |
| **Bounded `ThreadPoolExecutor`** | Fixed-worker pool (`5`) + bounded `ArrayBlockingQueue(20)` + `AbortPolicy` rejecting bursts (`429`) instead of spawning unbounded threads. |
| **Right-to-Left XFF Parsing** | Reading `X-Forwarded-For` from the last hop backward against `TRUSTED_PROXIES` (`RateLimitFilter`) so spoofed client headers cannot bypass limits. |
| **Java 21 Virtual Threads** | `Thread.ofVirtual().start(...)` draining `stdout`/`stderr` concurrently inside `DockerExecutionService` without deadlocking OS pipes or pinning platform threads. |
| **HSTS (`Strict-Transport-Security`)** | Caddy/Nginx security header forcing browsers to use HTTPS (`max-age=31536000; includeSubDomains; preload`) against downgrade attacks. |

### Numbers & Endpoints Cheat Sheet (Memorize These!)
- **Languages:** `10` Docker runtimes (`python` `3.11.18`, `javascript` `20.20.2`, `typescript` `2.1.4 / TS 5.6.2`, `java` `21.0.13.1`, `cpp` `12.5.0`, `c` `12.5.0`, `go` `1.19.13`, `rust` `1.84.1`, `ruby` `3.3.14`, `php` `8.3.37`) + `1` browser sandbox (`react`).
- **Execution Caps:** `10,000 ms` timeout | `5,000 ms` max queue wait | `5` max concurrent | `20` queue capacity | `102,400` bytes max code (`100 KB`) | `8,192` bytes max stdin (`8 KB`) | `65,536` bytes max stdout/stderr (`64 KB`) | `128m` RAM / swap | `0.5` CPU | `64` PIDs | `512` FDs | `32m` `/tmp` tmpfs | `65534:65534` UID/GID.
- **Rate Limits:** `/api/execute`: `15/min` | `/api/ai/**`: `20/min` | General: `60/min` | Max buckets: `10,000` | Expiry: `300,000 ms` (`5 min`).
- **AI Caps:** Model `gemini-3.5-flash-lite` | `30s` timeout | `maxPrompt=16 KB` | `maxError=16 KB` | `maxResponse=64 KB`.
- **Database & Tests:** HikariCP `max=15, minIdle=2` | Automated suite: `66/66` backend Maven tests + `4/4` frontend Node tests + ESLint `0`.

---

## 10. Speaking Practice & Readiness Checklist

### A. Natural 2-Minute Spoken Explanation (Practice Reading Aloud)
> "My project is **CodeAnywhere**, a full-stack online IDE and sandboxed code execution platform I built using **React 19, Monaco Editor, Java 21, Spring Boot 3, MySQL 8.4 LTS, and Docker**.
> On the frontend, users can code immediately in 11 languages, switch files with unsaved-draft tracking and `Ctrl+S`/`Ctrl+Enter` shortcuts, preview React JSX live, and ask a built-in Gemini AI assistant to explain, debug, optimize, or generate tests.
> For persistence and authentication, I used **MySQL 8.4 with Flyway migrations** (`users`, `projects`, `project_files`), **BCrypt cost-12** password hashing, and stateless **HS256 JWT tokens**. Every project and file API enforces strict owner checks so one user can never access another user's workspace.
> The core engineering challenge was safely running untrusted code. Our Spring Boot API container never touches the Docker socketâ€”it validates byte sizes, enforces sliding-window rate limits, queues requests inside a bounded `5`-worker `ThreadPoolExecutor` (`20`-slot queue), and dispatches jobs over an internal Docker network to a dedicated execution worker authenticated via a constant-time `X-Worker-Token`. That worker runs each submission using `ProcessBuilder` argument lists inside ephemeral non-root `65534:65534` containers with `--network=none`, `--read-only`, `128 MB` memory limits, `64` PID limits, and a `10`-second timeout killer with `finally` cleanup. Web previews (`React / HTML`) stay isolated client-side inside an opaque `<iframe sandbox="allow-scripts">` so user scripts cannot access parent `localStorage` tokens, and our `GEMINI_API_KEY` stays strictly server-side behind `/api/ai/*`."

### B. 5-Minute Technical Walkthrough (Screen-Share / Whiteboard Structure)
1. **`0:00 – 0:45` — Opening & Stack Choice:** Open `LandingPage`, show supported runtimes & theme toggle, explain why React + Spring Boot 3 + MySQL 8.4 + Docker separation beats naive single-server `exec()`.
2. **`0:45 – 1:45` — Auth & Multi-File Persistence:** Sign up / sign in (`BCrypt` + `JWT`), create a project (`AlgoDemo`), add/edit multiple files, switch tabs (preserving `draftContents` + `*` dirty indicator), save (`Ctrl+S`), refresh browser (`F5`), and show restoration from MySQL 8.4 + `db/migration/mysql/V1__init_schema.sql`.
3. **`1:45 â€“ 3:00` â€” Live Sandboxed Execution Deep Dive:** Run Java with `Stdin`, show `Success` + `ðŸ³ Docker` badge, run Python or compiled language (`Go`/`TypeScript`), then break syntax/divide-by-zero (`COMPILATION_ERROR` vs `RUNTIME_ERROR`) and explain `ThreadPoolExecutor (5/20)` -> `execution-net` (`X-Worker-Token`) -> `--network=none`, `--read-only`, `65534:65534`, `128m`, `10s` timeout + cleanup.
4. **`3:00 â€“ 3:50` â€” Gemini AI & React Preview Security:** Click **Explain** / **Debug** cleanly (`gemini-3.5-flash-lite`), explain server-side `x-goog-api-key` + `503`/`504`/`429` mapping; switch to `React / HTML`, click **Run** + **Increment**, and explain opaque `sandbox="allow-scripts"` origin isolation + compile-time Babel `try/catch` fix.
5. **`3:50 – 5:00` — Production Architecture & Honest Limitations:** Explain `docker-compose.prod.yml` (`Caddy` HSTS -> `Nginx` -> `backend` without `docker.sock` -> `db-net` MySQL 8.4 & `execution-net` worker), `mysqldump --hex-blob` verified backups, plus honest limitations (single-host worker socket -> next step is separate Worker VM with gVisor/Firecracker before public multi-tenant launch).

### C. 20 Questions You Must Answer Without Looking at Notes
1. Walk through every container security flag in `DockerCommandBuilder`.
2. Why does the production `backend` API container NOT mount `/var/run/docker.sock`?
3. What security risk still remains on `execution-worker`, and how would you fix it for public scale?
4. What happens step-by-step when 50 simultaneous requests hit `POST /api/execute`?
5. How does `ExecutionService` tell a compilation error apart from a runtime error?
6. When (and ONLY when) does Piston fallback trigger?
7. How does `RateLimitFilter` defeat spoofed `X-Forwarded-For` headers and memory leaks?
8. Why does `React / HTML` NOT run inside Docker, and how does the iframe stay isolated from parent JWTs?
9. Why did `gemini-2.5-flash` fail initially, and how does `GeminiService` handle `400`/`429`/`503`/`504`?
10. What real bug did live HTTP timeout testing reveal in `GeminiService.catch (RestClientException)`?
11. How do `users`, `projects`, and `project_files` relate in MySQL, and why does `uq_project_file_path` need `utf8mb4_0900_as_cs`?
12. Why use Flyway + `ddl-auto: validate` instead of `ddl-auto: update`?
13. Explain how User B trying to read or delete User A's file is blocked end-to-end.
14. Why use `BCryptPasswordEncoder(12)` instead of SHA-256, and why `JwtService.init()` fail fast?
15. Why is CSRF disabled safely when using `Authorization: Bearer` headers?
16. How are `stdin` EOF and large `stdout`/`stderr` pipes handled without blocking OS pipes in Docker?
17. How does `DockerExecutionService` kill an infinite loop reliably even if a thread is interrupted?
18. How do you ensure unsaved file edits aren't silently wiped when switching tabs or closing the browser?
19. What is the difference between Caddy and Nginx in `docker-compose.prod.yml`?
20. How did you verify MySQL `--hex-blob` backup and restore cleanly without risking live or legacy PostgreSQL volumes?

### D. Pre-Interview Technical Revision Checklist
- [ ] **Core Java & Concurrency:** `ThreadPoolExecutor`, `ArrayBlockingQueue`, `AbortPolicy`, `Future.get(timeout)`, `Thread.interrupted()`, Java 21 virtual threads (`Thread.ofVirtual()`), Java `record`s, `CharsetDecoder` UTF-8 safe truncation.
- [ ] **Spring Boot & Security:** `OncePerRequestFilter`, `SecurityFilterChain`, stateless JWT lifecycle, BCrypt work factor, `MessageDigest.isEqual`, `@RestControllerAdvice`, `@Transactional(readOnly = true)`, `open-in-view: false`, HikariCP, Spring Profiles (`dev`, `prod`, `worker`).
- [ ] **MySQL 8.4 & Flyway:** Primary/foreign keys (`BINARY(16)` UUID), `ON DELETE CASCADE`, B-tree indexes, composite unique constraint `(project_id, file_path)` with `utf8mb4_0900_as_cs`, `LONGTEXT`, `DATETIME(6)`, `mysqldump --hex-blob`, `H2 MODE=MySQL` vs `MySqlTestcontainersIntegrationTest`.
- [ ] **Docker & Networking:** Namespaces vs cgroups, `--network=none`, `--read-only` + `--tmpfs`, `--memory-swap`, `--pids-limit`, `--cap-drop=ALL`, sibling host bind mounts (`DOCKER_HOST_TEMP_DIR`), Docker socket threat model, multi-stage builds, Nginx reverse proxy vs Caddy ACME HTTPS/HSTS.
- [ ] **React & Browser Security:** Controlled Monaco state, `draftContents`/`dirtyFiles`, `localStorage` vs `sessionStorage`, `AbortSignal.timeout`, `<iframe sandbox="allow-scripts">` opaque origins vs XSS, CSP headers, CORS.
