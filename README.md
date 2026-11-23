# TAPOST — NFC-connected identities

TAPOST connects physical NFC cards and matching QR codes to **one permanent public URL**. An authorized customer can later change the linked digital profile without reprogramming the card.

> **Status:** TAPOST-001 foundation validation in progress. The customer portal, admin operations, card activation, payments and actual digital profiles are **not implemented** yet.

## Documentation

- [Complete TAPOST system flow and diagrams](docs/SYSTEM_FLOW.md)
- [System architecture](docs/architecture/README.md)
- [API conventions](docs/api/README.md)
- [Product baseline](docs/product/README.md)
- [Developer setup, Windows instructions, CI smoke tests and security incident](docs/operations/README.md)

## Stack

**Frontend:** React 19 + TypeScript + Vite + React Router + Tailwind CSS 4.

**Backend:** Java 21 + Spring Boot 4.2 + Spring Security + Spring Data JPA + Flyway.

**Database:** PostgreSQL 17, with Docker Compose for local development and an ephemeral PostgreSQL service in GitHub Actions.

## Quick start (Bash)

Requires Java 21, Maven 3.9+, Node.js 22+ and Docker Compose. Run from the project root:

```bash
cp .env.example .env
# Replace example credentials with a unique local password in POSTGRES_PASSWORD and DB_PASSWORD.
docker compose --env-file .env up -d postgres
set -a; source .env; set +a
cd backend && mvn -B verify && mvn spring-boot:run
```

In a second terminal from the project root:

```bash
cd frontend && npm ci && npm run dev
```

Open `http://127.0.0.1:5173`. Verify the backend response at `http://127.0.0.1:8080/api/v1/system/ping` and the frontend-proxied response at `http://127.0.0.1:5173/api/v1/system/ping`. Both should return `{"status":"ok","service":"tapost-backend"}`.

See the [operations guide](docs/operations/README.md) for PowerShell setup, failure scenarios, database checks and smoke testing.

## Quality gates

```bash
cd frontend && npm ci && npm run lint && npm run typecheck && npm test && npm run build
cd backend && mvn -B verify
```

Backend integration tests require a running PostgreSQL instance and matching `DB_*` environment variables. `DatabaseMigrationTest` exercises real datasource connectivity, Flyway version 1, and Hibernate schema validation. GitHub Actions runs PostgreSQL and probes a running Spring Boot server directly and through Vite's API proxy.

## Security baseline

The API denies requests by default except the public health/ping endpoints; CSRF remains enabled. Session cookies are HttpOnly and SameSite=Lax, with `Secure=true` outside local HTTP development. Public NFC links `/t/{publicToken}` do not grant ownership; activation will use different private credentials. See the operations guide for investigation of GitGuardian incident 37217747 (likely a false-positive env-var substitution; scanner disposition not yet confirmed).

## Scope and next step

The original PRD remains the business baseline, but this repository is a fresh implementation, not an extension of the previous MVP. **Do not start TAPOST-002 until TAPOST-001B CI, database, proxy, and security gates pass and PR #1 is reviewed.**
