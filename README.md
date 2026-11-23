# TAPOST — NFC-connected identities

TAPOST connects physical NFC cards and matching QR codes to **one permanent public URL**. An authorized customer can later change the linked digital profile without reprogramming the card.

> **Status:** TAPOST-001 foundation under development. The customer portal, admin operations, card activation, payments and actual digital profiles are **not implemented** yet.

## Documentation

- [Complete TAPOST system flow and diagrams](docs/SYSTEM_FLOW.md)
- [System architecture](docs/architecture/README.md)
- [API conventions](docs/api/README.md)
- [Product baseline](docs/product/README.md)
- [Operations and launch gates](docs/operations/README.md)

## Stack

**Frontend:** React 19 + TypeScript + Vite + React Router + Tailwind CSS 4.

**Backend:** Java 21 + Spring Boot 4.2 + Spring Security + Spring Data JPA + Flyway.

**Database:** PostgreSQL 17, with Docker Compose for local development.

## Local prerequisites

Java 21, Maven 3.9+, Node.js 22+, npm, Docker Desktop/Compose.

## Start the app

```bash
cp .env.example .env
# Edit .env: choose your own password; keep POSTGRES_PASSWORD and DB_PASSWORD identical
docker compose --env-file .env up -d postgres
# Terminal A: export environment variables from the local .env file
set -a; . ./.env; set +a
cd backend && mvn spring-boot:run
# Terminal B (from the repository root)
cd frontend && npm install --no-audit --no-fund && npm run dev
```

Open `http://127.0.0.1:5173`. The Vite proxy forwards `/api/*` to the backend on `http://localhost:8080`. Public ping: `GET /api/v1/system/ping` should return `{"status":"ok","service":"tapost-backend"}`. Actuator probe: `GET /actuator/health`.

## Validate

```bash
cd frontend && npm install --no-audit --no-fund && npm run lint && npm run typecheck && npm test && npm run build
cd backend && mvn -B verify
```

GitHub Actions executes both test lanes. The first Flyway migration creates infrastructure metadata only; domain schema appears in later phases. `ddl-auto: validate` prevents Hibernate from changing the database.

## Security baseline

Current API requests are denied by default except public health/ping. CSRF is enabled. Session cookies are configured HttpOnly, SameSite=Lax, and Secure in nonlocal environments. For local HTTP, set `SESSION_COOKIE_SECURE=false`. **Do not** treat an NFC scan as proof of ownership: `/t/{publicToken}` will be an immutable public identifier, while activation uses a different secret.

## Scope and next step

The original PRD remains the business baseline, but this repository is a fresh implementation, not an extension of the previous MVP. Next: Phase 1 public marketing experience and secure authentication flows.
