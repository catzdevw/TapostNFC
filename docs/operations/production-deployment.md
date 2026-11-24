# TAPOST-006 — Production deployment / HTTPS gateway

**Status:** reproducible deployment templates and automated CI verification only. No live hosting, domain ownership, certificate, SMTP, S3, bank account or paid shipment was provided or verified. **Do not enable commercial card issuance.**

## Target architecture

```mermaid
flowchart LR
  Client[Visitor and card tap or QR] --> TLS[Owned HTTPS domain / Nginx]
  TLS -->|/api/* + /t/* + /p/*| Java[Spring Boot 4.2 / Java 21]
  TLS -->|React routes + assets| Static[Static Vite 7 build]
  Java --> Pg[(Managed PostgreSQL 17 / Flyway V1-V7)]
  Java --> S3[Private S3-compatible bucket]
  Java --> SMTP[Authenticated TLS SMTP]
  Java --> Logs[Structured, retained operational logs]
```

The gateway routes `/t/{token}` directly to the backend **before** the SPA fallback. This is immutable NFC/QR routing. `/p/{slug}` is also served by Spring Boot; published profiles get a crawler-visible, privacy-filtered HTML page with Open Graph tags, links, avatar and vCard, **without requiring JavaScript**. Draft/suspended/missing profiles get a neutral 404 with `noindex`. React continues to serve authenticated dashboard, admin, forms and public marketing routes. Do not use a production Vite dev proxy.

## Preconditions (external owner/operator actions)

1. Obtain and independently verify ownership of a permanent registrable HTTPS domain. **Do not assume `tapost.ph` or any other domain is owned.** Assign accountable DNS/registrar owners, renewal plan, backup contacts and continuous HTTPS certification. The NFC origin is printed and immutable: losing domain control permanently breaks printed cards.
2. Select a managed PostgreSQL 17 provider with dedicated DB credentials, `DB_SSL_MODE=verify-full` (server certificate/hostname validation), trusted CA setup and encrypted snapshots. Plan restore drills and documented migration review. No PostgreSQL is included in this Compose file.
3. Configure a verified sender domain with SPF, DKIM and DMARC records and tested delivery/feedback. Do not use Mailpit for customers.
4. Prepare a private S3-compatible bucket with no public-read policy, least-privilege read/write service credentials, server-side encryption, access logging, lifecycle policy and restore verification. Never use S3Mock commercially.
5. Obtain a valid TLS certificate for the exact hostname. Install certificate chain and key at `./secrets/tls/fullchain.pem` and `./secrets/tls/privkey.pem`, readable by the runtime but not tracked in Git. Certificate renewal must rotate these files and safely reload Nginx.
6. Record approved terms, privacy notice, retention/deletion, support, pricing, payment/refund and delivery operating policies. All `TAPOST_COMMERCE_*` controls remain false during deployment verification.

## Build and launch (operator machine)

```bash
cp ops/deploy/production.env.template .env.production
# Replace EVERY placeholder with approved external provider settings and secrets.
# Never check .env.production into Git or transmit credentials through this chat.
chmod 600 .env.production
mkdir -p secrets/tls
# Place operator-issued valid cert and private key here from the secret store.
# Ensure DNS resolves to this gateway and port 443 is reachable.
docker compose --env-file .env.production -f docker-compose.production.yml config --quiet
docker compose --env-file .env.production -f docker-compose.production.yml build
docker compose --env-file .env.production -f docker-compose.production.yml up -d
```

The public hostname environment variable is used by the official Nginx entrypoint to substitute `TAPOST_PUBLIC_HOST`; `NGINX_ENVSUBST_FILTER=^TAPOST_` **leaves native Nginx variables alone**. Its `/api/`, `/t/` and `/p/` routes point to the private `api:8080` container. Spring is **not published** directly to the internet. The gateway overwrites all forwarded host/proto/IP headers to stop arbitrary clients spoofing them. If deploying behind another load balancer or CDN, verify the trust chain and exact upstream IP handling; do not blindly accept `X-Forwarded-For`.

**Windows PowerShell** (with Docker Desktop and approved cert files installed):

```powershell
Copy-Item ops/deploy/production.env.template .env.production
# Edit in a local editor. Never commit or upload this file.
New-Item -ItemType Directory -Force secrets/tls | Out-Null
docker compose --env-file .env.production -f docker-compose.production.yml config --quiet
docker compose --env-file .env.production -f docker-compose.production.yml build
docker compose --env-file .env.production -f docker-compose.production.yml up -d
```

Spring runs with `prod` profile; `ProductionRequirements` rejects insecure/missing HTTPS origin, secure-cookie settings, SMTP encryption, placeholder provider credentials, private storage, PostgreSQL without `sslmode=verify-full`, and weak rate-limit secret. **This is syntax/configuration validation, not proof of DNS ownership or provider security.** Its separate commercial release flags do not auto-enable.

## Smoke checks and rollback

```bash
export BASE=https://YOUR-VERIFIED-OWNED-DOMAIN
curl -fsSI "$BASE/public-profile.css"
curl -fsS "$BASE/api/v1/system/ping"
curl -s -o /dev/null -w '%{http_code}\n' "$BASE/t/not-an-issued-token"   # 404
curl -s -o /dev/null -w '%{http_code}\n' "$BASE/p/unknown-profile"       # 404
curl -s -o /dev/null -w '%{http_code}\n' "$BASE/api/v1/admin/orders"    # 401/403
# With an approved published test profile, curl GET /p/{slug} and inspect og: tags without JS.
```

The backend exposes internal `/actuator/health`, `/actuator/health/liveness`, and `/actuator/health/readiness` probes. The public gateway **does not route `/actuator/`** to the backend. Monitor them from a trusted internal service or dedicated authenticated monitoring agent, not the public internet. Alert on sustained probe failures, HTTP 5xx, SMTP failures, storage errors, database saturation, unallocated inventory, payment review queue and domain/TLS expiry.

**Rollback:** never delete or rewrite applied Flyway V1–V7 migrations. Stop writes, preserve an encrypted verified database backup, identify the exact deployment image/commit, and roll back compatible application images only after schema compatibility review. For destructive schema changes, restore to a new isolated database from a verified snapshot and test before switching traffic. See [backup/restore and disaster recovery](backup-restore.md). Confirm stable card token → profile UUID mapping and exact `/t/*` behavior before reopening.

## Cookie, logging and network requirements

Use a single TLS hostname; CSRF and session cookies remain same-origin with `Secure`, `HttpOnly`, and `SameSite=Lax`. Do not enable CORS across unknown origins. The edge sends the actual request ID; Spring returns `X-Request-ID` and supplies MDC `requestId` to structured logs. Nginx uses a log format that **omits query strings and cookies**; restrict access, minimize IP/PII logs and set explicit rotation/retention. Keep credentials, activation/reset secrets, card private invitation tokens, card shipping details and proof images out of logs. An external incident-alerting provider must be selected and privacy-reviewed before production.

**Status distinction:** CI can test self-signed HTTPS routing and synthetic profiles in an ephemeral container. Real DNS, CA-issued TLS, public-host ownership, provider access controls, session revocation across replicas, monitoring alerts and recovery are external validation tasks.
