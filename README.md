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

## TAPOST-004 — NFC identity, QA, QR and activation (draft)

A permanent NFC card URL `/t/{publicToken}` is now a **backend resolver**. Demo-only admin tooling at `/admin/cards` provisions NTAG213 card identities, prints matching QR PNGs, records independent NFC/QR QA, and emails single-use activation invitations. Customer screens at `/activate` and `/dashboard/cards` manage verified ownership and card loss/disable.

`TAPOST_CARD_DEMO_ENABLED=false` is the default. Live commercial issuance is **not available**, and is disallowed entirely in Spring's `prod` profile until TAPOST-005 implements real payment/fulfillment gates. For local testing, set `TAPOST_CARD_DEMO_ENABLED=true`, `TAPOST_CARD_BASE_URL=http://127.0.0.1:5173` and use only demo cards. The issued URL and token cannot be mutated, even after profile slug changes. The `/t/` route must proxy to Spring Boot in production, not a React placeholder.

Full physical workflow and launch blockers: [NFC card SOP](docs/cards/README.md), [API details](docs/api/README.md), [architecture](docs/architecture/README.md) and [operations](docs/operations/README.md). Manual NTAG213 readback, printed QR scanning and a verified owned HTTPS domain **remain to be tested and approved**, as do physical fulfillment/payment and production deployment.

## TAPOST-005 — Admin payments and fulfillment (draft PR)

Commercial operations are implemented as a separate manually verified flow. Administrators can review real inquiries, version quotations in integer centavos, approve a quote, independently verify customer payment claims, allocate a paid order to non-demo NFC inventory, track physical NFC/QR QA, and record shipment/delivery. Customers can explicitly link guest orders by verified email token and track their own orders at `/dashboard/orders`.

**Production commercial issuance remains disabled by default** until distinct verified-domain, business and operational approval gates are set. Automated CI payment checks are simulated; they are not evidence of actual funds or physical cards. See the [TAPOST-005 manual payment and fulfillment SOP](docs/commerce/README.md).
