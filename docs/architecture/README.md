# TAPOST application architecture

TAPOST is a modular monolith: a single Spring Boot API with focused packages for accounts, orders, media, cards, inventory, profiles, audit and shared infrastructure. Controllers validate requests, services enforce business rules, and repositories persist state.

## Frontend

React Router separates public pages (`/`, `/products`, `/how-it-works`, `/faq`, `/order`, policy/support pages), account workflows (`/register`, `/login`, `/verify-email`, password recovery), customer `/dashboard`, and administrator `/admin`. Each sensitive screen consults `GET /api/v1/auth/me`, but **frontend route checks are only convenience**: authorization is enforced on the backend.

The Vite proxy forwards `/api/*` to Spring Boot on localhost:8080. Production should place frontend and backend under one HTTPS origin. Session state is in PostgreSQL via Spring Session JDBC; there is no JWT/local-storage credential.

## Backend and data

- `accounts`: normalized unique users, role/status, BCrypt password hashes, verification and reset tokens (SHA-256 stored in database), SMTP delivery, dedicated restricted admin provisioning
- `orders`: public quote inquiry, permanent public reference (not a secret), payload-fingerprint idempotency, initially `PENDING_REVIEW`/`UNPAID`, administrator read-only inquiries
- `media`: bounded image signature/decoding check, metadata-stripping PNG conversion, private S3-compatible object storage and authorized asset retrieval
- `common.security`: deny-by-default Spring Security filter, HttpOnly session security context, CSRF and transactional PostgreSQL-backed rate events
- `common.web`: predictable validation/error envelope
- Flyway: V1 infrastructure metadata, V2 users/tokens/orders/order items/audits/rate limits/Spring Session, V3 artwork metadata; Hibernate `ddl-auto=validate`

For lost password recovery, all sessions associated with the user are invalidated in `SPRING_SESSION`. Sensitive token links are never included in application logs and are removed from the browser address bar on render.

## Coming later

Reserved `/t/{publicToken}` URLs are not activated yet. A public token will identify a physical card but **never establish card ownership**. Card linking requires a separate one-time private activation invitation. Full inventory, payment confirmation, profile publishing and fulfillment are deliberately outside Phase 1.

## Deployment/operations constraints

Rate-limit identity keys are HMAC-hashed with `TAPOST_RATE_LIMIT_PEPPER` and persisted in PostgreSQL. The pepper must be stable and secret across production instances. Configure trusted reverse-proxy handling and edge rate limiting before production. Enable artwork storage only when the private bucket, network policies and backups are configured; S3Mock is test-only.

Before public launch, implement a retention/deletion policy for old tokens, rate-limit events, and artwork; verify an SMTP sending domain; security-review the site policies and session deployment; and test cross-instance session revocation and concurrency.

## TAPOST-003 stable profile identity

Flyway V4 introduces `profiles`, `profile_links` and `profile_assets`; it preserves V1–V3 and the order-bound `assets` table. One `profiles.owner_user_id` is unique per customer; links belong to a profile and have a stable stored display order. Fields have separate publication flags and the backend produces dedicated private and public DTOs.

A future NFC card must associate its immutable public token with `profiles.id`, **not with mutable profiles.slug**. Profile media uses non-guessable object keys and is proxied by the backend after publication or owner authorization. See [profile design](../profiles/README.md).

## TAPOST-004 — Card domain and physical identity

V5 adds `inventory_batches`, `cards`, `card_activations`, `card_qa_events`, `card_events` and `card_activation_attempts`. Domain code is in `ph.tapost.cards` and uses transactional JDBC row locking for enrollment, QA and activation. A database BEFORE UPDATE trigger rejects changes to issued token, canonical URL, reference, chip type and original inventory batch.

The permanent `/t/{token}` endpoint is server-side with cache disabled. Public resolver reads `cards.profile_id` (immutable UUID), validates card ACTIVE and profile PUBLISHED, then redirects to the current slug. No slug is stored in the NFC card. Audit tables retain actor, state change and relevant QA result without the private invitation secret. Hashed token comparison, expiry, recipient verification and serialized database locks guard single-use activation.

This is a **demo-only domain** until TAPOST-005 adds checked payment and fulfillment authorization. The `prod` profile refuses issuance irrespective of the demo flag, and default flags are disabled. See the [physical SOP](../cards/README.md).

## TAPOST-005 finance and delivery module

The existing modular monolith adds `ph.tapost.commerce`: `OrderOperationsService` (transactional lifecycle/finance), `OrderClaimService` (single-use private email-linking), `PaymentProofStorage` (private S3 PNG), `CommercialInventoryService`, `CommercialIssuancePolicy` (independent default-off release gate), controllers and DTOs.

Flyway V7 extends `orders` and creates `order_quotations`, `payment_submissions`, `payment_events`, `order_events`, `order_shipments`, `order_card_allocations`, `order_allocation_events`, `order_claim_tokens`. All financial, quotation and inventory audit events are immutable by PostgreSQL triggers; payments are never hard-deleted. The linked customer UUID remains independent from the anonymous order's stored email.

The existing `cards.public_token`, `cards.canonical_url`, and stable `profiles.id` contract is preserved. Non-demo inventory uses `inventory_batches.mode='COMMERCIAL'`; demo batches remain `DEMO`. Allocation locks card records with `FOR UPDATE SKIP LOCKED` and enforces one active order/card through a partial unique index. Physical production, QR/NFC QA and activation remain TAPOST-004 processes but require the independent commercial policy, verified payment and shipment/owner binding.

Production cannot infer approval from a CI result, a receipt screenshot or a customer POST request. Software verifies only that an authorized administrator attested external funds; operators must check the actual provider. See [commerce SOP](../commerce/README.md).
