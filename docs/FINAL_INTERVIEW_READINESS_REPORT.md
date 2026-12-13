# CodeAnywhere — Final Interview Readiness & Revision Guide

**Target Candidate Profile:** Final-Year B.Tech CSE Student — Java Full Stack Developer / Software Engineer (Fresher)  
**Assessment Basis:** Verified CodeAnywhere implementation (`src/App.jsx` + `src/components/*`, Java 21 + Spring Boot `3.3.4`, MySQL `8.4 LTS`, Flyway `V1` + `V2`, Docker Execution Worker, Google Gemini `gemini-3.5-flash-lite`, GitHub Actions CI).

---

## 1. Domain-by-Domain Competency & Gap Assessment (14 Areas)

| # | Area | Implemented in Repository | Key Source Files | Weak Areas to Improve |
|---|---|---|---|---|
| 1 | **Java & OOP** | Java 21 immutable `record` DTOs, `ExecutionWorker` Strategy interface, `switch` expressions, virtual threads (`Thread.ofVirtual()`), functional lambdas. | `ExecutionWorker.java`, `DockerExecutionService.java`, `LanguageConfig.java` | Distinguish `Thread.interrupted()` vs `isInterrupted()` in cancellation cleanup. |
| 2 | **Collections & Exceptions** | `LinkedHashMap`, `ConcurrentHashMap`, `ArrayDeque`, `ArrayBlockingQueue(20)`, `@RestControllerAdvice` (`GlobalExceptionHandler`) mapping domain exceptions. | `LanguageService.java`, `RateLimitFilter.java`, `GlobalExceptionHandler.java` | Know why `AiResponse.fail` shape differs from `ApiError`. |
| 3 | **Spring Boot Architecture** | Layered MVC (`controller` -> `service` -> `repository`), `@ConfigurationProperties`, profiles (`dev`, `prod`, `worker`, `mysql`), `server.shutdown: graceful`, `@PreDestroy`. | `application.yml`, `application-worker.yml`, `ExecutionService.java` | Trace `@Profile("!worker")` + `ObjectProvider` bean loading order. |
| 4 | **REST API Design** | JSON endpoints under `/api/*`, Bean Validation `@Valid`, `201/204/400/401/403/404/409/429/502/503/504`, prod Swagger disabled (`SWAGGER_ENABLED=false`). | `AuthController.java`, `ProjectController.java`, `ProjectFileRequest.java` | Project list endpoint lacks pagination (`Pageable`). |
| 5 | **Spring Security & JWT** | `STATELESS` sessions, `BCryptPasswordEncoder(12)`, `jjwt 0.12.6` HS256 JWT, `MessageDigest.isEqual` worker auth, strict CORS, CSP, `RateLimitFilter`. | `SecurityConfig.java`, `JwtService.java`, `JwtAuthenticationFilter.java` | Explain XSS vs `HttpOnly` cookie trade-off for `localStorage` JWTs. |
| 6 | **MySQL 8.4 & SQL** | `BINARY(16)` UUID keys, `LONGTEXT` content, `DATETIME(6)` UTC, `ON DELETE CASCADE`, `utf8mb4_0900_as_cs`, `mysqldump --hex-blob` + `gzip -t`. | `mysql/V1__init_schema.sql`, `mysql/V2__enforce_case_sensitive_file_paths.sql`, `backup-db.sh` | Know why `--hex-blob` & `_as_cs` are non-optional here. |
| 7 | **Hibernate & JPA** | `@JdbcTypeCode(SqlTypes.BINARY)`, `@EntityGraph`, `open-in-view: false`, `@Transactional(readOnly = true)` vs read-write, cascade + orphanRemoval. | `User.java`, `Project.java`, `ProjectFile.java`, `ProjectRepository.java` | Trace lazy loading failure if `open-in-view=false` leaks proxies. |
| 8 | **Flyway Migrations** | Isolated `classpath:db/migration/mysql` (`V1` schema + `V2` `file_path` collation hardening), `ddl-auto: validate`, legacy PG `V1` preserved. | `application.yml`, `db/migration/mysql/V1__init_schema.sql`, `V2__...sql` | Remember `/*!80000 ... */` keeps `V2` portable across H2 & MySQL. |
| 9 | **Docker Isolation** | Separate `worker` profile on internal `execution-net`, `ProcessBuilder` argument arrays, `--network=none`, `--read-only`, `65534:65534`, `128m`, `64` PIDs. | `DockerCommandBuilder.java`, `DockerExecutionService.java`, `docker-compose.prod.yml` | Never overstate safety: single-host `docker.sock` blocks anonymous public multi-tenant execution. |
| 10 | **React & Monaco IDE** | Modular components (`AuthModal`, `LandingPage`, `ProjectExplorer`, `AiAssistantPanel`, `EditorToolbar`, `OutputPanel`), `draftContents`/`dirtyFiles`, `<iframe sandbox="allow-scripts">`. | `src/App.jsx`, `src/components/*.jsx`, `src/ideHelpers.js`, `src/components.test.js` | `10` Node helper/component tests exist; interactive DOM clicks tested via E2E browser, not Jest/RTL. |
| 11 | **Gemini AI Integration** | `RestClient` calling `gemini-3.5-flash-lite` server-side (`x-goog-api-key`), byte validation, UTF-8 safe truncation, unified `504` timeout mapping. | `GeminiService.java`, `GeminiConfig.java`, `AiController.java` | Explain exception hierarchy (`HttpStatusCodeException` vs `RestClientException`). |
| 12 | **Testing & Debugging** | `66/66` Maven tests (incl. `mysql:8.4` Testcontainers), `10/10` Node JS tests, ESLint, live 10-language/burst/recovery probes, PG->MySQL & backup drills, E2E browser tests. | `backend/src/test/**`, `src/*.test.js` | Acknowledge real UI bugs uncovered (JSX `try/catch`, `RestClientException` timeout, MySQL `TEXT`/`--hex-blob`). |
| 13 | **CI/CD & Deployment** | Multi-stage Dockerfiles, Compose dev/prod, Nginx proxy, Caddy auto-TLS/HSTS, `.github/workflows/ci.yml` (`mvn clean test` + `npm ci/lint/test/build`), Ubuntu 24.04 runbook. | `.github/workflows/ci.yml`, `docker-compose.prod.yml`, `CLOUD_DEPLOYMENT_UBUNTU_24.04.md` | State honestly that remote VPS TLS & live GitHub Actions runner pass await push/provisioning. |
| 14 | **System Design** | Bounded `ThreadPoolExecutor(5,20)`, queue wait timeout, bounded per-IP sliding-window throttling, graceful outage degradation (`503`). | `ExecutionService.java`, `RateLimitFilter.java`, `HealthController.java` | Be ready to sketch SQS/RabbitMQ + Firecracker Worker VMs + Redis rate limits. |

---

## 2. Focused Technical Revision Syllabus

- **A. Java:** OOP (`ExecutionWorker` interface + `DockerExecutionService` / `RemoteExecutionWorkerClient` polymorphism); `LinkedHashMap`, `ConcurrentHashMap`, `ArrayDeque`, `ArrayBlockingQueue`; `record`s (`ExecutionRequest`, `AiRequest`, `ProjectDto`); streams (`LanguageService`, `CorsConfig`, `DockerExecutionService.cleanupWorkspace`); multithreading & `ThreadPoolExecutor` (`AbortPolicy`, `Future.get(timeout)`, `InterruptedException`); Java 21 virtual threads (`Thread.ofVirtual().start(...)` draining stdout/stderr pipes); JVM heap/memory bounds (`bytearray` OOM vs container cgroups).
- **B. Spring Boot:** IoC container & constructor DI; REST controllers (`@RestController`, `@PathVariable UUID`, `@Valid @RequestBody`); service/repository layering (`@Transactional`, `@EntityGraph`, `open-in-view: false`); global exception translation (`@RestControllerAdvice`); Spring Security (`SecurityFilterChain`, `OncePerRequestFilter`, `BCryptPasswordEncoder(12)`, HS256 `JwtService`); profiles (`dev`, `prod`, `worker`, `mysql`).
- **C. MySQL:** Inner/left joins (migration verification & `@EntityGraph`); PK/FKs + `ON DELETE CASCADE`; explicit B-tree indexes (`idx_projects_owner_id`, `idx_project_files_project_id`); ACID transactions & rollback; 3NF normalization (`users -> projects -> project_files`); `BINARY(16)` UUID keys vs `CHAR(36)`; `LONGTEXT` vs `TEXT`; `utf8mb4_0900_as_cs` case sensitivity (`V2` conditional DDL) vs `UPPER()` case-insensitive login; `DATETIME(6)` UTC; Flyway `V1`/`V2`; `mysqldump --single-transaction --hex-blob` & `gzip -t` recovery.
- **D. Docker & Execution Architecture:** Multi-stage builds; Compose `public-net` vs `internal: true` `db-net`/`execution-net`; resource caps (`--memory`, `--memory-swap`, `--cpus`, `--pids-limit`, `--ulimit`); `--read-only` + `--tmpfs ... exec` + `-v ...:/code:ro`; `--user=65534:65534` + `--cap-drop=ALL`; `/var/run/docker.sock` risk; `X-Worker-Token` (`MessageDigest.isEqual`); `ThreadPoolExecutor` backpressure (`429`); timeout `docker kill`; concurrent stdout/stderr pipe draining.
- **E. React:** Component modularization (`App.jsx` shell + `src/components/*.jsx`); props vs lifted state (`activeProject`, `activeFile`, `draftContents`, `dirtyFiles`); hooks (`useState`, `useEffect`, `useCallback`, `useMemo`, `useRef`); `Ctrl+S`/`Ctrl+Enter`/`beforeunload` events; `@monaco-editor/react` controlled `value`/`onChange`; `<iframe sandbox="allow-scripts">` opaque-origin isolation + Babel `try/catch`; relative `API_BASE` (`""`) proxied by Vite/Nginx.
- **F. Gemini AI:** `RestClient` JSON `POST` to `/v1beta/models/{model}:generateContent`; server-side `x-goog-api-key`; `400`/`401`/`429`/`502`/`503`/`504` status mapping; `30s` read timeout (`hasTimeoutCause`); `PROD` JWT enforcement; `maxCodeBytes`/`maxPromptBytes`/`maxErrorBytes`/`maxResponseBytes`.

---

## 3. 95 Verified Interview Questions & Code-Grounded Answers

*Every question follows: **Spoken Answer** -> **Technical Reasoning** -> **CodeAnywhere Example (`File`)** -> **Follow-Up**.*

### Part A — 20 CodeAnywhere-Specific Questions

1. **Q1. What is CodeAnywhere and what problem does it solve?**  
   - *Spoken:* CodeAnywhere is a browser IDE where users save multi-file projects, execute code across 10 server languages in isolated Docker containers, preview React live, and debug with Gemini AI without local toolchains.  
   - *Technical Reasoning:* Decouples untrusted execution from API/database state and keeps paid AI credentials server-side.  
   - *CodeAnywhere Example:* Selecting TypeScript checks and runs code inside `denoland/deno:2.1.4` (`LanguageService.java`), while web snippets render in-browser (`OutputPanel.jsx`).  
   - *Follow-Up:* Why reject `"react"` on `/api/execute`?
2. **Q2. Trace clicking "Run" on Java code with custom `stdin` end-to-end.**  
   - *Spoken:* React posts code, `"java"`, and `stdin` to `/api/execute`; Nginx forwards it to Spring Boot, which validates, queues it, sends it to the internal execution worker, runs Docker with `stdin`, and returns output.  
   - *Technical Reasoning:* Enforces `RateLimitFilter`, JWT (`prod`), size bounds, `ThreadPoolExecutor` queueing, and internal RPC over `execution-net`.  
   - *CodeAnywhere Example:* Observed live in browser E2E returning `JAVA_E2E:E2E_84` with `🐳 Docker` badge (`ExecutionController.java`, `RemoteExecutionWorkerClient.java`).  
   - *Follow-Up:* Where does `stdin` get closed so `Scanner` hits EOF?
3. **Q3. How does switching editor tabs preserve unsaved changes without overwriting saved DB state?**  
   - *Spoken:* Before switching `activeFile`, React stores the current editor text in a `draftContents` map keyed by `fileId` and marks `dirtyFiles[fileId]` true (`*`).  
   - *Technical Reasoning:* Keeping unsaved drafts client-side avoids extra network round-trips while keeping MySQL rows clean until explicit `Save` (`PUT`).  
   - *CodeAnywhere Example:* `selectProjectFile` in `src/App.jsx` + `ProjectExplorer.jsx` rendering `Main.java *`.  
   - *Follow-Up:* What protects users from accidentally closing a tab with `*` dirty edits?
4. **Q4. How do `sessionStorage` and `localStorage` work together when refreshing the browser (`F5`)?**  
   - *Spoken:* `localStorage` keeps the JWT (`codeanywhere_jwt`) while `sessionStorage` remembers the active `projectId` and `fileId`, so after reload React validates `/api/auth/me` and reopens your project.  
   - *Technical Reasoning:* Separating auth token persistence from per-tab workspace selection prevents one browser tab from scrambling another tab's active file.  
   - *CodeAnywhere Example:* `loadSavedSession` & `saveSession` in `src/App.jsx`.  
   - *Follow-Up:* What happens on `401` during reload?
5. **Q5. Why does `React / HTML` preview run inside `<iframe sandbox="allow-scripts">` without `allow-same-origin`?**  
   - *Spoken:* Omitting `allow-same-origin` isolates user JavaScript inside a unique `null` origin so preview scripts cannot read the parent app's JWT token in `localStorage`.  
   - *Technical Reasoning:* Combining both `allow-scripts` and `allow-same-origin` would let embedded code strip sandbox restrictions on the same origin.  
   - *CodeAnywhere Example:* `OutputPanel.jsx` `<iframe sandbox="allow-scripts">` verified via live HTML probe throwing `SecurityError`.  
   - *Follow-Up:* How do we reset component state when the user clicks `Run` again? (`previewNonce` `key`)
6. **Q6. Why use relative URLs (`API_BASE = ""`) in React instead of `http://localhost:3001`?**  
   - *Spoken:* Relative `/api/*` paths work automatically behind Vite in development and behind Nginx + Caddy HTTPS in production without recompiling bundles.  
   - *Technical Reasoning:* Avoids CORS preflights and prevents localhost leaks in production static bundles (`vite build`).  
   - *CodeAnywhere Example:* `vite.config.js` dev proxy vs `nginx.conf` `/api/` proxy (`src/App.jsx`).  
   - *Follow-Up:* How do you verify no localhost API URL leaked into `dist/assets/*.js`?
7. **Q7. Why separate `ExecutionWorker` behind an interface instead of calling `DockerExecutionService` directly?**  
   - *Spoken:* Using an interface lets `ExecutionService` swap between running Docker locally in standalone dev or calling an isolated remote worker container in production Compose.  
   - *Technical Reasoning:* Dependency Inversion keeps queuing, rate limiting, and Piston fallback identical regardless of worker location.  
   - *CodeAnywhere Example:* `ExecutionService.resolveWorker()` picks `RemoteExecutionWorkerClient` when `EXECUTION_WORKER_URL` is non-blank (`ExecutionWorker.java`).  
   - *Follow-Up:* How does migrating to a dedicated Worker VM affect Java code?
8. **Q8. Explain the exact rule for triggering Piston fallback.**  
   - *Spoken:* Piston runs **only** when Docker or the execution worker throws `DockerUnavailableException`, never when user code has a syntax or runtime error.  
   - *Technical Reasoning:* Prevents silently masking broken code or changing compiler semantics by retrying failed jobs on a different runtime.  
   - *CodeAnywhere Example:* `ExecutionService.runWithFallback` catches only `DockerUnavailableException`; verified in `ExecutionServiceTest.java`.  
   - *Follow-Up:* Why is `PISTON_FALLBACK_ENABLED=false` set in `.env.prod.example` by default?
9. **Q9. How does `ExecutionService.formatResponse` tell a compiler error apart from a runtime error?**  
   - *Spoken:* Compiled languages write compiler diagnostics with a `"Compilation error:\n"` prefix before exiting `1`, which `formatResponse` checks to tag `COMPILATION_ERROR` vs `RUNTIME_ERROR`.  
   - *Technical Reasoning:* Gives clear IDE diagnostics and keeps compiler output separate from partial runtime stderr.  
   - *CodeAnywhere Example:* `LanguageService.compileAndRun` + `ExecutionService.formatResponse` (`LanguageService.java`).  
   - *Follow-Up:* What happens if TypeScript has a type error like assigning a number to a string?
10. **Q10. Why does CodeAnywhere support single active-file execution rather than multi-file linking right now?**  
    - *Spoken:* Today users can store multiple files per project in MySQL, while clicking Run mounts the currently open active file into `/code`; multi-file cross-imports across project trees is a planned next step.  
    - *Technical Reasoning:* Keeping single-file execution predictable avoids complex build-system detection (Maven/CMake/Cargo) while keeping sandboxes fast and uniform.  
    - *CodeAnywhere Example:* `DockerExecutionService.prepareWorkspace` writes `langConfig.filename()` (`Main.java`, `main.py`).  
    - *Follow-Up:* How would you extend `ExecutionRequest` to compile multiple `.java` files in one project?
11. **Q11. How does `DOCKER_HOST_TEMP_DIR` solve sibling Docker bind mounts inside Compose?**  
    - *Spoken:* Because the worker sends container commands to the host Docker daemon over `/var/run/docker.sock`, the `-v <dir>:/code:ro` path must be the host's directory, not a container-only path.  
    - *Technical Reasoning:* Mounting `/tmp/codeanywhere-workspaces` identically on host and worker ensures files written by Java are immediately visible to sibling containers.  
    - *CodeAnywhere Example:* `DockerExecutionService.resolveHostCodeDir` + `docker-compose.prod.yml` lines 51–54.  
    - *Follow-Up:* Why mount `/code` read-only (`:ro`)?
12. **Q12. How do you block path traversal when creating or renaming project files?**  
    - *Spoken:* `ProjectService` normalizes slashes and rejects paths containing `..`, backslashes, control characters, empty names, or `.` with HTTP `400`.  
    - *Technical Reasoning:* Defense-in-depth stops malicious client payloads even though files live in MySQL rather than host disk.  
    - *CodeAnywhere Example:* `ProjectService.sanitizeFilePath` & `sanitizeFileName` tested in `AuthProjectIntegrationTest.java`.  
    - *Follow-Up:* What about preserving case-sensitive paths like `src/Main.java` vs `src/main.java`?
13. **Q13. How does `ProjectService` stop user B from reading, updating, or deleting user A's files?**  
    - *Spoken:* Every project and child file method calls `loadOwnedProject` / `verifyOwnership`, comparing `project.getOwner().getId()` against the JWT principal's UUID and returning `403 FORBIDDEN`.  
    - *Technical Reasoning:* Enforcing ownership server-side inside `@Transactional` defeats IDOR attacks regardless of UUID guesses.  
    - *CodeAnywhere Example:* `ProjectService.java` lines 135–146, verified across `AuthProjectIntegrationTest` & live API probes.  
    - *Follow-Up:* Why return `401` when the token is missing vs `403` when the project belongs to another user?
14. **Q14. What happens during `docker compose` startup healthchecks?**  
    - *Spoken:* MySQL must pass `mysqladmin ping` and `execution-worker` must pass `/internal/health` before `backend` starts, and `backend` must pass `/api/health` before Nginx starts.  
    - *Technical Reasoning:* `depends_on: condition: service_healthy` avoids Flyway startup crashes while MySQL initializes and prevents 502 gateways from Nginx.  
    - *CodeAnywhere Example:* `docker-compose.prod.yml` `healthcheck` & `depends_on` blocks.  
    - *Follow-Up:* Why use `MYSQL_PWD` env inside the MySQL healthcheck command instead of `-p$MYSQL_PASSWORD`?
15. **Q15. Why keep Swagger enabled in `dev` (`true`) but disabled in `prod` (`false`)?**  
    - *Spoken:* Swagger UI helps local testing, whereas in production exposing API schemas publicly increases reconnaissance surface, so `application-prod.yml` disables it (`401`).  
    - *Technical Reasoning:* Driven cleanly via `SWAGGER_ENABLED`, paired with hiding `/actuator/health` `show-details: never`.  
    - *CodeAnywhere Example:* `application-prod.yml` + verified in `ProdProfileSecurityTest.java`.  
    - *Follow-Up:* Why keep `/api/health` and `/actuator/health` accessible in prod?
16. **Q16. How do `RateLimitFilter` limits differ across endpoint types?**  
    - *Spoken:* Code execution allows `15/min`, AI endpoints allow `20/min`, and general routes allow `60/min` per client IP, returning HTTP `429` with `Retry-After` and `X-RateLimit-*` headers.  
    - *Technical Reasoning:* Execution and paid AI APIs cost far more CPU/quota than lightweight project metadata reads.  
    - *CodeAnywhere Example:* `RateLimitFilter.doFilterInternal` (`RateLimitFilter.java`).  
    - *Follow-Up:* Why bypass `RateLimitFilter` for `/internal/**` when `workerMode=true`?
17. **Q17. What happened when testing `5/20` worker concurrency under burst load?**  
    - *Spoken:* Sending 10 simultaneous Python requests ran 5 in parallel and queued 5 cleanly (`10/10` `200 OK`), while requests exceeding `5 + 20` fail immediately with HTTP `429 QUEUE_FULL`.  
    - *Technical Reasoning:* Bounded queue backpressure protects JVM memory and Docker daemon responsiveness under spikes.  
    - *CodeAnywhere Example:* `ExecutionService` `ThreadPoolExecutor(5, 5, ArrayBlockingQueue(20), AbortPolicy)`.  
    - *Follow-Up:* How long can a queued task wait before failing with `504`? (`5,000 ms`)
18. **Q18. How does `ExecutionService` handle client disconnect or worker thread interruption?**  
    - *Spoken:* Cancelling or timing out calls `future.cancel(true)`, which interrupts `process.waitFor` inside `DockerExecutionService`, triggering `docker kill` and workspace cleanup in `finally`.  
    - *Technical Reasoning:* Saving and restoring `Thread.interrupted()` inside `killContainer` and `cleanupWorkspace` guarantees cleanup CLI commands finish without skipping removal.  
    - *CodeAnywhere Example:* `DockerExecutionService.runContainer` & `cleanupWorkspace`.  
    - *Follow-Up:* Why run `docker rm -f` in `finally` even when `--rm` is passed?
19. **Q19. Why were React/Babel UMD scripts pinned (`18.3.1` and `7.26.4`) inside `buildReactPreviewHtml`?**  
    - *Spoken:* Pinning exact CDN versions prevents upstream breaking releases from silently breaking React JSX live previews.  
    - *Technical Reasoning:* Improves reproducibility, while self-hosting with SRI hashes is documented for air-gapped deployments.  
    - *CodeAnywhere Example:* `src/ideHelpers.js` lines 149–151.  
    - *Follow-Up:* How do you test `buildReactPreviewHtml` automatically in CI? (`ideHelpers.test.js`)
20. **Q20. Explain the two-tier logging hygiene policy in CodeAnywhere.**  
    - *Spoken:* Application logs log execution IDs (`shortId`), language, exit codes, and durations—never user source code, JWTs, MySQL passwords, or `GEMINI_API_KEY`.  
    - *Technical Reasoning:* Prevents credential exposure through log aggregation or terminal captures (`AIza` scan verified `0` leaks).  
    - *CodeAnywhere Example:* `DockerExecutionService` & `GeminiService` WARN/INFO logs + `MYSQL_PWD` env usage in `backup-db.sh`.  
    - *Follow-Up:* How did you verify zero Gemini API keys appeared in container logs during invalid-key errors?

### Part B — 15 Java Questions

21. **Q21. How does CodeAnywhere leverage Java 21 `record` classes, and what are their constraints?**  
    - *Spoken:* Records generate immutable fields, canonical constructors, `equals`/`hashCode`, and accessors cleanly for API DTOs and internal models.  
    - *Technical Reasoning:* Ideal for data carriers where JPA entity proxies/mutability are NOT wanted (`ExecutionRequest`, `AiResponse`, `LanguageConfig`).  
    - *CodeAnywhere Example:* `ExecutionRequest.java`, `ProjectDto.java` (with helper factories like `ProjectDto.summary()`).  
    - *Follow-Up:* Why can't `@Entity` classes (`User`, `Project`) be Java `record`s?
22. **Q22. Explain `Thread.ofVirtual()` in Java 21 and where you used it.**  
    - *Spoken:* Virtual threads are lightweight JVM-scheduled threads that park cleanly on blocking I/O without holding heavy OS threads; we use two per container run to read stdout and stderr in parallel.  
    - *Technical Reasoning:* If we read stdout sequentially before stderr, a process filling the stderr OS pipe buffer would deadlock waiting to write while Java waits for stdout EOF.  
    - *CodeAnywhere Example:* `DockerExecutionService.runContainer` lines 234–235 (`readStreamCapped`).  
    - *Follow-Up:* Why cap stream reads (`2 * maxOutputBytes`) inside `readStreamCapped`?
23. **Q23. Why use `ThreadPoolExecutor` directly instead of `Executors.newFixedThreadPool`?**  
    - *Spoken:* `newFixedThreadPool` hides an **unbounded** `LinkedBlockingQueue` that can grow until `OutOfMemoryError`; configuring `ThreadPoolExecutor` lets us cap `ArrayBlockingQueue(20)` and reject overflow via `AbortPolicy`.  
    - *Technical Reasoning:* Explicit bounds create predictable latency ceilings and fast `429` backpressure.  
    - *CodeAnywhere Example:* `ExecutionService.java` lines 76–84.  
    - *Follow-Up:* What is the difference between `AbortPolicy` and `CallerRunsPolicy` here?
24. **Q24. Explain why `DockerExecutionService.killContainer` saves `Thread.interrupted()`.**  
    - *Spoken:* Because `killContainer` runs inside the `InterruptedException` handler, launching `docker kill` via `process.waitFor` would immediately fail again with `InterruptedException` unless the thread's interrupt flag is temporarily cleared and restored afterward.  
    - *Technical Reasoning:* `Thread.interrupted()` clears the flag while returning previous state so cleanup runs reliably, then `finally` restores it for proper thread-pool bookkeeping.  
    - *CodeAnywhere Example:* `DockerExecutionService.java` lines 322–364.  
    - *Follow-Up:* What is the difference between `Thread.interrupted()` and `thread.isInterrupted()`?
25. **Q25. How does `ConcurrentHashMap` + `synchronized (bucket)` make `RateLimitFilter` thread-safe?**  
    - *Spoken:* `computeIfAbsent` safely creates one bucket per IP/endpoint atomically, while `synchronized (bucket)` serializes sliding-window timestamp pruning and limit checks on that single IP without blocking other users.  
    - *Technical Reasoning:* Fine-grained per-bucket locking ensures two simultaneous requests at limit `15/15` cannot both slip through.  
    - *CodeAnywhere Example:* `RateLimitFilter.java` lines 110–134.  
    - *Follow-Up:* Why use `ArrayDeque` inside each `RateBucket` instead of `ArrayList`?
26. **Q26. How do you avoid corrupting multi-byte UTF-8 characters when truncating strings to 64 KB?**  
    - *Spoken:* Slicing a raw UTF-8 `byte[]` blindly can cut a 4-byte emoji in half; we wrap the slice in `StandardCharsets.UTF_8.newDecoder()` with `CodingErrorAction.IGNORE` so partial trailing bytes drop cleanly.  
    - *Technical Reasoning:* Guarantees valid UTF-8 strings across JSON serialization and MySQL storage.  
    - *CodeAnywhere Example:* `DockerExecutionService.truncateOutput` & `GeminiService.truncateResponse`.  
    - *Follow-Up:* Why allocate `ByteBuffer.wrap(bytes, 0, maxBytes)` instead of counting Java `char` length?
27. **Q27. Explain why `ProcessBuilder` argument lists eliminate shell command injection.**  
    - *Spoken:* Passing `List<String>` directly executes the binary with exact arguments via OS `execve`, so metacharacters like `; rm -rf` are never interpreted by `/bin/sh`.  
    - *Technical Reasoning:* Also clearing `pb.environment()` stops child Docker CLI processes from inheriting API secrets.  
    - *CodeAnywhere Example:* `DockerCommandBuilder.buildRunCommand` + `DockerExecutionService.startProcess`.  
    - *Follow-Up:* Why do compiled languages still use `sh -c compileAndRun(...)` *inside* the container? (Fixed registry string, zero user input concatenated, sandboxed inside `--network=none` container.)
28. **Q28. Where are Java Streams used effectively in CodeAnywhere?**  
    - *Spoken:* Streams parse comma-separated CORS origins cleanly, project `Project` entities to `ProjectDto` summaries, walk temporary workspace directories in reverse order for deletion, and extract validation field errors.  
    - *Technical Reasoning:* `Files.walk(workDir).sorted(Comparator.reverseOrder())` guarantees files delete before their parent directories without manual recursion bugs.  
    - *CodeAnywhere Example:* `DockerExecutionService.java` line 340, `ProjectService.java` line 58.  
    - *Follow-Up:* Why wrap `Files.walk` in `try`-with-resources?
29. **Q29. Explain checked vs unchecked exceptions in your service layer.**  
    - *Spoken:* Business, validation, conflict, auth, and upstream errors extend `RuntimeException` (`ExecutionValidationException`, `ConflictException`, `AiServiceException`), while low-level `IOException`/`InterruptedException` are caught, translated cleanly, or handled in cleanup.  
    - *Technical Reasoning:* Unchecked domain exceptions keep lambda/Stream signatures clean and trigger Spring `@Transactional` rollback automatically.  
    - *CodeAnywhere Example:* `backend/src/main/java/com/codeanywhere/exception/*.java`.  
    - *Follow-Up:* Does Spring `@Transactional` roll back on checked `IOException` by default?
30. **Q30. How does `switch` expression improve `GeminiService.buildPrompt`?**  
    - *Spoken:* Java 21 arrow `switch` guarantees single-branch evaluation with zero fall-through bugs when selecting system instructions per AI action.  
    - *Technical Reasoning:* Compiler checks completeness and eliminates mutable temporary variables.  
    - *CodeAnywhere Example:* `GeminiService.java` lines 124–135.  
    - *Follow-Up:* Why extract `buildPrompt` with package visibility? (Clean direct unit testing in `GeminiServiceTest`.)
31. **Q31. Why store `imagePullLocks` per Docker image in `ConcurrentHashMap<String, Object>`?**  
    - *Spoken:* If two first-time Python requests arrive simultaneously, locking only on `"python:3.11-slim"` prevents duplicate `docker pull` downloads without stalling Java or Go runs.  
    - *Technical Reasoning:* Per-resource lock striping + `pulledImages` fast-path set avoids global `synchronized` bottlenecks.  
    - *CodeAnywhere Example:* `DockerExecutionService.ensureImage` lines 171–214.  
    - *Follow-Up:* Why keep `dockerReady` & `lastDockerCheckMs` `volatile`?
32. **Q32. Explain `MessageDigest.isEqual` in `WorkerController`.**  
    - *Spoken:* Standard `String.equals` returns `false` on the first mismatched character, whereas `MessageDigest.isEqual` always compares every byte in constant time to prevent timing side-channel attacks.  
    - *Technical Reasoning:* Works cleanly alongside `StandardCharsets.UTF_8` byte arrays.  
    - *CodeAnywhere Example:* `WorkerController.isAuthorized` (`WorkerController.java`).  
    - *Follow-Up:* What HTTP status does `WorkerController` return if `WORKER_AUTH_TOKEN` is blank or mismatched? (`401 UNAUTHORIZED`)
33. **Q33. Why use `LinkedHashMap` in `LanguageService` instead of `HashMap`?**  
    - *Spoken:* `LinkedHashMap` preserves registration order so `GET /api/languages` and `/api/health` return runtimes in a consistent, predictable order across JVMs.  
    - *Technical Reasoning:* Wrapped in `Collections.unmodifiableMap(map)` at construction so registry reads remain thread-safe and immutable.  
    - *CodeAnywhere Example:* `LanguageService.java` lines 19 & 211.  
    - *Follow-Up:* Why filter `!cfg.isWeb()` in `getSupportedLanguages()`?
34. **Q34. What is `@FunctionalInterface` (`Supplier<List<String>>`) doing in `LanguageConfig`?**  
    - *Spoken:* Each `LanguageConfig` stores a `Supplier<List<String>>` factory (`commandBuilder`) so every execution gets a fresh immutable command list cleanly.  
    - *Technical Reasoning:* Decouples static runtime metadata from container command list construction cleanly.  
    - *CodeAnywhere Example:* `LanguageConfig.java` + `LanguageService.java`.  
    - *Follow-Up:* How do `varargs`/immutable `List.copyOf` help prevent accidental mutation of command arguments?
35. **Q35. How does `System.nanoTime()` differ from `System.currentTimeMillis()` in your backend?**  
    - *Spoken:* We use monotonic `System.nanoTime()` for elapsed durations and queue wait times so OS clock jumps/NTP adjustments can't distort execution timing, while using `System.currentTimeMillis()` for wall-clock window timestamps in `RateLimitFilter`.  
    - *Technical Reasoning:* Standard Java best practice separating elapsed-time measurement from epoch-time calculation.  
    - *CodeAnywhere Example:* `ExecutionService.java` (`enqueuedAtNanos`) & `RateLimitFilter.java`.  
    - *Follow-Up:* Can two `System.nanoTime()` timestamps from different machines be compared? (No!)

### Part C — 15 Spring Boot Questions

36. **Q36. Explain IoC and why CodeAnywhere uses constructor injection everywhere.**  
    - *Spoken:* Spring's IoC container creates and wires `@Service`, `@Controller`, `@Component`, and `@Repository` beans; constructor injection lets us mark dependencies `final` and pass mocks directly in unit tests.  
    - *Technical Reasoning:* Guarantees non-null invariant at object creation and detects circular dependencies at startup rather than runtime.  
    - *CodeAnywhere Example:* `ExecutionService.java` constructors (package/test 4-arg vs `@Autowired` 5-arg).  
    - *Follow-Up:* When does Spring require `@Autowired` on a class with multiple constructors?
37. **Q37. How do Spring Profiles (`dev`, `prod`, `worker`, `mysql`) alter application behavior cleanly?**  
    - *Spoken:* One JAR checks active profiles to switch security strictness (`prod` enforces JWT for execute/AI and hides Swagger) or disable JPA/Flyway completely (`worker` profile without DB credentials).  
    - *Technical Reasoning:* `@Profile("!worker")` excludes auth/project/DB beans cleanly while `application-worker.yml` excludes Spring Boot autoconfigurations.  
    - *CodeAnywhere Example:* `application-prod.yml`, `application-worker.yml`, `ProdProfileSecurityTest.java`.  
    - *Follow-Up:* Why does `SecurityConfig` inject `ObjectProvider<JwtAuthenticationFilter>`?
38. **Q38. Walk through the Spring Security filter chain order (`SecurityConfig` + filters).**  
    - *Spoken:* Every request passes `RateLimitFilter` (`OncePerRequestFilter`) first, then `JwtAuthenticationFilter` (`UsernamePasswordAuthenticationFilter` slot), then URL authorization rules (`SecurityFilterChain`), and stateless JSON entry points handle `401`/`403`.  
    - *Technical Reasoning:* Putting `RateLimitFilter` ahead of expensive DB/JWT lookups blocks flood traffic early (`429`), while `SessionCreationPolicy.STATELESS` ensures no HTTP session cookie is created.  
    - *CodeAnywhere Example:* `SecurityConfig.java`, `RateLimitFilter.java`, `JwtAuthenticationFilter.java`.  
    - *Follow-Up:* Why is `.anyRequest().denyAll()` stronger than `.authenticated()` at the end of `authorizeHttpRequests`?
39. **Q39. Why `@PostConstruct` validation in `JwtService`?**  
    - *Spoken:* At startup, `JwtService.init()` rejects null, blank, or `<32`-byte `JWT_SECRET` values with `IllegalStateException` so an insecure server refuses to boot.  
    - *Technical Reasoning:* HMAC-SHA256 requires >= 256-bit keys; fail-fast prevents weak fallback keys from reaching production.  
    - *CodeAnywhere Example:* `JwtService.java` lines 29–44.  
    - *Follow-Up:* What claims are validated in `JwtService.parseAndValidate`? (Signature, `issuer`, `exp`.)
40. **Q40. Explain `@RestControllerAdvice` and why `/api/ai/*` returns `AiResponse` instead of `ApiError`.**  
    - *Spoken:* `GlobalExceptionHandler` intercepts exceptions globally so controllers stay clean, mapping REST domain errors to `ApiError`, execution errors to `ExecutionResponse`, and AI errors (`AiServiceException`) to `AiResponse.fail` so existing frontend JSON contracts match smoothly.  
    - *Technical Reasoning:* Uniform error structures prevent Tomcat HTML stack traces from reaching users.  
    - *CodeAnywhere Example:* `GlobalExceptionHandler.java` lines 24–57.  
    - *Follow-Up:* How does `handleConflict` handle concurrent duplicate-registration race conditions (`DataIntegrityViolationException`)?
41. **Q41. How does `@AuthenticationPrincipal UserPrincipal` work in `ProjectController`?**  
    - *Spoken:* `JwtAuthenticationFilter` places `UserPrincipal` in `SecurityContextHolder`, so controller methods inject `@AuthenticationPrincipal UserPrincipal` cleanly to read `principal.getId()` without re-parsing the header.  
    - *Technical Reasoning:* Prevents trusting any client-supplied user ID inside request bodies (`ownerId` never comes from JSON).  
    - *CodeAnywhere Example:* `ProjectController.java` lines 44–50.  
    - *Follow-Up:* How does `AuthService.login` prevent email/username enumeration attacks?
42. **Q42. Why use `@ConfigurationProperties` (`ExecutionProperties`, `DockerConfig`, `GeminiConfig`) over scattered `@Value` fields?**  
    - *Spoken:* Groups typed configuration cleanly into validated config objects wired from environment variables (`EXECUTION_*`, `GEMINI_*`), keeping defaults centralized and easy to instantiate in unit tests.  
    - *Technical Reasoning:* Strongly typed binding simplifies constructor testing vs Spring expression injection.  
    - *CodeAnywhere Example:* `ExecutionProperties.java`, `GeminiConfig.java`, `RateLimitFilter.RateLimitProperties`.  
    - *Follow-Up:* Why mark `WorkerController` `@ConditionalOnProperty(... worker-enabled=true)`?
43. **Q43. Explain `RestClient` vs legacy `RestTemplate` and `SimpleClientHttpRequestFactory` timeouts.**  
    - *Spoken:* Spring 6/Boot 3's synchronous `RestClient` provides a fluent builder backed by `SimpleClientHttpRequestFactory`, where we configure connect timeout (`<=10s` Gemini, `3s` Worker) and read timeout (`30s` Gemini, `timeoutMs+10s` Worker) so upstream stalls cannot hang threads.  
    - *Technical Reasoning:* Synchronous virtual-thread/Tomcat handlers fit `RestClient` cleanly without pulling reactive WebFlux dependency overhead.  
    - *CodeAnywhere Example:* `GeminiConfig.java` & `RemoteExecutionWorkerClient.java`.  
    - *Follow-Up:* Why pass `@Qualifier("geminiRestClient")` in `GeminiService`? (Two `RestClient` beans exist—Gemini and Piston!)
44. **Q44. Why set `spring.jpa.open-in-view: false` in `application.yml`?**  
    - *Spoken:* Disabling Open Session in View closes database connections immediately after `@Service` transactions complete rather than holding connections open during controller JSON serialization.  
    - *Technical Reasoning:* Prevents hidden N+1 queries inside views/DTO mappers and forces explicit `@EntityGraph` fetching (`findWithFilesById`) inside `@Transactional(readOnly = true)`.  
    - *CodeAnywhere Example:* `application.yml` line 22 & `ProjectRepository.java` line 14.  
    - *Follow-Up:* What exception throws if code tries reading `project.getFiles()` outside `@Transactional` with `open-in-view: false`? (`LazyInitializationException`)
45. **Q45. Explain `MockMvc` vs `@DataJpaTest` vs full `@SpringBootTest` in your backend tests.**  
    - *Spoken:* Plain JUnit/Mockito (`ExecutionServiceTest`) tests logic fast in milliseconds; `@DataJpaTest` (`FlywayJpaRepositoryTest`, `MySqlTestcontainersIntegrationTest`) tests SQL/Flyway/JPA slices; `@SpringBootTest` + `MockMvc` (`AuthProjectIntegrationTest`, `ProdProfileSecurityTest`) verifies the complete Spring Security + HTTP serialization pipeline.  
    - *Technical Reasoning:* Matches the testing pyramid cleanly for speed plus real integration fidelity.  
    - *CodeAnywhere Example:* `AuthProjectIntegrationTest.java` vs `MySqlTestcontainersIntegrationTest.java`.  
    - *Follow-Up:* How do `@MockBean` vs `MockRestServiceServer` differ in your tests?
46. **Q46. Why enforce `@Size(max = 204_800)` on `ProjectFileRequest.content`?**  
    - *Spoken:* Rejects oversized >200 KB file uploads cleanly at `@Valid` controller binding (`HTTP 400`) before allocating large JPA objects or hitting MySQL I/O.  
    - *Technical Reasoning:* Protects heap and Nginx (`client_max_body_size 512k`) limits.  
    - *CodeAnywhere Example:* `ProjectFileRequest.java` line 15.  
    - *Follow-Up:* What happens if someone sends malformed JSON instead of valid JSON? (`HttpMessageNotReadableException` -> `400`)
47. **Q47. Explain HikariCP pool bounds (`max=15`, `minIdle=2`, `connection-timeout=5000`).**  
    - *Spoken:* Reuses pre-opened MySQL TCP connections to avoid handshake overhead while capping max DB connections at 15 and failing after 5 seconds if MySQL freezes.  
    - *Technical Reasoning:* Bounded pools prevent thread pileups from exhausting Tomcat request threads when the DB degrades.  
    - *CodeAnywhere Example:* `application.yml` lines 15–18.  
    - *Follow-Up:* Why keep `minIdle=2` smaller than `max=15`?
48. **Q48. How does `CorsConfig` configure cross-origin access safely?**  
    - *Spoken:* Reads exact allowed origins from `CORS_ALLOWED_ORIGINS` (no `*` wildcards), permits only `GET/POST/PUT/DELETE/OPTIONS` and `Content-Type/Authorization` headers, with `allowCredentials=false`.  
    - *Technical Reasoning:* Strict origin allowlists prevent unauthorized third-party sites from calling browser CORS endpoints cleanly.  
    - *CodeAnywhere Example:* `CorsConfig.java`.  
    - *Follow-Up:* Why doesn't `nginx.conf` in prod Compose trigger CORS at all for same-origin requests?
49. **Q49. Explain `server.shutdown: graceful` and `timeout-per-shutdown-phase: 20s`.**  
    - *Spoken:* Stops accepting new HTTP requests on `SIGTERM` while allowing active requests up to 20s to finish before closing the Tomcat connector and running `@PreDestroy` hooks.  
    - *Technical Reasoning:* Essential for zero-error rolling restarts in Docker Compose.  
    - *CodeAnywhere Example:* `application.yml` lines 3, 6–7 & `ExecutionService.@PreDestroy`.  
    - *Follow-Up:* What happens to `RateLimitFilter`'s scheduled cleanup executor during shutdown? (`cleanupScheduler.shutdownNow()`)
50. **Q50. Why keep `JwtService.getExpirationSeconds()` configurable via env var?**  
    - *Spoken:* Lets deployments tune token lifetime cleanly via `JWT_EXPIRATION_SECONDS` (`86400s` default in app, `3600s` in tests) without recompiling.  
    - *Technical Reasoning:* Short lifetimes reduce exposure of stolen stateless tokens while refresh/revocation lists remain a planned future improvement.  
    - *CodeAnywhere Example:* `JwtProperties.java` + `AuthService.java`.  
    - *Follow-Up:* How does `AuthController.me` fail if a valid signed token belongs to a deleted user? (`ResourceNotFoundException` / `UsernameNotFoundException` -> `401`)

### Part D — 15 MySQL 8.4 & SQL Questions

51. **Q51. Explain the 3NF relational schema in `db/migration/mysql/V1__init_schema.sql`.**  
    - *Spoken:* `users` (unique `username`, `email`), `projects` (`owner_id` FK -> `users.id`), and `project_files` (`project_id` FK -> `projects.id`) form strict `1:N -> 1:N` ownership with zero redundant duplication.  
    - *Technical Reasoning:* Foreign keys with `ON DELETE CASCADE` guarantee referential integrity cleanly at the InnoDB level.  
    - *CodeAnywhere Example:* `backend/src/main/resources/db/migration/mysql/V1__init_schema.sql`.  
    - *Follow-Up:* Why enforce unique `(project_id, file_path)` rather than unique `file_name` alone? (Allows `src/Main.java` and `test/Main.java`!)
52. **Q52. Why change `UUID` columns from PostgreSQL `UUID` to MySQL `BINARY(16)`?**  
    - *Spoken:* MySQL doesn't have a native `UUID` column type like PostgreSQL; storing raw 16 bytes in `BINARY(16)` saves ~55–85% space over `VARCHAR(36)` strings and keeps InnoDB clustered indexes faster.  
    - *Technical Reasoning:* Annotated with `@JdbcTypeCode(SqlTypes.BINARY)` so Hibernate validates identically on MySQL 8.4 and H2 `MODE=MySQL`.  
    - *CodeAnywhere Example:* `User.java`, `Project.java`, `ProjectFile.java`.  
    - *Follow-Up:* How do humans inspect `BINARY(16)` IDs in MySQL CLI? (`BIN_TO_UUID(id)` or `HEX(id)`!)
53. **Q53. Why did `project_files.content` break with `TEXT` and require `LONGTEXT` in MySQL?**  
    - *Spoken:* MySQL's `TEXT` type caps at only 64 KB (`65,535` bytes), which broke CodeAnywhere's 200 KB file limit; `LONGTEXT` expands capacity safely while API validation keeps files <= 200 KB.  
    - *Technical Reasoning:* Verified directly with `>75 KB` and `120 KB` files in `MySqlTestcontainersIntegrationTest` and PG->MySQL migration drills.  
    - *CodeAnywhere Example:* `ProjectFile.java` `columnDefinition = "LONGTEXT"` + `mysql/V1__init_schema.sql`.  
    - *Follow-Up:* Why keep the `200 KB` validation limit in `ProjectFileRequest` if `LONGTEXT` holds 4 GB?
54. **Q54. How does `V2__enforce_case_sensitive_file_paths.sql` guarantee `src/Main.java` and `src/main.java` coexist on ANY MySQL 8.4 server?**  
    - *Spoken:* Vanilla MySQL 8.4 defaults to case-insensitive `utf8mb4_0900_ai_ci`, which collides on `Main.java` vs `main.java`; our `V2` Flyway migration uses `/*!80000 ALTER TABLE ... COLLATE utf8mb4_0900_as_cs */` so even default cloud MySQL servers enforce exact case-sensitive paths while H2 tests ignore the comment cleanly.  
    - *Technical Reasoning:* Verified against stock default-collation `mysql:8.4` Testcontainers (`information_schema.columns` = `utf8mb4_0900_as_cs`, both paths persisted & reloaded).  
    - *CodeAnywhere Example:* `V2__enforce_case_sensitive_file_paths.sql` & `MySqlTestcontainersIntegrationTest.java`.  
    - *Follow-Up:* Why didn't we edit `V1__init_schema.sql` directly instead of creating `V2`?
55. **Q55. With `utf8mb4_0900_as_cs` active, how do case-insensitive email/username logins still work?**  
    - *Spoken:* `UserRepository` uses `IgnoreCase` Spring Data derived queries (`findByEmailIgnoreCase`, `findByUsernameIgnoreCase`), which emit SQL `UPPER(...) = UPPER(?)` regardless of column collation.  
    - *Technical Reasoning:* Verified in `MySqlTestcontainersIntegrationTest` checking `findByEmailIgnoreCase("MYSQL@EXAMPLE.COM")`.  
    - *CodeAnywhere Example:* `UserRepository.java` & `AuthService.java`.  
    - *Follow-Up:* What index trade-off happens if `UPPER(email)` runs on millions of rows without lowercasing on write? (`AuthService.register` also normalizes `email.trim().toLowerCase()`!)
56. **Q56. Explain `@EntityGraph(attributePaths = {"files", "owner"})` vs N+1 queries.**  
    - *Spoken:* Fetching a project and lazily reading `files` one by one would issue extra SQL queries; `@EntityGraph` tells Hibernate to issue a single `LEFT JOIN` fetching project, owner, and files together.  
    - *Technical Reasoning:* Keeps `GET /api/projects/{id}` fast (`1` query) while `listUserProjects` loads lightweight summaries cleanly without files.  
    - *CodeAnywhere Example:* `ProjectRepository.findWithFilesById`.  
    - *Follow-Up:* How is child file order deterministic? (`@OrderBy("filePath ASC")` on `Project.files`.)
57. **Q57. Explain `DATETIME(6)` + `serverTimezone=UTC` + `hibernate.jdbc.time_zone: UTC`.**  
    - *Spoken:* Stores microsecond `Instant` timestamps explicitly in UTC past year 2038 without local server clock or daylight-saving bugs.  
    - *Technical Reasoning:* Prevents MySQL `TIMESTAMP` Y2038 limits and session timezone conversions.  
    - *CodeAnywhere Example:* `application.yml`, `V1__init_schema.sql`.  
    - *Follow-Up:* Why normalize PostgreSQL timestamps with `AT TIME ZONE 'UTC'` in `migrate-postgres-to-mysql.py`?
58. **Q58. How do B-tree indexes `idx_projects_owner_id` and `idx_project_files_project_id` speed up queries?**  
    - *Spoken:* Instead of full-table scans when loading a user's projects or a project's files, MySQL traverses B-tree indexes in $O(\log N)$ time.  
    - *Technical Reasoning:* Explicit index names in Flyway keep DDL clean and consistent across MySQL and H2.  
    - *CodeAnywhere Example:* `mysql/V1__init_schema.sql` lines 20 & 34.  
    - *Follow-Up:* What query uses `uq_project_file_path` as an index automatically? (`existsByProjectIdAndFilePath`)
59. **Q59. Explain how Acid Transactions & `@Transactional` protect `ProjectService`.**  
    - *Spoken:* Mutating methods run atomically inside InnoDB transactions—if sanitization, conflict detection, or constraint checks throw a `RuntimeException`, all partial changes roll back completely.  
    - *Technical Reasoning:* Tested explicitly with `TestTransaction.flagForRollback()` in `MySqlTestcontainersIntegrationTest` and mid-TX failure drills in `migrate-postgres-to-mysql.py`.  
    - *CodeAnywhere Example:* `ProjectService.java`, `MySqlTestcontainersIntegrationTest.java`.  
    - *Follow-Up:* What does `readOnly = true` optimize on read endpoints?
60. **Q60. Why separate `MYSQL_USER` (`codeanywhere`) from `MYSQL_ROOT_PASSWORD` in production Compose?**  
    - *Spoken:* The backend API connects using a least-privilege user granted privileges only on `codeanywhere.*`, keeping administrative root credentials solely for maintenance/backups.  
    - *Technical Reasoning:* Verified live with `SHOW GRANTS FOR CURRENT_USER()` in `codeanywhere-mysql-prod`.  
    - *CodeAnywhere Example:* `docker-compose.prod.yml` lines 14–17 & 85–86.  
    - *Follow-Up:* Why does MySQL publish zero host ports in `docker-compose.prod.yml`?
61. **Q61. Why did `mysqldump` need `--hex-blob`, `--single-transaction`, and `MYSQL_PWD`?**  
    - *Spoken:* `--hex-blob` keeps `BINARY(16)` UUID primary keys safe from UTF-8 stream corruption (`ERROR 1062`), `--single-transaction` gives consistent non-blocking InnoDB snapshots, and `MYSQL_PWD` env avoids password leaks in `ps aux`.  
    - *Technical Reasoning:* Adding atomic `.tmp` staging + `gzip -t` + post-restore 3-table verification in `backup-db.sh` / `restore-db.sh` prevents corrupt archive false positives.  
    - *CodeAnywhere Example:* `scripts/backup-db.sh` & `scripts/restore-db.sh`, verified on live `2,164`-byte drill.  
    - *Follow-Up:* Why do scheduled `mysqldump` backups still need binary logs (`binlog`) for Point-in-Time Recovery?
62. **Q62. How does `scripts/migrate-postgres-to-mysql.py` migrate source code and validate integrity?**  
    - *Spoken:* Exports PostgreSQL tables as UTF-8 JSON lines with UTC timestamps, validates UUIDs, hex-encodes arbitrary code strings via `CONVERT(UNHEX(...) USING utf8mb4)`, imports inside one `START TRANSACTION; ... COMMIT;`, and verifies row counts + `LEFT JOIN` zero-orphan FKs.  
    - *Technical Reasoning:* Handles quotes, backslashes, newlines, emojis, `>64 KB` files, empty DBs, idempotent retries, and full rollback on SQL errors without touching original PG volumes.  
    - *CodeAnywhere Example:* Verified live (`users=2, projects=3, project_files=4, orphan_projects=0, orphan_files=0`).  
    - *Follow-Up:* What happens if someone runs the migration script twice in a row? (`ON DUPLICATE KEY UPDATE` keeps exact counts!)
63. **Q63. Why keep `db/migration/V1__init_schema.sql` (PostgreSQL) untouched while adding `db/migration/mysql/`?**  
    - *Spoken:* Editing historical PostgreSQL migrations breaks Flyway checksums on existing PG deployments; isolating MySQL DDL under `classpath:db/migration/mysql` cleanly separates dialects and preserves rollback history.  
    - *Technical Reasoning:* Matches Flyway multi-vendor migration best practices.  
    - *CodeAnywhere Example:* `application.yml` `flyway.locations: classpath:db/migration/mysql`.  
    - *Follow-Up:* What happens in production if someone edits `mysql/V1__init_schema.sql` after Flyway applied it?
64. **Q64. Explain `spring.jpa.hibernate.ddl-auto: validate` vs `update`.**  
    - *Spoken:* `validate` forces Hibernate to fail startup if Java entities drift from Flyway SQL tables rather than silently altering production tables (`update`).  
    - *Technical Reasoning:* Hardened across both `application.yml` and `application-mysql.yml`.  
    - *CodeAnywhere Example:* `application-mysql.yml` line 11.  
    - *Follow-Up:* What caught the `TEXT` vs `LONGTEXT` mismatch during migration? (`ddl-auto: validate` + `MySqlTestcontainersIntegrationTest`!)
65. **Q65. Why prefer parameterized JPA repository methods over string-concatenated native SQL?**  
    - *Spoken:* Spring Data JPA binds inputs as JDBC `?` prepared-statement parameters automatically, neutralizing SQL injection even inside search identifiers or file paths.  
    - *Technical Reasoning:* Tested with adversarial strings and verified in `MySqlTestcontainersIntegrationTest`.  
    - *CodeAnywhere Example:* `UserRepository`, `ProjectRepository`, `ProjectFileRepository`.  
    - *Follow-Up:* If you later wrote a custom `@Query(nativeQuery = true)`, how would you avoid SQL injection?

### Part E — 10 Docker & System Design Questions

66. **Q66. Explain the three Docker Compose networks in `docker-compose.prod.yml` and why `internal: true` matters.**  
    - *Spoken:* `public-net` handles Caddy/Nginx/Backend ingress, `db-net` (`internal: true`) isolates MySQL, and `execution-net` (`internal: true`) isolates the execution worker—blocking external internet routing from DB and worker directly.  
    - *Technical Reasoning:* Verified via `docker network inspect` (`Internal=True`) and container `python socket` probes.  
    - *CodeAnywhere Example:* `docker-compose.prod.yml` lines 164–172.  
    - *Follow-Up:* Why can `codeanywhere-worker-prod` still spawn compiler containers via `docker.sock` even on `internal: true`?
67. **Q67. List the exact container hardening flags built by `DockerCommandBuilder`.**  
    - *Spoken:* `--rm`, `--network=none`, `--memory=128m`, `--memory-swap=128m`, `--cpus=0.5`, `--pids-limit=64`, `--ulimit=nofile=512:512`, `--read-only`, `--tmpfs=/tmp:size=32m,nosuid,nodev,exec,uid=65534,gid=65534`, `-v <dir>:/code:ro`, `--user=65534:65534`, `--security-opt=no-new-privileges`, `--cap-drop=ALL`, `--log-driver=none`, `HOME=/tmp`.  
    - *Technical Reasoning:* Defends against fork bombs, memory exhaustion, network exfiltration, SUID escalation, and host filesystem tampering.  
    - *CodeAnywhere Example:* `DockerCommandBuilder.java` + `DockerCommandBuilderTest.java`.  
    - *Follow-Up:* What exit code returns when Python tries allocating 200 MB under `--memory=128m --memory-swap=128m`? (`137` SIGKILL OOM)
68. **Q68. Why does the production `backend` container run as `appuser` with `read_only: true` and `cap_drop: [ALL]`?**  
    - *Spoken:* Even if an attacker exploited an HTTP bug in Spring Boot, read-only rootfs (`noexec` `/tmp` tmpfs), dropped Linux capabilities, and **no** Docker socket stop binary tampering or host takeover.  
    - *Technical Reasoning:* Verified live with `docker inspect codeanywhere-backend-prod` (`Mounts=[]`).  
    - *CodeAnywhere Example:* `docker-compose.prod.yml` lines 72–80.  
    - *Follow-Up:* Why did `execution-worker` need `exec` on sandbox `/tmp` tmpfs while `backend` uses `noexec`?
69. **Q69. Explain why single-host `docker.sock` on `execution-worker` restricts public multi-tenant launch.**  
    - *Spoken:* Because the worker shares the host Linux kernel and Docker daemon socket with MySQL on one VPS, a container/kernel zero-day could compromise the host. Public scale requires moving workers to isolated VMs running Firecracker, gVisor, or rootless Docker.  
    - *Technical Reasoning:* Honest threat-model boundary distinguishing trusted-tester beta from arbitrary public execution.  
    - *CodeAnywhere Example:* `docs/SECURITY_AND_LIMITATIONS.md` & `CLOUD_DEPLOYMENT_UBUNTU_24.04.md` Section 9.  
    - *Follow-Up:* What changes in `.env` when you move `execution-worker` onto a separate VPC VM? (`EXECUTION_WORKER_URL`)
70. **Q70. What happens if 100 concurrent users click Run on distinct IPs?**  
    - *Spoken:* `5` execute immediately, `20` enter `ArrayBlockingQueue(20)` (failing if waiting `>5,000ms`), and the remaining `75` get `HTTP 429 QUEUE_FULL` immediately via `AbortPolicy` without crashing the JVM.  
    - *Technical Reasoning:* Bounded queuing protects latency and server availability under overload.  
    - *CodeAnywhere Example:* `ExecutionService.java` lines 76–104.  
    - *Follow-Up:* Why wasn't this queue shared across multiple backend replicas yet?
71. **Q71. How does the IDE behave if `execution-worker` crashes or restarts?**  
    - *Spoken:* Auth, project/file saving, React preview, and Gemini AI stay 100% healthy; code runs return clean `HTTP 503 DOCKER_UNAVAILABLE` until Compose's `restart: always` heals the worker (tested live: `503` -> `200 RECOVERED`).  
    - *Technical Reasoning:* Loose HTTP boundary prevents execution worker faults from crashing the core Spring Boot API.  
    - *CodeAnywhere Example:* `RemoteExecutionWorkerClient.java` + `GlobalExceptionHandler.java`.  
    - *Follow-Up:* How long does `backend` wait for `execution-worker` TCP connect before failing fast? (`3,000ms`)
72. **Q72. Explain Caddy + Nginx reverse-proxy roles in `docker-compose.prod.yml`.**  
    - *Spoken:* Caddy terminates public HTTPS (`443`), redirects HTTP (`80` -> `308`), injects HSTS, and manages Let's Encrypt ACME certificates in `caddy_data`; Nginx serves built React static assets and forwards `/api/*` to Spring Boot (`proxy_read_timeout 45s`).  
    - *Technical Reasoning:* Clean separation of TLS termination from SPA routing and API reverse proxying.  
    - *CodeAnywhere Example:* `Caddyfile`, `nginx.conf`, `Dockerfile.frontend`.  
    - *Follow-Up:* Why configure `TRUSTED_PROXIES=172.16.0.0/12,10.0.0.0/8` behind Caddy and Nginx?
73. **Q73. How do multi-stage builds shrink `backend/Dockerfile` and `Dockerfile.frontend` images?**  
    - *Spoken:* Stage 1 uses Maven/Node SDKs to compile `app.jar` and `dist/` static files (caching dependencies first via `pom.xml`/`package*.json`), while Stage 2 copies only runtime artifacts into lean Alpine JRE/Nginx images.  
    - *Technical Reasoning:* Smaller image size, faster pulls, and no compilers/build tools shipped in production web containers.  
    - *CodeAnywhere Example:* `backend/Dockerfile`, `Dockerfile.frontend`.  
    - *Follow-Up:* Why does `backend/Dockerfile` install `docker-cli`? (Required by the shared worker image when `worker` profile runs!)
74. **Q74. Describe your GitHub Actions CI pipeline (`.github/workflows/ci.yml`).**  
    - *Spoken:* Runs on push/PR to `main` and manual dispatch with two parallel jobs: Backend (Java 21 Temurin + Maven cache + `mvn clean test` with Testcontainers Docker + artifact upload) and Frontend (Node 20 + `npm ci` + `lint` + `test` + `build` + bundle leak scan).  
    - *Technical Reasoning:* Enforces regression tests, MySQL Testcontainers compatibility, and leak hygiene automatically on every PR.  
    - *CodeAnywhere Example:* `.github/workflows/ci.yml`.  
    - *Follow-Up:* Why avoid `git push` fake badges until the first real GitHub Actions run completes?
75. **Q75. How would you scale CodeAnywhere horizontally across 3 backend instances and 10 worker nodes?**  
    - *Spoken:* Replace JVM-local `RateLimitFilter` with Redis counters, move execution from synchronous HTTP to RabbitMQ/SQS feeding autoscaling gVisor/Firecracker Worker VMs, add MySQL read replicas behind ProxySQL, and put Vite bundles + UMD scripts on a CDN.  
    - *Technical Reasoning:* Eliminates the three single-node bottlenecks (`RateLimitFilter` map, synchronous `5`-slot executor, single MySQL primary).  
    - *CodeAnywhere Example:* Architecture roadmap in `FINAL_INTERVIEW_READINESS_REPORT.md` & `CLOUD_DEPLOYMENT_UBUNTU_24.04.md`.  
    - *Follow-Up:* Why would `JWT` validation still work across 3 stateless Spring Boot replicas without sticky sessions?

### Part F — 10 React & Frontend Questions

76. **Q76. Why did you split `src/App.jsx` (`1,742` lines) into `src/components/*.jsx` without adding Redux/Zustand?**  
    - *Spoken:* Extracting `AuthModal`, `LandingPage`, `ProjectExplorer`, `AiAssistantPanel`, `EditorToolbar`, and `OutputPanel` keeps each view focused and testable, while React hooks in `App.jsx`/`EditorPage` handle shared editor/project state cleanly without extra boilerplate.  
    - *Technical Reasoning:* Avoids unnecessary dependency overhead and preserves existing API/design contracts cleanly.  
    - *CodeAnywhere Example:* `src/App.jsx` + `src/components/*.jsx`.  
    - *Follow-Up:* How did you enforce Fast Refresh lint compliance (`react-refresh`) when sharing inline styles? (`src/ideStyles.js`)
77. **Q77. How does Monaco Editor integrate cleanly with theme toggles, tab switching, and dirty state?**  
    - *Spoken:* Controlled `value={code}`, dynamic `theme` (`vs-dark`/`light`), inferred `language`, `automaticLayout: true`, and `onChange` updating `draftContents[activeFile.id]` and `dirtyFiles` (`nextVal !== activeFile.content`).  
    - *Technical Reasoning:* `automaticLayout: true` automatically resizes Monaco cleanly when Explorer/AI drawers open/close on desktop, tablet, or mobile.  
    - *CodeAnywhere Example:* `src/App.jsx` `Editor` props + `inferLanguageFromFilename`.  
    - *Follow-Up:* Why show `"*"` only when `nextVal !== (activeFile.content ?? "")` instead of setting dirty permanently on first keystroke?
78. **Q78. How do keyboard shortcuts `Ctrl/Cmd+S` and `Ctrl/Cmd+Enter` stay responsive without stale closures?**  
    - *Spoken:* Both `handleSaveActiveFile` and `handleRun` are wrapped in `useCallback` with their latest dependencies (`code`, `activeFile`, `stdinInput`), and a global `keydown` `useEffect` registers/cleans up cleanly with `[handleSaveActiveFile, handleRun]`.  
    - *Technical Reasoning:* `e.preventDefault()` prevents browser Save Page dialog (`Ctrl+S`), saving the latest editor state cleanly.  
    - *CodeAnywhere Example:* `src/App.jsx` lines 511–524.  
    - *Follow-Up:* What does `useMemo` optimize for `authHeaders` and `hasUnsavedChanges`?
79. **Q79. Explain how `AuthModal` handles accessibility and `Escape` dismissal.**  
    - *Spoken:* Uses `role="dialog"`, `aria-modal="true"`, `aria-labelledby`, explicit `aria-label` on inputs/close button, and a `keydown` listener closing cleanly on `Escape`.  
    - *Technical Reasoning:* Paired with `:focus-visible` outlines in `src/index.css` for keyboard navigation.  
    - *CodeAnywhere Example:* `src/components/AuthModal.jsx` + verified in `src/components.test.js`.  
    - *Follow-Up:* Why include `type="button"` on non-submit buttons inside Explorer and Header? (Stops accidental `<form>` submissions!)
80. **Q80. How do tablet (`<= 900px`) and mobile (`<= 768px`) responsive layouts avoid crushing Monaco Editor?**  
    - *Spoken:* Below `768px`, `.ide-sidebar-panel` switches from static flex column to `position: fixed; left: 50px` overlay drawer and `.ide-header` wraps (`flex-wrap: wrap`), keeping the Monaco editor full-width underneath.  
    - *Technical Reasoning:* Verified cleanly on `768x1024` tablet and `375x812` mobile viewports with zero horizontal overflow.  
    - *CodeAnywhere Example:* `src/index.css` lines 956–987.  
    - *Follow-Up:* Why pass `width: min(260px, calc(100vw - 50px))` on mobile drawers?
81. **Q81. How does `AbortSignal.timeout` improve UX if backend execution or Gemini hangs?**  
    - *Spoken:* Frontend `fetch` passes `AbortSignal.timeout(30_000)` on `/api/execute` and `35_000` on `/api/ai/*`, catching `TimeoutError` in `try/catch` to clear `isRunning`/`isAiLoading` spinners and show a clear message.  
    - *Technical Reasoning:* Client-side timeouts stop UI spinners from hanging indefinitely if mobile/network connections drop mid-flight.  
    - *CodeAnywhere Example:* `src/App.jsx` lines 441–505 & 545–570.  
    - *Follow-Up:* Why wrap `isRunning` / `isAiLoading` reset inside `finally`?
82. **Q82. How does `buildReactPreviewHtml` strip ES module syntax cleanly for UMD Babel?**  
    - *Spoken:* Regexes remove `import ... from 'react'` and rewrite `export default function App` / `export default` into global UMD `App` before wrapping code inside `<script id="user-jsx-source" type="text/plain">`.  
    - *Technical Reasoning:* Escapes `</script` sequences so user JSX strings cannot break out of the script element.  
    - *CodeAnywhere Example:* `src/ideHelpers.js` + `src/ideHelpers.test.js`.  
    - *Follow-Up:* Why pass raw `<!doctype html` documents straight through?
83. **Q83. How does `EditorPage` fetch user projects on login and clear state on logout?**  
    - *Spoken:* A `useEffect` watches `authToken`; when set it fetches `GET /api/projects` (and restores `initialProjectId`), and when `authToken` becomes `""` on logout it immediately clears `projects`, `activeProject`, `activeFile`, and `openTabs`.  
    - *Technical Reasoning:* Prevents previous user project state from ever flashing on screen after signing out.  
    - *CodeAnywhere Example:* `src/App.jsx` lines 225–265.  
    - *Follow-Up:* How do you cancel stale in-flight fetches on rapid logout/unmount? (`let cancelled = false` cleanup!)
84. **Q84. How did you add component tests (`src/components.test.js`) without adding Jest/jsdom dependencies?**  
    - *Spoken:* Used Node 22's built-in `node --test` runner paired with `esbuild` (already inside Vite's `node_modules`) and `react-dom/server`'s `renderToStaticMarkup` to verify rendered DOM structure, accessibility attributes, `dirtyFiles`, `sandbox="allow-scripts"`, and AI loading locks.  
    - *Technical Reasoning:* Keeps `package-lock.json` minimal while raising frontend test coverage from 4 to 10 automated checks in CI.  
    - *CodeAnywhere Example:* `src/components.test.js` (`10/10` passing).  
    - *Follow-Up:* What was the hook-version resolution bug you hit with `esbuild` temp bundles and how did you fix it? (Two copies of `react` resolved across `os.tmpdir()` vs project `node_modules`!)
85. **Q85. How does `EditorPage` infer language automatically when adding or opening a file?**  
    - *Spoken:* `inferLanguageFromFilename` matches `.py`, `.java`, `.cpp`, `.ts`, `.jsx`, etc., updating Monaco syntax highlighting and pre-populating matching starter boilerplate on new files.  
    - *Technical Reasoning:* Keeps multi-language workspaces natural (`Main.java` -> Java, `calc.py` -> Python) while preserving fallback language for `.txt`/`.md`.  
    - *CodeAnywhere Example:* `src/ideHelpers.js` line 71.  
    - *Follow-Up:* What happens on rename (`buildRenamedFilePath`) for nested file paths like `src/Main.java` -> `App.java`?

### Part G — 10 Difficult Debugging Scenarios (Actual & Architecture-Grounded)

86. **Q86. Debugging Scenario 1: Live `gemini-2.5-flash` returned HTTP `404` while mocked unit tests passed `100%`.**  
    - *Spoken:* Mocked HTTP tests didn't know Google retired `gemini-2.5-flash` for new keys (`404` -> `502`). Inspecting container logs and querying Google's `ListModels` endpoint identified `gemini-3.5-flash-lite`, fixed cleanly via `GEMINI_MODEL` env/config.  
    - *Technical Reasoning:* Never trust unit mocks alone for external API model names—always verify live provider discovery and keep model IDs configurable.  
    - *CodeAnywhere Example:* `GeminiConfig.java`, `application.yml`, verified live across all 5 endpoints (`HTTP 200`).  
    - *Follow-Up:* What HTTP status does CodeAnywhere return when `GEMINI_API_KEY` is blank vs invalid? (`503` vs `502`)
87. **Q87. Debugging Scenario 2: Live Gemini read timeout returned HTTP `502` instead of `504`.**  
    - *Spoken:* Real `RestClient` threw a `RestClientException` wrapping the timeout outside `ResourceAccessException`, hitting a separate catch block that lacked `hasTimeoutCause(ex)`. Unifying exception handling in `catch (RestClientException ex)` fixed `504 AI_TIMEOUT`.  
    - *Technical Reasoning:* Wire-level stubs expose framework exception hierarchies that injected unit mock exceptions hide.  
    - *CodeAnywhere Example:* `GeminiService.java` lines 200–219 & `GeminiServiceTest.java`.  
    - *Follow-Up:* How does `hasTimeoutCause` walk the cause chain cleanly?
88. **Q88. Debugging Scenario 3: MySQL `mysqldump` restore failed with `ERROR 1062` / corrupted UUIDs.**  
    - *Spoken:* Piping raw `BINARY(16)` UUID columns through UTF-8 text dumps turned bytes `>= 0x80` into `0xEFBFBD` (`U+FFFD`). Adding `--hex-blob` to `mysqldump` emits safe ASCII `0x...` hex literals, verified cleanly across delete + restore + backend restart drills.  
    - *Technical Reasoning:* Binary keys must ALWAYS use hex encoding in text-based SQL dumps.  
    - *CodeAnywhere Example:* `scripts/backup-db.sh` line 21 & `DATABASE_RECOVERY_TEST.md`.  
    - *Follow-Up:* What extra validation did you add to `backup-db.sh` and `restore-db.sh` during stabilization? (Atomic `.tmp`, `gzip -t`, post-restore 3-table check!)
89. **Q89. Debugging Scenario 4: `src/Main.java` vs `src/main.java` failed on default MySQL 8.4 servers.**  
    - *Spoken:* Default MySQL 8.4 uses case-insensitive `utf8mb4_0900_ai_ci`, causing unique index `uq_project_file_path` to reject `src/main.java` as a duplicate of `src/Main.java`. Adding `--collation-server=utf8mb4_0900_as_cs` + Flyway `V2__enforce_case_sensitive_file_paths.sql` (`/*!80000 ... */`) solved it on both Compose and vanilla MySQL 8.4 without breaking H2 tests.  
    - *Technical Reasoning:* Verified against stock `mysql:8.4` Testcontainers (`COLLATION_NAME = 'utf8mb4_0900_as_cs'`).  
    - *CodeAnywhere Example:* `V2__enforce_case_sensitive_file_paths.sql`, `MySqlTestcontainersIntegrationTest.java`.  
    - *Follow-Up:* Why did `V2` include `SELECT 1;` ahead of `/*!80000 ... */`? (Ensures H2 executes a benign non-empty Flyway SQL statement cleanly!)
90. **Q90. Debugging Scenario 5: Hibernated JPA `ddl-auto: validate` failed migrating `TEXT` vs `LONGTEXT` and `BINARY(16)`.**  
    - *Spoken:* MySQL `TEXT` capped files at 64 KB while Hibernate mapped `UUID` differently across H2 vs MySQL under `ddl-auto: validate`. Adding `@JdbcTypeCode(SqlTypes.BINARY)` (`BINARY(16)`) and `columnDefinition = "LONGTEXT"` synchronized Hibernate validation cleanly across both engines.  
    - *Technical Reasoning:* Explicit JDBC type hints prevent dialect-dependent schema validation drift.  
    - *CodeAnywhere Example:* `User.java`, `Project.java`, `ProjectFile.java`.  
    - *Follow-Up:* How did you test `>64 KB` files against real MySQL 8.4? (`120,000`-char file in `MySqlTestcontainersIntegrationTest` + `75,000`-char file in PG->MySQL drill!)
91. **Q91. Debugging Scenario 6: React preview went completely blank on broken JSX (`<broken>`).**  
    - *Spoken:* Putting raw user JSX inside `<script type="text/babel">` caused Babel parse errors to abort before our inner `try/catch` even ran. Storing code inside `<script type="text/plain">` and calling `Babel.transform` inside `try/catch` displays `.preview-error` cleanly.  
    - *Technical Reasoning:* Never mix untrusted syntax directly into active script execution tags.  
    - *CodeAnywhere Example:* `src/ideHelpers.js` & `ideHelpers.test.js`.  
    - *Follow-Up:* What if user JSX contains a string `"<\/script>"`? (`.replace(/<\/script/gi, "<\\/script")`)
92. **Q92. Debugging Scenario 7: `migrate-postgres-to-mysql.py` failed during refactoring, caught immediately by empty-DB re-test.**  
    - *Spoken:* Removing redundant temp-file code accidentally stripped `def main():`, immediately caught by running our disposable PG-to-MySQL empty-DB test (`NameError`). Fixing `def main():` and re-running proved empty DB, Unicode/quotes/backslashes, >64 KB, idempotent retry, and mid-TX rollback cleanly.  
    - *Technical Reasoning:* Reinforces never trusting edits without re-running end-to-end tests afterward.  
    - *CodeAnywhere Example:* `scripts/migrate-postgres-to-mysql.py`.  
    - *Follow-Up:* Why use `UNHEX` for both UUIDs and arbitrary UTF-8 code content in `migrate-postgres-to-mysql.py`?
93. **Q93. Debugging Scenario 8: Component test failed in Node with `Cannot read properties of null (reading 'useState')`.**  
    - *Spoken:* Bundling components into `os.tmpdir()` caused React hooks to load `~/node_modules/react` while `react-dom/server` loaded project `node_modules/react-dom`—two React instances! Scoping temp bundles inside `node_modules/.codeanywhere-ui-test-*` unified resolution (`10/10` passing).  
    - *Technical Reasoning:* React Rules of Hooks require a single resolved `react` module graph shared with the renderer.  
    - *CodeAnywhere Example:* `src/components.test.js`.  
    - *Follow-Up:* How do we ensure `test.after` cleans temp bundles cleanly?
94. **Q94. Debugging Scenario 9: Python sandbox probe initially flagged `['GPG_KEY']`, and concurrent burst reported 3 containers mid-`--rm`.**  
    - *Spoken:* Checking `[k for k in os.environ if 'KEY' in k]` matched upstream `python:3.11-slim`'s public `GPG_KEY` (zero app secrets present), and polling `docker ps` immediately after 10 concurrent runs caught 3 containers during asynchronous `--rm` teardown (which dropped to `0` containers and `0` temp dirs seconds later).  
    - *Technical Reasoning:* Distinguish base image build variables (`GPG_KEY`) from application secrets (`MYSQL_*`, `JWT_*`, `GEMINI_*`, `WORKER_*`) and account for async `--rm` overlayfs removal.  
    - *CodeAnywhere Example:* Verified in `DockerCommandBuilder.buildSafeDockerEnv()` & live worker cleanup check (`0` remaining containers/dirs).  
    - *Follow-Up:* Where does `DockerExecutionService` force-clean lingering containers even on timeouts? (`cleanupWorkspace` `docker rm -f`)
95. **Q95. Debugging Scenario 10: `RateLimitFilter` blocked our own test script (`429`) right after running 15 sandbox tests.**  
    - *Spoken:* Because `RateLimitFilter` enforces `15/min` per client IP on `/api/execute` *before* `JwtAuthenticationFilter`, hitting 15 executions within 60s tripped `429` even across different user tokens—confirming rate limits cannot be bypassed by creating multiple accounts from one IP!  
    - *Technical Reasoning:* Per-IP sliding-window enforcement protects execution capacity ahead of JWT parsing overhead.  
    - *CodeAnywhere Example:* `RateLimitFilter.java` + `RateLimitFilterTest.java`.  
    - *Follow-Up:* How does `TRUSTED_PROXIES` keep all users behind Nginx/Caddy from hitting that same `15/min` bucket?

---

## 4. Final Interview Readiness Verdict & Must-Know Explanation

- **Updated Assessment:** **Strong Fresher Interview Ready (`8.6 / 10` after Stabilization)** — Adds GitHub Actions CI (`.github/workflows/ci.yml`), explicit `V2` MySQL case-sensitive collation hardening across stock/managed MySQL 8.4 servers, atomic/validated MySQL backup/restore scripts, modularized React components (`src/components/*.jsx`) with `10/10` automated frontend tests (`eslint` + Node UI tests + `vite build`), updated 4–5 minute demo script, and verified `66/66` backend tests.
- **What Remains Open Before Calling GitHub Fully Synced:** Commit cleanly and verify `git push origin main` succeeds (so `.github/workflows/ci.yml` executes live on GitHub Actions) + future multi-host Worker VM/Redis/component RTL improvements.

### Spoken Script & Non-Negotiable Questions Before Tomorrow's Interview

> **"If an interviewer asks me to explain CodeAnywhere from frontend to backend, database, authentication, Docker execution and Gemini AI, what exactly should I say, and which technical questions must I be able to answer without looking at the code?"**

**What Exactly to Say (60–90 Second Clear Walkthrough):**
> *"CodeAnywhere is a full-stack online IDE and sandboxed code execution platform built with **React 19, Vite, and Monaco Editor** on the frontend and **Java 21 + Spring Boot 3.3.4 + MySQL 8.4 LTS** on the backend.*
> *On the frontend, modular components (`AuthModal`, `LandingPage`, `ProjectExplorer`, `AiAssistantPanel`, `EditorToolbar`, `OutputPanel`) manage multi-file workspaces, per-tab unsaved drafts with `*` indicators and `beforeunload` warnings, `Ctrl+S`/`Ctrl+Enter` shortcuts, and relative `/api/*` calls proxied through Vite in dev or Nginx + Caddy HTTPS in prod. Web previews (`React / HTML`) transpile client-side inside an opaque `<iframe sandbox="allow-scripts">` so preview scripts never access parent `localStorage` tokens.*
> *For auth and persistence, passwords use **BCrypt (cost 12)**, logins issue stateless **HS256 JWTs**, and **MySQL 8.4** stores `users`, `projects`, and `project_files` managed strictly by **Flyway** (`V1` schema + `V2` `utf8mb4_0900_as_cs` case-sensitive path hardening), `BINARY(16)` UUIDs, and `LONGTEXT` content, with owner checks (`403`) on every endpoint.*
> *For code execution, the public Spring Boot API has **no Docker socket** (`read_only`, non-root `appuser`). Requests pass `RateLimitFilter` (`15/min`) and a bounded `ThreadPoolExecutor` (`5` workers / `20` queue) before reaching an internal `execution-worker` over `execution-net` (`X-Worker-Token`). That worker builds argument-array `ProcessBuilder` commands to spawn non-root `--network=none --read-only` containers (`128 MB` RAM, `64` PIDs, `10s` timeout kill), draining stdout/stderr concurrently with Java 21 virtual threads and falling back to Piston only if Docker itself is unavailable. Finally, `/api/ai/*` proxies requests server-side via Spring `RestClient` to `gemini-3.5-flash-lite` with size/timeout (`504`) guards so `GEMINI_API_KEY` never leaves the backend."*

**12 Technical Questions You MUST Answer Without Looking at Code:**
1. Walk through every container flag in `DockerCommandBuilder` (`--network=none`, `--read-only`, `--tmpfs`, `--user=65534:65534`, `--cap-drop=ALL`, `--memory-swap`, `--pids-limit`).
2. Why does the production `backend` API container NOT mount `/var/run/docker.sock`, and why is `execution-worker` still only suitable for trusted testers rather than anonymous public traffic?
3. What happens when 50 simultaneous users click `Run` (`RateLimitFilter` + `ThreadPoolExecutor(5, 5, 20)` + `maxQueueWaitMs=5000ms` + `AbortPolicy` `429`)?
4. How does `DockerExecutionService` handle `stdin` EOF and avoid OS pipe deadlocks on huge `stdout`/`stderr` outputs (virtual threads + `CharsetDecoder` UTF-8 truncation)?
5. When (and ONLY when) does Piston fallback trigger vs returning `COMPILATION_ERROR` or `RUNTIME_ERROR`?
6. Why did MySQL 8.4 require `BINARY(16)`, `LONGTEXT`, `DATETIME(6)`, `V2` `utf8mb4_0900_as_cs`, and `mysqldump --hex-blob`?
7. Explain how `users -> projects -> project_files`, `@EntityGraph`, `open-in-view: false`, and `ProjectService` ownership checks prevent N+1 queries and IDOR (`403`).
8. Why use Flyway + `ddl-auto: validate` instead of `ddl-auto: update`?
9. Why is CSRF disabled safely with `Authorization: Bearer` headers, and how does `RateLimitFilter` stop spoofed `X-Forwarded-For` headers (`TRUSTED_PROXIES` right-to-left parsing)?
10. Why does `React / HTML` live preview run in `<iframe sandbox="allow-scripts">` without `allow-same-origin`, and how are compile-time JSX syntax errors displayed safely?
11. How does `GeminiService` handle missing keys (`503`), rate limits (`429`), bad upstream/keys (`502`), timeouts (`504`), and secret containment?
12. What real bugs did you personally diagnose from live testing (`RestClientException` timeout `502`->`504`, blank JSX preview, MySQL `TEXT`/`--hex-blob`/case-sensitive paths)?
