# StraightUp — Make every connection count.

> StraightUp is the new customer-facing identity for the TapostNFC project. Existing `TAPOST_*` configuration, product codes, database and NFC card identities remain stable for compatibility. Historical milestone identifiers below are retained.

StraightUp empowers businesses to grow through smart NFC products and connected digital experiences that simplify customer interactions, strengthen engagement, and create new business opportunities. The current offering is a focused NFC business-card platform. Blank NTAG213 cards are purchased from suppliers, then customized and encoded by StraightUp operators. A permanent card URL and matching QR code lead to a customer's editable, published digital profile. The public card token is a locator, **never proof of ownership**.

## Current implementation status

| Milestone | Scope | Repository status |
|---|---|---|
| TAPOST-001 | React/TypeScript frontend, Java 21/Spring Boot backend, PostgreSQL/Flyway foundation | Merged into `main` |
| TAPOST-002 | Public website, inquiries, accounts, email verification and password recovery | Merged into `main` |
| TAPOST-003 | Owner-scoped editable digital profiles, publication, public links, vCard and private avatar media | Merged into `main` |
| TAPOST-004 | Permanent NFC card identities, QR generation, demo inventory, NFC/QR QA history and email-bound activation | Merged into `main` |
| TAPOST-005 | Quotations, manual payment review, non-demo allocation, fulfillment, order tracking and audit history | Merged into `main`, post-merge CI passed |
| **TAPOST-006** | **HTTPS gateway, safe production config, crawler-visible social cards, monitoring, recovery and physical pilot checklists** | **Merged into `main` ([PR #6](https://github.com/catzdevw/TapostNFC/pull/6)), not commercially deployed** |

The **current default branch includes TAPOST-006** following the merge of [PR #6](https://github.com/catzdevw/TapostNFC/pull/6). TAPOST-006 is **not commercially deployed** yet.

### Product features

- **Public website:** products, FAQ, how it works, support, policy drafts and real order inquiries in PostgreSQL.
- **Accounts:** customer registration, verified-email login, password recovery, protected administrator access, server-side roles, session cookies and CSRF.
- **Digital profiles:** owner-only edit, preview and publish/unpublish; public field-visibility rules; shareable `/p/{slug}`; published vCard and optional private image storage.
- **Card operations:** immutable `/t/{publicToken}` canonical URL, QR PNG, explicit demo inventory, separate NFC/QR quality checks, event history, one-time email invitation, owner activation, lost-card disabling.
- **TAPOST-005 merged features:** `/admin` dashboard, `/admin/orders`, `/admin/inventory`, `/dashboard/orders`; versioned PHP-centavo quotations; customer payment claims with independent administrator verification; securely linked guest orders; paid-only physical-card reservation; QA-gated shipment; delivery and audited refund/cancellation records. See [manual commerce SOP](docs/commerce/README.md).

**Do not confuse software simulation with real-world evidence:** physical NTAG213 writing, printed-QR scanning, payment settlement, real courier delivery, permanent-domain ownership and operational approvals remain outstanding. Commercial issuance is independently **disabled by default**, even though simulated software tests passed.

## Technology and architecture

- **Frontend:** React 19, TypeScript, Vite 7, Tailwind CSS 4 and React Router
- **Backend:** Java 21, Spring Boot 4.2, Spring Security, Spring Data JPA, JDBC, Maven
- **Database:** PostgreSQL 17, Flyway migrations V1–V7 on `main`, Hibernate `ddl-auto=validate`, Spring Session JDBC
- **Media/email:** private S3-compatible storage for sanitized images and SMTP transactional email; S3Mock/Mailpit **only** for local and CI testing
- **Deployment boundary:** one owned HTTPS origin; production must route `/api/*` and `/t/*` to Spring Boot, not Vite's development proxy or an SPA placeholder

See [system flows](docs/SYSTEM_FLOW.md), [architecture](docs/architecture/README.md), [API contract](docs/api/README.md), [card provisioning SOP](docs/cards/README.md) and [profile guide](docs/profiles/README.md).

## Local development

Prerequisites: Java 21, Maven 3.9+, Node.js 22+, Docker Engine and Docker Compose.

**macOS/Linux (Bash), from the repository root:**

```bash
cp .env.example .env
# Set unique local passwords and a random rate-limit pepper.
# DB_PASSWORD must equal POSTGRES_PASSWORD.
docker compose --env-file .env up -d postgres mailpit s3mock
set -a; source .env; set +a
cd backend
mvn spring-boot:run
```

In a separate terminal:

```bash
cd frontend
npm ci
npm run dev
```

**Windows PowerShell:** follow the checked-in [PowerShell setup instructions](docs/operations/README.md#windows-powershell-setup) for loading `.env`, running Docker services and launching Maven, then run `npm ci` and `npm run dev` inside `frontend`.

Local endpoints: frontend `http://localhost:5173`, backend `http://localhost:8080/api/v1/system/ping`, Mailpit inbox `http://localhost:8025`, test-only S3Mock `http://localhost:9090`. Local Mailpit does not deliver messages to customer inboxes.

By default, `TAPOST_CARD_DEMO_ENABLED=false` and all separate commercial-release gates are false. Enabling local demo features requires the explicit test configuration in the [NFC SOP](docs/cards/README.md); never ship demo cards. Do **not** enable real commercial features without verified external approvals and a permanent domain.

## Tests and evidence

```bash
cd frontend
npm ci && npm run lint && npm run typecheck && npm test && npm run build

# In a second terminal with PostgreSQL available and DB_* configured:
cd backend
mvn -B verify
```

GitHub Actions workflows `ci.yml`, `phase1.yml` and `launch-readiness.yml` validate the frontend, Java, PostgreSQL/Flyway, security/ownership, launch-readiness checks and live Vite-to-Spring HTTP flows. Since TAPOST-005, `scripts/smoke_commerce.py` also validates order claim, payment verification, private proof, reserved stock, QA, shipping, delivery and refund checks with simulated approvals.

**TAPOST-005 verified before merge and reconfirmed by post-merge CI:**
[standard CI](https://github.com/catzdevw/TapostNFC/actions/runs/45311014032) and
[full-stack HTTP E2E](https://github.com/catzdevw/TapostNFC/actions/runs/45311014017) passed, with authenticated browser screenshots in the workflow artifact. These are automated software tests; they are **not** physical-device tests, real-money settlement or production infrastructure validation.

## Security and commercial launch

The backend enforces default-deny security, session/role/owner authorization, CSRF on mutations, sanitized private media, immutable NFC URLs and append-only card/financial event records. Admin checks and customer ownership are enforced server-side, not just by React route guards.

TAPOST-005's commercial issuance remains **OFF by default**. The independent flags for commerce, domain approval and operations approval must all be formally authorized, and the permanent HTTPS origin must be verified **before** real card identities can be issued. CI-only simulated flags do not authorize release. No real payment accounts or provider integrations are bundled.

Release prerequisites include approved business and legal policies, verified payment destination, customer support and shipping/refund procedures, domain ownership/renewal, trusted HTTPS reverse proxy, secured SMTP/private object storage, backups and restore tests, logging and monitoring, and **actual Android/iPhone NFC plus printed QR verification**. The historic GitGuardian incident 37217747 still needs a formal disposition even though current PR checks passed.

**TAPOST-006 deployment gate:** merging PR #6 into `main` does not enable commercial issuance. Require passing CI/E2E and explicit authorized approval before any production deployment, and never mistake software staging for real-world pilot acceptance.

See [operations](docs/operations/README.md), [product boundaries](docs/product/README.md) and [manual payment/fulfillment SOP](docs/commerce/README.md).

## TAPOST-006 — Production infrastructure and controlled pilot

[PR #6](https://github.com/catzdevw/TapostNFC/pull/6) added a real same-origin Nginx HTTPS gateway and container templates, an independent `prod` startup validation, bounded request correlation, and backend-rendered `/p/{slug}` social metadata/public pages that work for non-JavaScript crawlers. Only published, visibility-filtered data is rendered; nonpublished profiles return a neutral `noindex` response. This is a separate deployment design, **not evidence of live verified hosting**.

Read the [production deployment guide](docs/operations/production-deployment.md), [backup/restore procedure](docs/operations/backup-restore.md), [physical device pilot checklist](docs/pilot/README.md) and [blank release authorization form](docs/pilot/launch-gates.md). All hardware, domain, provider, paid-customer, legal, and operator approval steps remain external and uncompleted until real evidence is supplied.
