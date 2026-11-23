# TAPOST — One card. Every connection.

A greenfield NFC business-card platform. Physical NFC cards and their QR codes will ultimately resolve through **one permanent TAPOST URL**; profile editing and card activation belong to later releases.

## Project status

- **Phase 0:** React 19 + TypeScript + Vite 7 + Tailwind CSS 4; Java 21 + Spring Boot 4.2; PostgreSQL 17 and Flyway.
- **TAPOST-002 (Phase 1 PR):** public website, quote inquiries persisted in PostgreSQL, secure customer accounts, captured SMTP verification and recovery, session-based login/logout, protected customer and admin portals, and optional private artwork storage.
- **Not implemented:** real card activation or assignment, editable public digital profiles, payments/fulfillment, or NFC writing automation.

See [TAPOST system flow](docs/SYSTEM_FLOW.md), [API contract](docs/api/README.md),
[architecture](docs/architecture/README.md), [operations](docs/operations/README.md),
and [product boundaries](docs/product/README.md).

## Quick start (local development)

Requires Java 21, Maven 3.9+, Node.js 22+, Docker Compose.

```bash
cp .env.example .env
# Change every local password / pepper; keep DB_PASSWORD equal to POSTGRES_PASSWORD.
docker compose --env-file .env up -d postgres mailpit s3mock
set -a; source .env; set +a
cd backend && mvn spring-boot:run
```

In another terminal:

```bash
cd frontend
npm ci
npm run dev
```

- Public site: http://localhost:5173
- Spring API ping: http://localhost:8080/api/v1/system/ping
- Local mail capture: http://localhost:8025
- Local S3-compatible test endpoint: http://localhost:9090

To enable optional artwork storage, set `TAPOST_S3_ENABLED=true`, `TAPOST_S3_CREATE_BUCKET=true`, and configure the S3 endpoint/access/secret/bucket fields in `.env`. **S3Mock is for local/CI testing only**, never for real customer artwork in production.

## Tests

```bash
cd frontend && npm ci && npm run lint && npm run typecheck && npm test && npm run build
cd backend && mvn -B verify
```

The backend integration tests require PostgreSQL running with matching `DB_*` variables. GitHub Actions provides an ephemeral PostgreSQL service. The separate [Phase 1 E2E workflow](.github/workflows/phase1.yml) starts SMTP capture and S3Mock, provisions a test-only admin via a restricted CLI profile, then tests real HTTP/session/account/order flows.

## Security and release boundaries

All state-changing API requests require a session-based CSRF token. Customers are registered as `CUSTOMER`, and server-side Spring Security guards administrative endpoints. Passwords use BCrypt; verification/recovery links use hashed expiring single-use tokens. Session cookies are HttpOnly and secure in production; the production deployment must be same-origin and HTTPS.

Production launch requires owner-approved privacy/terms policies, verified support contact and domain ownership, a real **private S3-compatible storage account**, managed secrets, secure SMTP, monitoring, backups, and the unresolved GitGuardian incident's disposition. See the [operations guide](docs/operations/README.md).

Do **not** merge the Phase 1 PR automatically; it targets `feat/tapost-001-foundation` while PR #1 remains unmerged.

## TAPOST-003 — Customer digital profiles (draft PR)

The Phase 2 branch implements one owner-scoped PostgreSQL profile per customer, explicit Save/Preview/Publish/Unpublish, a public `/p/{slug}` experience, visible-only contact links and vCard downloads, and separate private profile avatar storage. The digital profile editor lives at `/dashboard/profile` and the private preview at `/dashboard/profile/preview`.

Existing Phase 1 functions and the permanent future NFC card route `/t/{publicToken}` remain intact. **Physical NFC card activation/assignment is not implemented.** Profile UUIDs remain stable when a public slug changes.

See [profile implementation and security design](docs/profiles/README.md). **Social crawler Open Graph rendering is an explicitly unfinished production release blocker.** Keep the stacked PR unmerged until reviewed and CI/e2e checks are green.
