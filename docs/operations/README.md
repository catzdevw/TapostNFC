# TAPOST development and verification operations

## Prerequisites

- Java 21, Maven 3.9+, Node.js 22+, Docker Desktop with Compose
- No production credentials should be used in local development or CI.
- Configure the production application with a secured `DB_PASSWORD` and `SESSION_COOKIE_SECURE=true`; local HTTP development may use `false` for the cookie setting.

## Linux/macOS (Bash)

From the repository root:

```bash
cp .env.example .env
# Edit .env; use a unique local password in both variables:
# POSTGRES_PASSWORD and DB_PASSWORD must match.
docker compose --env-file .env up -d postgres
set -a; source .env; set +a
cd backend
mvn -B verify
mvn spring-boot:run
```

In a second terminal (repository root):

```bash
cd frontend
npm ci
npm run lint
npm run typecheck
npm test
npm run build
npm run dev
```

## Windows PowerShell

From the repository root:

```powershell
Copy-Item .env.example .env
# Edit .env in your editor; use a unique local password.
docker compose --env-file .env up -d postgres
Get-Content .env | ForEach-Object {
    $line = $_.Trim()
    if ($line -and -not $line.StartsWith('#')) {
        $name, $value = $line -split '=', 2
        [Environment]::SetEnvironmentVariable($name, $value, 'Process')
    }
}
Set-Location backend
mvn -B verify
mvn spring-boot:run
```

In another PowerShell window:

```powershell
Set-Location frontend
npm ci
npm run lint
npm run typecheck
npm test
npm run build
npm run dev
```

## Expected endpoints and negative cases

- Backend direct: `http://127.0.0.1:8080/api/v1/system/ping` → HTTP 200 `{"status":"ok","service":"tapost-backend"}`
- Actuator: `http://127.0.0.1:8080/actuator/health` → HTTP 200 with `{"status":"UP"}`
- Frontend proxy: `http://127.0.0.1:5173/api/v1/system/ping` → same backend JSON (requires Vite + backend)
- Anonymous access to `http://127.0.0.1:8080/api/v1/private` → HTTP 403
- With the backend stopped, the Vite proxy ping fails (typically 500/502) and the UI shows `API unavailable — start the backend`; this is expected, not a passing connection test.
- With PostgreSQL stopped or invalid credentials, the backend's integration/startup test should fail rather than skipping the migration.

PowerShell smoke verification:

```powershell
Invoke-RestMethod http://127.0.0.1:8080/api/v1/system/ping
Invoke-RestMethod http://127.0.0.1:5173/api/v1/system/ping
Invoke-RestMethod http://127.0.0.1:8080/actuator/health
```

CI starts PostgreSQL 17 as an ephemeral GitHub Actions service, runs real `@SpringBootTest` datasource/Flyway/Hibernate checks, launches the backend, and probes direct and Vite-proxied HTTP responses. The frontend job uses the committed npm lockfile and `npm ci`. CI results are the canonical verification evidence; do not claim local validation unless it was executed.

## GitGuardian incident 37217747

The scan flagged commit `b9aa03444a12423549a00e0cb51d8cca2547ffcf` in `docker-compose.yml`, specifically this expression:

```yaml
POSTGRES_PASSWORD: ${POSTGRES_PASSWORD:?Set POSTGRES_PASSWORD in .env}
```

This is a **required environment-variable substitution**, not a reusable secret. GitHub's recorded commit patch shows no literal password value in the flagged occurrence. The repository uses an ignored `.env` file; example credentials are placeholders. The reported occurrence is therefore a **likely false positive**, but reviewing one occurrence is not proof that the entire history contains no credentials. The incident must be triaged and marked **False positive / Not a secret** in the GitGuardian workspace by someone authorized for that workspace; do not mark it as resolved in a completion report until the scanner confirms the status. If a real credential is found elsewhere, rotate it first and consider history rewriting with maintainer coordination.

## Remaining release gates

Before merging: all GitHub Actions jobs green, database migration evidence, direct HTTP and proxy smoke checks green, GitGuardian disposition, and review of any newly detected secrets. Keep PR #1 draft until then. Future launch requires verified card domain, managed secrets, production backups and restoration, ownership authorization, and real NFC/QR acceptance testing.
