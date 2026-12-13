# CodeAnywhere — Security Architecture & Known Limitations

---

## 1. Implemented Security Controls

### Authentication, Password Storage & Authorization
- **Stateless JWT (`JwtService`, `JwtAuthenticationFilter`):** Uses `jjwt 0.12.6` with HMAC-SHA256 (`JWT_SECRET` enforced `>= 32` UTF-8 bytes at `@PostConstruct`, failing fast if absent/weak). Tokens enforce `issuer` (`codeanywhere`) and `expiration`.
- **Password Hashing (`SecurityConfig`):** `BCryptPasswordEncoder(12)` across registration and login (`AuthService`), with uniform `401 Unauthorized ("Invalid credentials.")` responses preventing username/email enumeration during login.
- **Owner-Scoped Authorization (`ProjectService`):** Every project read, update, deletion, and child file operation verifies `project.getOwner().getId().equals(ownerId)` before returning or mutating data (`403 Forbidden`).
- **Production Auth Gating (`application-prod.yml`):** `REQUIRE_AUTH_FOR_EXECUTE=true` and `REQUIRE_AUTH_FOR_AI=true` block anonymous execution and AI calls in production (`401 Unauthorized`).

### Web Security, CORS, CSRF & HTTP Headers
- **CSRF Rationale:** `SecurityConfig` disables CSRF tokens because the API uses stateless `Authorization: Bearer <token>` headers (not browser cookies), neutralizing cross-site cookie CSRF while pairing with explicit CORS origin validation.
- **CORS (`CorsConfig`):** Reads exact comma-separated `CORS_ALLOWED_ORIGINS` (default `http://localhost:5173,http://127.0.0.1:5173`, `allowCredentials=false`, allowed methods `GET, POST, PUT, DELETE, OPTIONS`, headers `Content-Type, Authorization`).
- **Security Headers:**
  - Spring Security emits `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`, `Referrer-Policy: no-referrer`, and strict JSON `Content-Security-Policy` when Swagger is disabled.
  - Nginx ([nginx.conf](../nginx.conf)) and Caddy ([Caddyfile](../Caddyfile)) add `Strict-Transport-Security: max-age=31536000; includeSubDomains; preload`, `Permissions-Policy: camera=(), microphone=(), geolocation=()`, and strip `Server` headers.
- **Swagger & Actuator Restrictions (`application-prod.yml`):** `SWAGGER_ENABLED=false` disables `/swagger-ui.html` and `/v3/api-docs` on the backend (`401` on direct access), and `management.endpoint.health.show-details: never` hides internal health metadata.

### Rate Limiting, Input Validation & XSS/SQLi Defenses
- **Rate Limiting (`RateLimitFilter`):** Bounded `ConcurrentHashMap` (`max-tracked-buckets: 10000`, `bucket-expiry-ms: 300000` with scheduled eviction) enforces sliding per-minute limits (`15` execute, `20` AI, `60` general). Forwarded client IPs (`X-Forwarded-For`) are parsed right-to-left **only** when `remoteAddr` matches `TRUSTED_PROXIES`. Internal `/internal/**` traffic bypasses IP limits only when `workerMode=true`.
- **SQL Injection & Traversal Defenses:** Spring Data JPA parameterized queries across all repositories; `ProjectService` blocks `..`, control characters, backslashes, and leading slashes (`sanitizeFileName`, `sanitizeFilePath`); `ExecutionValidator` enforces byte limits on code, stdin, and web language rejection.
- **React Preview XSS Isolation (`src/App.jsx`, `src/ideHelpers.js`):** Renders user HTML/JSX inside `<iframe sandbox="allow-scripts">` (no `allow-same-origin`, no `allow-top-navigation`, no `allow-forms`), ensuring opaque-origin isolation (verified blocked `window.parent.localStorage` with `SecurityError`). JSX syntax errors render via `element.textContent` instead of HTML string interpolation.

### Container Sandbox, Secrets & Infrastructure Hardening
- **No Shell Interpolation:** `DockerCommandBuilder` constructs explicit `List<String>` arguments (`ProcessBuilder`) with `env.clear()` populated only from `SAFE_ENV_KEYS` (never `JWT_SECRET`, `MYSQL_PASSWORD`, `MYSQL_ROOT_PASSWORD`, `SPRING_DATASOURCE_PASSWORD`, `GEMINI_API_KEY`, or `WORKER_AUTH_TOKEN`).
- **Sandbox Container Flags:** `--network=none`, `--read-only`, `--tmpfs=/tmp:size=32m,nosuid,nodev,exec,uid=65534,gid=65534`, `-v <dir>:/code:ro`, `--user=65534:65534`, `--cap-drop=ALL`, `--security-opt=no-new-privileges`, `--memory=128m`, `--memory-swap=128m`, `--cpus=0.5`, `--pids-limit=64`, `--ulimit=nofile=512:512`, `--log-driver=none`.
- **Non-Socket API Container:** `codeanywhere-backend-prod` runs as `appuser`, `read_only: true`, `cap_drop: [ALL]`, `Mounts=[]`.
- **Worker Isolation (`codeanywhere-worker-prod`):** Resides on `execution-net` (`internal: true`), authenticates via constant-time `X-Worker-Token` comparison (`MessageDigest.isEqual`), scopes bind mount to `/tmp/codeanywhere-workspaces`, and holds **zero** DB/JWT/Gemini secrets.
- **Database & Backup Hygiene:** MySQL 8.4 LTS has zero host port bindings in `docker-compose.prod.yml` (`db-net` internal only); runtime backend connects with least-privilege `MYSQL_USER` (scoped strictly to `codeanywhere.*`), while `MYSQL_ROOT_PASSWORD` is isolated to administrative backup/restore operations (`MYSQL_PWD` env rather than CLI args). `.gitignore` excludes `.env`, `.env.*`, `backups/`, and `*.dump`.

---

## 2. Verified Security Behavior

- Cross-user project/file reads, updates, deletes, and file mutations returned `403 FORBIDDEN`.
- Unauthenticated protected routes & `prod` execution/AI routes returned `401 UNAUTHORIZED`.
- Invalid, tampered, and expired HS256 JWTs returned `401 UNAUTHORIZED`.
- Spoofed `X-Forwarded-For` ignored unless `remoteAddr` matches `TRUSTED_PROXIES`.
- Live Python sandbox probe inside container confirmed `UID=65534`, `GID=65534`, zero app secrets in `os.environ`, outbound network (`1.1.1.1:80`) and DB (`127.0.0.1:3306` / `5432`) blocked (`OSError` / `ConnectionRefusedError`), `/code` read-only (`OSError`), and `/etc/shadow` denied (`PermissionError`).
- Live browser HTML/JS probe inside React preview confirmed parent `localStorage` access blocked (`ISOLATED:SecurityError`).
- Gemini AI secret scan (`2026-12-13`) confirmed `GEMINI_API_KEY` is excluded from Git (`.env`, `backend/.env`), absent from `dist/assets/*.js`, absent from `codeanywhere-worker-prod` env, and absent from application logs even during invalid-key HTTP `400` / backend `502` failure paths.

---

## 3. Residual Risks & Public Deployment Restrictions

| Risk | Impact | Current Scope / Mitigation | Required Before Arbitrary Public Multi-Tenant Launch |
|---|---|---|---|
| **Single-Host Worker `/var/run/docker.sock`** | **High** | Worker holds socket on same host as DB/API (`execution-net` internal, `X-Worker-Token`, hardened sibling containers). | Move `execution-worker` onto a **separate Worker VM** running rootless Docker, gVisor (`runsc`), or Firecracker microVMs ([docs/CLOUD_DEPLOYMENT_UBUNTU_24.04.md](./CLOUD_DEPLOYMENT_UBUNTU_24.04.md), Section 9). |
| **JWT in Browser `localStorage`** | **Medium** | Zero inline `eval`/XSS sinks observed in app bundle; React preview isolated via opaque `sandbox="allow-scripts"`. | Consider `HttpOnly; Secure; SameSite=Strict` cookies if threat model changes. |
| **In-Memory Rate Limiter** | **Low** | Bounded cache per API JVM; prevents memory exhaustion (`maxTrackedBuckets=10000`). | Use Redis store if scaling beyond 1 backend replica. |
| **Untrusted External CDN in React Preview** | **Low** | Pinned React 18.3.1 & Babel 7.26.4 on `unpkg.com` inside opaque sandbox. | Self-host static vendor assets + SRI hashes for air-gapped or strict uptime requirements. |
| **Unprovisioned Prod Keys / Cloud TLS** | **Operational** | Live Gemini verified locally (`gemini-3.5-flash-lite` via gitignored `.env`); public `emkc.org` Piston requires whitelist auth; Caddy ACME untested on real public DNS. | Provision VPS, domain DNS, production server-side secrets outside Git, and verify TLS live on target host. |

**Deployment Scope Recommendation:** Appropriate for **local demonstration and restricted trusted-tester deployment** (behind UFW tester IP allowlisting / private access). **Not recommended** for unrestricted anonymous or arbitrary untrusted public multi-tenant code execution until worker VM + microVM isolation is implemented.
