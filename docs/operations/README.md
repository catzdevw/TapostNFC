# TAPOST local operations and release verification

## Prerequisites and services

Java 21, Maven 3.9+, Node.js 22+, Docker Engine/Compose. Phase 1 requires PostgreSQL 17 for Flyway/JPA/Spring Session and SMTP for verification/recovery email. The local Docker Compose configuration provides **Mailpit** and **S3Mock**. S3Mock is a **test emulator, not production object storage**.

- PostgreSQL: localhost:5432
- Mailpit SMTP: localhost:1025; captured email inbox: http://localhost:8025
- S3Mock: http://localhost:9090
- Spring Boot: http://localhost:8080
- Vite frontend: http://localhost:5173

## macOS / Linux / Bash setup

From the repository root:

```bash
cp .env.example .env
# Replace all example passwords and the rate-limit pepper in this untracked file.
# Make DB_PASSWORD equal to POSTGRES_PASSWORD.
docker compose --env-file .env up -d postgres mailpit s3mock
set -a; source .env; set +a
# To test artwork uploads:
export TAPOST_S3_ENABLED=true
export TAPOST_S3_CREATE_BUCKET=true
cd backend
mvn -B verify
mvn spring-boot:run
```

In a separate terminal from the project root:

```bash
cd frontend
npm ci
npm run lint && npm run typecheck && npm test && npm run build
npm run dev
```

## Windows PowerShell setup

From the repository root:

```powershell
Copy-Item .env.example .env
# Edit .env with unique local values. DB_PASSWORD and POSTGRES_PASSWORD must match.
docker compose --env-file .env up -d postgres mailpit s3mock
Get-Content .env | ForEach-Object {
    $line = $_.Trim()
    if ($line -and -not $line.StartsWith('#')) {
        $name, $value = $line -split '=', 2
        [Environment]::SetEnvironmentVariable($name, $value, 'Process')
    }
}
$env:TAPOST_S3_ENABLED = 'true'
$env:TAPOST_S3_CREATE_BUCKET = 'true'
Set-Location backend
mvn -B verify
mvn spring-boot:run
```

In another PowerShell window, from the project root:

```powershell
Set-Location frontend
npm ci
npm run lint
npm run typecheck
npm test
npm run build
npm run dev
```

Open http://localhost:5173 and use the registration form. The verification email should appear in the Mailpit web UI; click the link, then use the confirm button on the verification page. Mailpit captures messages locally and does not deliver them to real external addresses. Use a test-only address in development.

## Restricted administrator provisioning (no public role escalation)

To provision a new administrator, use the separate `provision-admin` **CLI-only Spring profile**. This refuses to elevate an existing customer account. Run from the repo root with DB variables loaded.

```bash
export TAPOST_ADMIN_PROVISION_EMAIL='admin@example.invalid'
read -r -s -p 'Admin password (16+ chars): ' TAPOST_ADMIN_PROVISION_PASSWORD
echo
export TAPOST_ADMIN_PROVISION_PASSWORD
cd backend && mvn -B package -DskipTests
SPRING_PROFILES_ACTIVE=provision-admin java -jar target/tapost-backend-0.2.0-SNAPSHOT.jar --spring.main.web-application-type=none
unset TAPOST_ADMIN_PROVISION_PASSWORD
```

PowerShell alternative after `mvn -B package -DskipTests`:

```powershell
$env:TAPOST_ADMIN_PROVISION_EMAIL = 'admin@example.invalid'
$secret = Read-Host 'Admin password (16+ chars)' -AsSecureString
$ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secret)
try { $env:TAPOST_ADMIN_PROVISION_PASSWORD = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
$env:SPRING_PROFILES_ACTIVE = 'provision-admin'
java -jar target/tapost-backend-0.2.0-SNAPSHOT.jar --spring.main.web-application-type=none
Remove-Item Env:TAPOST_ADMIN_PROVISION_PASSWORD
Remove-Item Env:SPRING_PROFILES_ACTIVE
```

Run the provisioner only under authorized operational control, without the `prod` profile, and remove one-time credentials from environment immediately afterwards. Do not use public signup to create administrators.

## Verification and expected failures

- `GET http://localhost:8080/api/v1/system/ping` → HTTP 200 `{"status":"ok","service":"tapost-backend"}`
- `GET http://localhost:5173/api/v1/system/ping` → same via Vite proxy
- `GET http://localhost:8080/actuator/health` → HTTP 200, `{"status":"UP"}` when PostgreSQL and SMTP work
- Anonymous `GET /api/v1/admin/orders` → 401 or 403 (never 200)
- POST without CSRF token → HTTP 403
- Invalid login → HTTP 401
- Reused/expired email verification or reset tokens → HTTP 400
- Reused idempotency key with a modified order → HTTP 409
- Same idempotency key and unchanged details → same order reference, no duplicate record
- SMTP unavailable → account email delivery fails rather than silently pretending the message was sent
- PostgreSQL unavailable → app startup fails / integration tests fail; do not skip migration

A real browser or API client should first `GET /api/v1/auth/csrf` and send the returned token header and session cookie on state-changing calls. The frontend does this automatically. Confirmation links are not consumed automatically on HTTP GET.

## Private reference images

Optional JPEG/PNG artwork is re-encoded as PNG with metadata removed before storing in a private S3-compatible bucket. Configure `TAPOST_S3_ENABLED=true` with `TAPOST_S3_ENDPOINT`, `TAPOST_S3_ACCESS_KEY`, `TAPOST_S3_SECRET_KEY`, and `TAPOST_S3_BUCKET`. Set `TAPOST_S3_CREATE_BUCKET=true` **only in local/CI**; pre-create and secure the private bucket in production. S3Mock ignores credentials and is a local test fixture; use a real managed S3 provider with private ACLs, encryption and backups for production.

## Automated CI / phase 1 evidence

- `.github/workflows/ci.yml`: locked frontend build/tests and backend compilation, PostgreSQL/Flyway and live ping/HTTP proxy verification.
- `.github/workflows/phase1.yml`: PostgreSQL, Mailpit, S3Mock, constrained admin CLI and `scripts/smoke_phase1.py`. The smoke script uses real HTTP session cookies, CSRF, Mailpit-captured email tokens, order persistence/idempotency, role boundaries, password reset/revocation and optional artwork upload.

These workflows run on GitHub's hosted Linux runners. They are not evidence of manual Windows deployment or paid-user acceptance.

## Security and launch gates

GitGuardian incident **37217747** previously flagged a Docker Compose environment-variable expression (appears to be a false positive); the project owner has **deferred formal disposition**. Do not treat it as resolved or disable scans. Before merge/launch, review current findings and document owner-approved disposition.

Before production: secure one HTTPS origin, verified domain for permanent NFC URLs, SMTP sender/domain verification, rate-limit HMAC secret and reverse-proxy trust, production object-storage access policy, database backups/restore tests, CI green, per-role negative tests, owner-approved privacy/terms/support details, retention/deletion processes, and contact/support continuity. The NFC identity/activation software is implemented on `main`; the payment/fulfillment software is now merged into `main`. **No physical device, provider settlement, paid shipment or production hosting has been independently validated.**

## Phase 2 — Customer profile testing

Run `python3 scripts/smoke_profiles.py` while the backend and Vite proxy are running with PostgreSQL, Mailpit and S3Mock, and with a test administrator provisioned using `TAPOST_ADMIN_PROVISION_EMAIL` and `TAPOST_ADMIN_PROVISION_PASSWORD`. The Phase 1 E2E workflow now runs Phase 1 smoke tests followed by profile tests against the same real services.

For profile photos, set `TAPOST_S3_ENABLED=true`, configure the private bucket, and use `TAPOST_S3_CREATE_BUCKET=true` **only for local tests**. All uploaded media is re-encoded into a distinct `profile-avatars/` prefix; order artwork is not changed.

Review failed after-commit asset deletions by reconciling object keys in private storage with `profile_assets`. Do not expose object storage directly to the public.

**Release blocker:** Social sharing metadata for `/p/{slug}` requires server/edge-rendering. Browser-only title updates do not satisfy crawler metadata. Owner-approved privacy terms, verified support contact, production deployment and GitGuardian disposition remain separate launch requirements.

## TAPOST-004 local demo configuration

Set `TAPOST_CARD_DEMO_ENABLED=true` and `TAPOST_CARD_BASE_URL=http://127.0.0.1:5173` in a **local development process only** (same origin as Vite). Start PostgreSQL 17, Mailpit and Spring Boot as shown above; do not use the `prod` profile. Provision an ADMIN using the restricted CLI workflow. Open `/admin/cards` to register a batch and demo card. Verify `/t/{token}` is served by Spring Boot, and use Mailpit for the email-bound activation invitation.

PowerShell process setup:
```powershell
$env:TAPOST_CARD_DEMO_ENABLED = 'true'
$env:TAPOST_CARD_BASE_URL = 'http://127.0.0.1:5173'
$env:TAPOST_CARD_INVITATION_HOURS = '48'
```
Run Java backend and Vite from the project root in their usual terminals, ensuring the server process inherits the environment variables. Use **only** demonstration cards. Do not set these flags on production servers.

See [NFC provisioning SOP](../cards/README.md) for physical writing/readback, URL byte budget, QR printing, status transitions and the future deployment gate.

## TAPOST-005 environment and operator verification

The environment variables below must be configured explicitly. The defaults leave payment instructions unavailable and **all commercial issuance gates disabled**:

```powershell
# Set to ACTUAL approved business instructions only, not placeholder account numbers.
$env:TAPOST_PAYMENTS_METHODS = 'BANK_TRANSFER,GCASH,MAYA'
$env:TAPOST_PAYMENT_INSTRUCTIONS = '<approved operator instructions>'
# DO NOT enable without written verification of all prerequisites.
$env:TAPOST_COMMERCE_ENABLED = 'false'
$env:TAPOST_DOMAIN_APPROVED = 'false'
$env:TAPOST_OPERATIONS_APPROVED = 'false'
$env:TAPOST_VERIFIED_CARD_ORIGIN = ''
```

Run PostgreSQL, private S3-compatible storage and SMTP as in the Phase 1 instructions. Test `GET /api/v1/admin/dashboard` as ADMIN and `GET /api/v1/me/orders` as CUSTOMER. Use the manual payment SOP before any real-money operation. CI sets its own ephemeral test-only simulated approvals, fake contact references and fake shipment metadata, **not verified business credentials or real delivery records**.

Production release requires a real permanent HTTPS domain, verified payment instructions/destination, independently reconciled bank deposits, reliable SMTP, physical NFC and printed QR verification on real devices, approved policy/support terms, data retention and backup/restore, card supplier/delivery confirmation, and incident response. See [production launch checklist](../commerce/README.md). The historical GitGuardian incident remains pending formal disposition.

## TAPOST-006 deployment and pilot readiness (draft PR)

See [production-like HTTPS deployment](production-deployment.md), [encrypted backup and isolated restore](backup-restore.md), [physical NFC and small pilot acceptance](../pilot/README.md), and [unsigned release checklist](../pilot/launch-gates.md). The production profile rejects unsafe provider configuration; this does **not** prove real domain ownership, bank verification, physical QA, legal policy approvals or restore testing. Do not turn on commercial issuance based on CI alone.
