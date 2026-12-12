# CodeAnywhere — AI-Powered Online Code Editor

**CodeAnywhere** is a cloud-ready online IDE powered by **React + Monaco Editor** on the frontend and a **Java 21 + Spring Boot 3** backend for sandboxed Docker code execution, Piston cloud fallback, and server-side Google Gemini AI assistance.

---

## Architecture Overview

```text
React + Monaco Editor
       |
       v
Spring Boot REST API
       |
       +---- Docker Execution Service
       |
       +---- Piston Fallback
       |
       +---- Gemini AI Service
       |
       +---- PostgreSQL (when persistence is implemented)
```

---

## Technology Stack

### Backend
- **Java 21** & **Spring Boot 3.3.4**
- **Spring Web** (REST API & `RestClient`)
- **Spring Validation** & **Spring Security** (stateless API, CSP/XSS/frame headers, CORS)
- **Spring Boot Actuator** (`/actuator/health`, `/actuator/info`)
- **Spring Data JPA** + **PostgreSQL 16** (profile-enabled for persistence)
- **Maven** & **Lombok**
- **Docker CLI** (invoked via `ProcessBuilder` with strict argument lists)
- **Piston API** (automatic fallback when Docker daemon is unavailable)
- **Google Gemini API** (server-side AI endpoints)

### Frontend
- **React 19** + **Vite 7**
- **Monaco Editor** (`@monaco-editor/react`)
- **Lucide Icons**

---

## Project Structure

```text
ai-code-editor/
├── backend/
│   ├── src/
│   │   ├── main/java/com/codeanywhere/
│   │   │   ├── CodeAnywhereApplication.java
│   │   │   ├── config/
│   │   │   │   ├── CorsConfig.java
│   │   │   │   ├── DockerConfig.java
│   │   │   │   ├── ExecutionProperties.java
│   │   │   │   ├── GeminiConfig.java
│   │   │   │   ├── PistonProperties.java
│   │   │   │   ├── RateLimitFilter.java
│   │   │   │   └── SecurityConfig.java
│   │   │   ├── controller/
│   │   │   │   ├── AiController.java
│   │   │   │   ├── ExecutionController.java
│   │   │   │   ├── HealthController.java
│   │   │   │   └── LanguageController.java
│   │   │   ├── dto/
│   │   │   ├── exception/
│   │   │   ├── model/
│   │   │   ├── service/
│   │   │   │   ├── DockerExecutionService.java
│   │   │   │   ├── ExecutionService.java
│   │   │   │   ├── GeminiService.java
│   │   │   │   ├── LanguageService.java
│   │   │   │   └── PistonExecutionService.java
│   │   │   └── util/
│   │   │       ├── DockerCommandBuilder.java
│   │   │       └── ExecutionValidator.java
│   │   ├── main/resources/
│   │   │   ├── application.yml
│   │   │   └── application-postgres.yml
│   │   └── test/java/com/codeanywhere/
│   ├── Dockerfile
│   ├── pom.xml
│   └── .env.example
├── src/
│   ├── App.jsx
│   ├── main.jsx
│   └── ...
├── docker-compose.yml
├── package.json
└── vite.config.js
```

---

## Execution Architecture

1. Client submits `{ code, language, input }` to `POST /api/execute`.
2. `ExecutionValidator` validates non-empty code, supported language, non-web language (`react` runs client-side in an iframe), and byte limits for code and stdin.
3. `ExecutionService` dispatches the job to a bounded `ThreadPoolExecutor` (`maxConcurrent` threads, `ArrayBlockingQueue` of `maxQueueSize`). Excess requests are rejected with **HTTP 429**.
4. **Primary engine (`DockerExecutionService`)**:
   - Verifies Docker availability (`docker info`).
   - Creates a unique temporary directory `codeanywhere-<executionId>` and writes the source file.
   - Pulls the language runtime image if not cached locally.
   - Launches an isolated container via `ProcessBuilder` with security flags, streams `stdin`, captures `stdout` and `stderr` separately, and enforces `execution.timeout-ms`.
   - Kills the container with `docker kill` if the timeout is exceeded, and cleans up the workspace and container in `finally`.
5. **Fallback engine (`PistonExecutionService`)**:
   - Triggered **only** when Docker is unavailable (`DockerUnavailableException`).
   - Compilation errors, runtime errors, and timeouts from Docker are returned directly rather than silently re-executed elsewhere.
   - The response includes `"engine": "docker"` or `"engine": "piston"`.

### Supported Languages
`python`, `javascript`, `typescript`, `java`, `cpp`, `c`, `go`, `rust`, `ruby`, `php` (plus `react` rendered in the browser).

---

## Security Model

Every Docker execution container enforces:
- `--network=none` (no outbound/inbound network access)
- `--memory` & `--memory-swap` equal caps (OOM protection, swap disabled)
- `--cpus` fractional CPU cap
- `--pids-limit` (fork-bomb protection)
- `--ulimit=nofile` (file descriptor cap)
- `--read-only` root filesystem with size-limited `--tmpfs=/tmp` (`nosuid`)
- `-v <dir>:/code:ro` (source mounted read-only)
- `--user=<uid>:<gid>` (non-root `65534:65534`)
- `--cap-drop=ALL` and `--security-opt=no-new-privileges`
- Whitelisted `ProcessBuilder` environment (host secrets such as `GEMINI_API_KEY` are never passed to Docker CLI or containers)
- Per-IP sliding-window rate limiting (`RateLimitFilter`), strict CORS allowlist, and HTTP security headers (`SecurityConfig`)

---

## API Documentation

### `GET /api/health`
Returns server status, active engine (`docker` or `piston`), concurrency metrics, resource limits, rate limits, and supported language keys.

### `GET /api/languages`
Returns `{ "languages": [{ "key", "label", "extension", "monacoLang" }] }`.

### `POST /api/execute`
Request:
```json
{
  "code": "print('Hello World')",
  "language": "python",
  "input": ""
}
```
Response:
```json
{
  "executionId": "3f9a...",
  "language": "python",
  "exitCode": 0,
  "stdout": "Hello World\n",
  "stderr": "",
  "timedOut": false,
  "durationMs": 120,
  "engine": "docker",
  "success": true,
  "output": "Hello World\n",
  "executionTime": 120
}
```

### AI Endpoints (Gemini)
All AI requests run server-side using `GEMINI_API_KEY`:
- `POST /api/ai/chat` — `{ code, language, prompt }`
- `POST /api/ai/explain` — `{ code, language }`
- `POST /api/ai/debug` — `{ code, language, errorOutput?, prompt? }`
- `POST /api/ai/optimize` — `{ code, language }`
- `POST /api/ai/generate-tests` — `{ code, language }`

---

## Environment Variables

See `backend/.env.example` for all variables:

| Variable | Default | Description |
|---|---|---|
| `PORT` | `3001` | Spring Boot HTTP port |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:5173,http://127.0.0.1:5173` | Comma-separated allowed origins |
| `EXECUTION_TIMEOUT_MS` | `10000` | Container execution timeout (ms) |
| `MAX_OUTPUT_BYTES` | `65536` | Max stdout/stderr bytes per stream |
| `MAX_CONCURRENT` | `5` | Max simultaneous executions |
| `MAX_QUEUE_SIZE` | `20` | Max queued execution requests |
| `MAX_CODE_BYTES` | `102400` | Max source code payload size |
| `MAX_INPUT_BYTES` | `8192` | Max stdin payload size |
| `PISTON_FALLBACK_ENABLED` | `true` | Enable Piston fallback when Docker is offline |
| `PISTON_API_URL` | `https://emkc.org/api/v2/piston/execute` | Piston execute endpoint |
| `MEMORY_LIMIT` | `128m` | Docker container RAM & swap cap |
| `CPU_LIMIT` | `0.5` | Docker CPU core fraction |
| `PIDS_LIMIT` | `64` | Max container PIDs |
| `MAX_OPEN_FILES` | `512` | Open file descriptor ulimit |
| `TMPFS_SIZE_MB` | `32` | Writable `/tmp` tmpfs size (MB) |
| `GEMINI_API_KEY` | *(empty)* | Google Gemini API key (backend only) |
| `GEMINI_MODEL` | `gemini-2.5-flash` | Gemini model ID |

---

## Local Setup Instructions

### Prerequisites
- **Java 21** (JDK 21)
- **Maven 3.9+** (or Maven wrapper)
- **Node.js 20+** and **npm**
- **Docker Desktop / Docker Engine** (optional; Piston fallback runs automatically if Docker is stopped)

### 1. Start the Spring Boot Backend
```bash
cd backend
# Set GEMINI_API_KEY if using AI assistant features
export GEMINI_API_KEY=your_key_here   # PowerShell: $env:GEMINI_API_KEY="your_key_here"
mvn spring-boot:run
```
The backend listens on `http://localhost:3001`.

### 2. Start the React + Vite Frontend
In the repository root:
```bash
npm install
npm run dev
```
Open **[http://localhost:5173](http://localhost:5173)**. Vite proxies `/api/*` requests to `http://localhost:3001`.

---

## Docker Setup Instructions

Start the full stack (PostgreSQL + Spring Boot backend + Vite frontend):
```bash
docker compose up --build -d
docker compose logs -f
```
Visit **[http://localhost:5173](http://localhost:5173)**.

---

## Testing Instructions

### Backend (JUnit 5 + Mockito + Spring Boot Test)
```bash
cd backend
mvn test
```

### Frontend Lint & Production Build
```bash
npm run lint
npm run build
```
