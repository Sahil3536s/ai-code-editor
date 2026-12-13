# CodeAnywhere — Ubuntu 24.04 Cloud Deployment Guide

This runbook prepares CodeAnywhere for a real Ubuntu 24.04 LTS cloud VPS using `docker-compose.prod.yml` with Caddy automatic HTTPS (`--profile https`), Nginx reverse proxying, **MySQL 8.4 LTS** persistent storage, and an isolated execution worker.

> **Important:** Restrict initial access to trusted testers before opening anonymous or public signups.

---

## 1. Server Sizing & OS Prerequisites
- **OS:** Ubuntu 24.04 LTS (`x86_64` or `arm64`)
- **Minimum Specs (Student Portfolio / Trusted Testers):** 2 vCPU, 4 GB RAM (+ 2 GB swap), 40 GB SSD
- **Recommended Safe Production Split:** App VM (2 vCPU / 2–4 GB RAM) + Isolated Worker VM (2 vCPU / 4 GB RAM, private VPC network)

### Initial Host Hardening
```bash
sudo apt-get update && sudo apt-get upgrade -y
sudo apt-get install -y curl git ca-certificates gnupg ufw fail2ban unattended-upgrades
```

---

## 2. Install Docker Engine & Docker Compose v2 (Official Docker Repo)
```bash
sudo install -m 0755 -d /etc/apt/keyrings
curl -fsSL https://download.docker.com/linux/ubuntu/gpg | sudo gpg --dearmor -o /etc/apt/keyrings/docker.gpg
sudo chmod a+r /etc/apt/keyrings/docker.gpg

echo \
  "deb [arch=$(dpkg --print-architecture) signed-by=/etc/apt/keyrings/docker.gpg] https://download.docker.com/linux/ubuntu \
  $(. /etc/os-release && echo "$VERSION_CODENAME") stable" | \
  sudo tee /etc/apt/sources.list.d/docker.list > /dev/null

sudo apt-get update
sudo apt-get install -y docker-ce docker-ce-cli containerd.io docker-buildx-plugin docker-compose-plugin
sudo systemctl enable --now docker
sudo usermod -aG docker "$USER"
# Log out and back in so group membership takes effect
docker --version && docker compose version
```

---

## 3. Firewall Rules (`ufw`) & Trusted-Tester Access
Never publish MySQL (`3306`), Spring Boot API (`3001`), execution worker (`3002`), or unencrypted internal Nginx (`8080`) publicly.

```bash
sudo ufw default deny incoming
sudo ufw default allow outgoing
sudo ufw allow OpenSSH
# Public launch:
sudo ufw allow 80/tcp
sudo ufw allow 443/tcp
# OR Trusted-Tester-Only Beta (replace <TESTER_IP> for each tester IP):
# sudo ufw allow from <TESTER_IP> to any port 80 proto tcp
# sudo ufw allow from <TESTER_IP> to any port 443 proto tcp
sudo ufw enable
sudo ufw status verbose
```

---

## 4. DNS & Domain Configuration
At your DNS provider, create records pointing your chosen subdomain (e.g., `editor.example.com`) to your VPS IP:
- **`A` record:** Host `editor` (or `@`), Value `<VPS_PUBLIC_IPV4>`, TTL `300`
- **`AAAA` record (if IPv6 enabled):** Host `editor`, Value `<VPS_PUBLIC_IPV6>`, TTL `300`

Verify DNS propagation before starting Caddy (Let's Encrypt HTTP-01/TLS-ALPN-01 requires DNS to resolve to your VPS):
```bash
dig +short A editor.example.com
```

---

## 5. Production Configuration (`.env`)
```bash
git clone https://github.com/Sahil3536s/ai-code-editor.git
cd ai-code-editor
cp .env.prod.example .env
chmod 600 .env
```

Generate cryptographic secrets and edit `.env` (never commit `.env`):
```bash
openssl rand -hex 32   # Use distinct outputs for MYSQL_PASSWORD, MYSQL_ROOT_PASSWORD, JWT_SECRET, WORKER_AUTH_TOKEN
```
Verify these key settings in `.env`:
- `SITE_ADDRESS=editor.example.com`
- `FRONTEND_PUBLISH_PORT=127.0.0.1:8080`
- `CORS_ALLOWED_ORIGINS=https://editor.example.com`
- `TRUSTED_PROXIES=172.16.0.0/12,10.0.0.0/8` *(append CDN/LB CIDRs if behind Cloudflare)*
- `REQUIRE_AUTH_FOR_EXECUTE=true` and `REQUIRE_AUTH_FOR_AI=true`
- `SWAGGER_ENABLED=false`
- `GEMINI_API_KEY=` *(leave empty until a genuine server-side key is available; AI routes cleanly return HTTP 503)*

Note that the React frontend (`src/App.jsx`) uses relative `/api/*` paths (`API_BASE = import.meta.env.VITE_API_BASE_URL || ""`), so all frontend assets and API requests automatically use HTTPS when served over `https://editor.example.com`.

---

## 6. Pre-Pull Sandbox Runtime Images & Deploy Stack
```bash
mkdir -p /tmp/codeanywhere-workspaces && chmod 1777 /tmp/codeanywhere-workspaces

for img in \
  python:3.11-slim node:20-slim denoland/deno:2.1.4 \
  eclipse-temurin:21-jdk-alpine gcc:12 golang:1.19-alpine \
  rust:1.84-slim ruby:3.3-slim php:8.3-cli-alpine; do
  docker pull "$img"
done

docker compose -f docker-compose.prod.yml --profile https up --build -d
docker compose -f docker-compose.prod.yml --profile https ps
```

---

## 7. Verify HTTPS, Redirect, HSTS & Renewal
1. **HTTP -> HTTPS Redirect:**
   ```bash
   curl -I http://editor.example.com/api/health
   # Expect: HTTP/1.1 308 Permanent Redirect -> Location: https://editor.example.com/api/health
   ```
2. **Trusted TLS, HSTS & API Health:**
   ```bash
   curl -i https://editor.example.com/api/health
   # Expect: HTTP/2 200, Strict-Transport-Security: max-age=31536000; includeSubDomains; preload
   ```
3. **Anonymous Execution Blocked:**
   ```bash
   curl -i -X POST https://editor.example.com/api/execute -H "Content-Type: application/json" -d '{"language":"python","code":"print(1)"}'
   # Expect: HTTP 401 UNAUTHORIZED
   ```
4. **Let's Encrypt Certificate & Auto-Renewal:**
   ```bash
   docker exec codeanywhere-tls-prod caddy list-modules >/dev/null && \
     echo | openssl s_client -servername editor.example.com -connect editor.example.com:443 2>/dev/null | openssl x509 -noout -issuer -dates
   ```
   Caddy automatically renews Let's Encrypt certificates ~30 days before expiry and persists state in the `caddy_data` Docker volume.

---

## 8. Database Backup & Restore Drills
MySQL data is persisted in `mysql_prod_data` (survives restarts and `docker compose down`; never pass `-v` in production).

```bash
# Manual backup (requires root maintenance password; uses --single-transaction --hex-blob)
MYSQL_ROOT_PASSWORD="<your_root_password>" ./scripts/backup-db.sh

# Test restore into running production DB (after taking a fresh snapshot)
MYSQL_ROOT_PASSWORD="<your_root_password>" ./scripts/restore-db.sh ./backups/codeanywhere_YYYYMMDD_HHMMSS.sql.gz
```
Schedule daily backups via `crontab -e` (sourcing secrets cleanly from `.env` outside command lines):
```cron
0 2 * * * cd /path/to/ai-code-editor && set -a && . ./.env && set +a && ./scripts/backup-db.sh >> /var/log/codeanywhere-backup.log 2>&1
```

---

## 8A. Managed MySQL 8.4 Services (RDS, Cloud SQL, Azure Database)
If you replace the bundled `mysql:8.4` container with a managed cloud MySQL 8.4 service instead of `docker-compose.prod.yml`:
- Ensure schema/database creation uses `CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_as_cs` and UTC timezone (`time_zone = '+00:00'`), matching `hibernate.jdbc.time_zone: UTC`.
- Even if a managed MySQL 8.4 provider defaults to case-insensitive `utf8mb4_0900_ai_ci`, Flyway migration `db/migration/mysql/V2__enforce_case_sensitive_file_paths.sql` explicitly alters `project_files.file_path` to `CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_as_cs` so `src/Main.java` and `src/main.java` remain distinct.
- Require TLS/SSL (`useSSL=true` / `sslMode=REQUIRED` depending on provider CA) and remove `allowPublicKeyRetrieval=true` in managed cloud JDBC URLs.

---

## 9. Docker Socket Risk & Separate-Worker-VM Migration Plan
- **Single-VM Risk:** `execution-worker` mounts `/var/run/docker.sock` to launch sandboxed compiler containers. While `backend` has zero socket access and compiler containers run unprivileged (`65534:65534`, `--network=none`, `--read-only`, `--cap-drop=ALL`), a Linux kernel or container-runtime escape inside `execution-worker` could compromise the host VM (including MySQL).
- **Separate-Worker-VM Migration (for Public Multi-Tenant Launch):**
  1. Provision a dedicated Worker VM in the same private VPC with Docker (prefer **rootless Docker** or **gVisor `runsc`** runtime).
  2. Run only the worker on that VM (`SPRING_PROFILES_ACTIVE=worker`, `WORKER_ENABLED=true`, `WORKER_AUTH_TOKEN`, port `3002`), with **no** MySQL credentials, `JWT_SECRET`, or `GEMINI_API_KEY`.
  3. Restrict firewall on the Worker VM (`ufw allow from <APP_VM_PRIVATE_IP> to any port 3002 proto tcp`).
  4. On the App VM, remove `execution-worker` from `docker-compose.prod.yml` and set `EXECUTION_WORKER_URL=http://<WORKER_VM_PRIVATE_IP>:3002`.

---

## 10. Restart, Update & Rollback Procedures
- **Safe Rolling Update (preserves `mysql_prod_data` & `caddy_data`):**
  ```bash
  git pull --ff-only
  docker compose -f docker-compose.prod.yml --profile https up --build -d
  ```
- **Restart Individual Service:**
  ```bash
  docker compose -f docker-compose.prod.yml --profile https restart backend
  ```
- **Rollback:**
  ```bash
  set -a && . ./.env && set +a && ./scripts/backup-db.sh
  git checkout <previous-known-good-tag>
  docker compose -f docker-compose.prod.yml --profile https up --build -d
  # Only if a breaking schema change occurred: ./scripts/restore-db.sh ./backups/<pre-upgrade>.sql.gz
  ```
