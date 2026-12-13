# CodeAnywhere — 4–5 Minute Project Demonstration Script

**Target Duration:** `4:00 – 4:45` | **Recommended Screen:** `1280x800` (Dark theme) | **Important Scope Note:** CodeAnywhere stores multi-file workspaces per project in MySQL 8.4 and executes the **currently active file** inside its isolated runtime sandbox (do not claim or demonstrate cross-file multi-module compilation).

---

## Pre-Demo Checklist
1. Ensure MySQL 8.4, `execution-worker`, Spring Boot `backend`, and `frontend` are running and healthy (`docker compose -f docker-compose.prod.yml up -d` on `http://127.0.0.1:8080` or local dev on `http://localhost:5173`).
2. Pre-pull runtime images (`eclipse-temurin:21-jdk-alpine`, `python:3.11-slim`, etc.) so execution runs smoothly without cold Docker Hub pulls.
3. Have a synthetic demo username/email ready (e.g., `demo_student` / `demo_student@example.com` / `DemoPass123!`) — never use personal passwords or expose `.env` / `GEMINI_API_KEY`.

---

### Step 1: Landing Page & Application Overview (`0:00 – 0:25`)
- **UI Action:** Open `http://127.0.0.1:8080/` (or `http://localhost:5173/`). Point out the top nav (`Home`, `Features`, `Languages`, `About`), theme toggle (`Light`/`Dark`), `Sign In`, and language cards (`Python`, `JavaScript`, `Java`, `C++`, `React`). Switch to Dark theme.
- **Expected Result:** Smooth animated landing page renders in dark mode with zero console errors.
- **What to Say:** *"This is CodeAnywhere, a full-stack cloud IDE and sandboxed code execution platform I built with React 19, Monaco Editor, Java 21, Spring Boot 3, MySQL 8.4, and Docker. Users can organize persistent multi-file workspaces, run 10 languages inside isolated containers, preview React snippets safely in-browser, and query a server-side Gemini AI assistant."*
- **Technical Concept:** Client/server separation (`LandingPage.jsx`, CSS variables theme persistence in `localStorage`).
- **Possible Failure & Recovery:** If Vite/Nginx isn't reachable, check `docker compose ps` health status and refresh.

### Step 2: Account Registration / Login (`0:25 – 0:50`)
- **UI Action:** Click **Sign In**, click **Sign up**, enter synthetic demo user `demo_recruiter` / `demo_recruiter@example.com` / `DemoPass123!`, submit (`Create Account`), then click **Start Coding**.
- **Expected Result:** `POST /api/auth/register` returns `HTTP 201`, navbar displays `demo_recruiter`, and editor opens cleanly.
- **What to Say:** *"Authentication hashes passwords with BCrypt (cost 12) and issues stateless HS256 JWT tokens validated by `JwtAuthenticationFilter`. Every subsequent workspace API checks project ownership against the authenticated principal."*
- **Technical Concept:** Stateless JWT auth + BCrypt (`AuthController`, `AuthService`, `JwtService`).
- **Possible Failure & Recovery:** If username/email already exists (`HTTP 409 CONFLICT`), toggle **Sign in** and authenticate with existing demo credentials.

### Step 3: Create a Multi-File Project (`0:50 – 1:10`)
- **UI Action:** In Explorer (`New project...`), type `PlacementDemo` and click `+` (**Create Project**).
- **Expected Result:** `POST /api/projects` (`201`) + starter file `main.js` created automatically; `SAVED PROJECTS (1)` updates with status `"Project created."`.
- **What to Say:** *"Projects and files persist in MySQL 8.4 managed by Flyway migrations (`V1` and `V2`), using `BINARY(16)` UUID keys and strict owner checks so no user can view or edit another user's files."*
- **Technical Concept:** Relational schema (`users -> projects -> project_files`), JPA `@EntityGraph`, owner authorization (`403` IDOR prevention).
- **Possible Failure & Recovery:** Empty project name stays ignored cleanly; if session expired (`401`), click `Sign In` cleanly.

### Step 4: Create & Edit Multiple Files + Save State (`1:10 – 1:40`)
- **UI Action:** Type `Main.java` in `Add file`, click `+`. Replace starter code with a `Scanner(System.in)` greeting program reading one line and printing `"Hello from Java, " + name`. Show `*` dirty indicators on the tab (`Main.java *`), Explorer item, and **Save \*** button. Press `Ctrl+S` (or click **Save \***). Add `calc.py` (`print("Squares:", [x*x for x in range(1, 5)])`) and save it.
- **Expected Result:** Tab switching preserves unsaved drafts (`draftContents`), saving dispatches `PUT /api/projects/{id}/files/{fileId}` (`200`), and `*` clears (`"Saved Main.java"`).
- **What to Say:** *"Notice how `App.jsx` tracks per-tab drafts and dirty state with `beforeunload` warnings so switching files never loses edits, while `Ctrl+S` commits to MySQL `LONGTEXT` columns (up to 200 KB per file) with case-sensitive path uniqueness (`utf8mb4_0900_as_cs`)."*
- **Technical Concept:** Controlled React state (`draftContents`, `dirtyFiles`), MySQL `LONGTEXT` & collation hardening (`V2`).
- **Possible Failure & Recovery:** Adding duplicate filename shows clean `HTTP 409` banner (`"A file already exists at path: ..."`).

### Step 5: Java Execution with Custom Stdin (`1:40 – 2:10`)
- **UI Action:** Switch back to `Main.java` tab. Click **Stdin**, type `Interviewer`, click **Run** (or press `Ctrl+Enter`).
- **Expected Result:** Output displays `Success` badge, `🐳 Docker` badge, `Hello from Java, Interviewer`, and `✓ Finished in <ms>`.
- **What to Say:** *"Running Java writes the active file (`Main.java`) to a temporary directory, queues it in a bounded `ThreadPoolExecutor` (`5` workers, `20`-slot queue), and dispatches it over internal `execution-net` with `X-Worker-Token` to an isolated `execution-worker`. That worker spawns an ephemeral container with `--network=none`, `--read-only`, `128m` memory, `64` PIDs, and UID `65534`—our public API container never touches the Docker socket."*
- **Technical Concept:** Bounded queue backpressure (`429`), worker isolation boundary, cgroups + Linux namespaces, `stdin` EOF closing, virtual-thread stream draining.
- **Possible Failure & Recovery:** If worker is down, backend cleanly attempts optional Piston fallback or returns `503 DOCKER_UNAVAILABLE` UI alert.

### Step 6: Python Execution (`2:10 – 2:25`)
- **UI Action:** Click `calc.py` tab and click **Run**.
- **Expected Result:** Output displays `Success`, `🐳 Docker`, and `Squares: [1, 4, 9, 16]`.
- **What to Say:** *"Each of our 10 server-side runtimes—Python, JS, TypeScript (type-checked via Deno), Java, C, C++, Go, Rust, Ruby, and PHP—runs in its own pinned container image with identical sandbox caps."*
- **Technical Concept:** Language registry (`LanguageService.java`) + uniform `DockerCommandBuilder` argument arrays.
- **Possible Failure & Recovery:** Explain runtime error handling in Step 7 below.

### Step 7: Compilation Error vs Runtime Error Handling (`2:25 – 2:50`)
- **UI Action:** Edit `calc.py` to `print(1 / 0)` and click **Run**. Point out the red `Error` badge, `ZeroDivisionError`, and `[Error type: RUNTIME_ERROR]`. Restore `calc.py` (`Ctrl+Z` / re-type) and save (`Ctrl+S`). *(Optional alternative: remove `;` in `Main.java` to show `COMPILATION_ERROR` vs `RUNTIME_ERROR`.)*
- **Expected Result:** `exitCode != 0`, status `Error`, accurate stderr trace returned immediately without masking via Piston.
- **What to Say:** *"Compilation and runtime failures return the exact container exit code and stderr directly—we never silently mask user bugs by retrying failed code on Piston."*
- **Technical Concept:** `ExecutionService.formatResponse` error classification (`COMPILATION_ERROR` vs `RUNTIME_ERROR` vs `TIMEOUT`).
- **Possible Failure & Recovery:** Always revert temporary test error and click **Save** before refreshing in Step 9.

### Step 8: React Live Preview Isolation (`2:50 – 3:20`)
- **UI Action:** Switch selector to `React / HTML` (or add `App.jsx`), click **Run**, then click **Increment** twice inside the preview box (`Count: 2`). Click **Run** again to reset state (`Count: 0`).
- **Expected Result:** Instant interactive preview with zero `/api/execute` network requests.
- **What to Say:** *"Web code never touches Docker execution. `buildReactPreviewHtml` transforms JSX inside an `<iframe sandbox="allow-scripts">` with no `allow-same-origin`—creating an opaque origin so user scripts cannot read parent `localStorage` JWT tokens."*
- **Technical Concept:** Browser iframe origin sandboxing (`sandbox="allow-scripts"`), compile-time Babel `try/catch` safety (`src/ideHelpers.js`).
- **Possible Failure & Recovery:** Breaking a JSX tag renders a clean `.preview-error` box instead of blanking the iframe.

### Step 9: Gemini AI Explanation (`3:20 – 3:45`)
- **UI Action:** Click the Bot icon in the activity bar to open **Gemini AI** sidebar, ensure `Main.java` or `App.jsx` is open, click **Explain**.
- **Expected Result:** Loading state (`Thinking...`), followed by structured explanation from `gemini-3.5-flash-lite` rendered cleanly.
- **What to Say:** *"AI quick actions hit Spring Boot's `/api/ai/*` endpoints (`RestClient`), keeping `GEMINI_API_KEY` purely server-side with `16 KB` prompt caps, `64 KB` response bounds, `30s` timeouts (`504`), and rate limiting (`20/min`)."*
- **Technical Concept:** Backend API proxy (`GeminiService.java`), server-side secret isolation, upstream error/timeout mapping.
- **Possible Failure & Recovery:** If `GEMINI_API_KEY` is unset or rate-limited (`429`), backend returns a clean `HTTP 503`/`429` JSON error with zero secret exposure.

### Step 10: Browser Reload Persistence (`3:45 – 4:05`)
- **UI Action:** Press browser **Refresh (`F5`)**.
- **Expected Result:** User stays logged in (`demo_recruiter`), `PlacementDemo` reopens automatically, and saved `Main.java` & `calc.py` contents load cleanly from MySQL.
- **What to Say:** *"Refresh restores JWT auth via `/api/auth/me`, fetches owned projects, and reloads the active workspace from MySQL 8.4."*
- **Technical Concept:** `localStorage` JWT + `sessionStorage` UI context + MySQL persistence across reloads.
- **Possible Failure & Recovery:** Clearing browser storage logs the user out cleanly (`Sign In` prompt shown).

### Step 11: Architecture & Honest Limitations Summary (`4:05 – 4:40`)
- **Action:** Briefly summarize using [README.md](../README.md) or [FINAL_ARCHITECTURE_REVIEW.md](./FINAL_ARCHITECTURE_REVIEW.md).
- **What to Say:** *"In production Compose, Caddy terminates HTTPS/HSTS, Nginx serves the static Vite bundle and proxies `/api/*`, the Spring Boot API runs read-only as non-root with zero Docker socket access, MySQL 8.4 sits on internal `db-net` with least-privilege credentials and `--hex-blob` backups, and `execution-worker` sits on internal `execution-net`. Because `execution-worker` still mounts `/var/run/docker.sock` on a single host, this setup is safe for portfolio demos and restricted trusted testers—before accepting unrestricted anonymous public code, the next step is moving workers onto a dedicated VM running gVisor or Firecracker microVMs."*
