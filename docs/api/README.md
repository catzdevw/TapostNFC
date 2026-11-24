# TAPOST Phase 1 REST API

Base path: `/api/v1`. The frontend and backend run on the same origin (Vite proxy in development). Public state-changing requests still need CSRF.

## CSRF and session flow

1. `GET /api/v1/auth/csrf` returns `{"headerName":"X-CSRF-TOKEN","token":"..."}` and sets a session cookie.
2. Use `credentials: "same-origin"` and include the returned token as the named request header on each POST.
3. `POST /api/v1/auth/login` creates a server-side Spring Session JDBC session, rotates its identifier, and returns account info.
4. `GET /api/v1/auth/me` returns the current account; non-authenticated requests are denied.
5. After login/logout, get a fresh CSRF token. Never store credentials in localStorage.

## Account endpoints

| Method | Path | Access | Body |
|---|---|---|---|
| GET | `/auth/csrf` | public | none |
| POST | `/auth/register` | public + CSRF | `displayName, email, password, acceptsTerms` |
| POST | `/auth/verify-email` | public + CSRF | `token` |
| POST | `/auth/verification/resend` | public + CSRF | `email` |
| POST | `/auth/login` | public + CSRF | `email, password, portal` (`customer` or `admin`) |
| GET | `/auth/me` | signed-in | none |
| POST | `/auth/logout` | signed-in + CSRF | empty JSON |
| POST | `/auth/password/forgot` | public + CSRF | `email` |
| POST | `/auth/password/reset` | token-authorized + CSRF | `token, newPassword` |

Example registration:

```json
{"displayName":"Sample Owner","email":"owner@example.test","password":"unique-long-password-here","acceptsTerms":true}
```

Registration returns HTTP 202 with a generic response to avoid revealing whether an address exists. Verification links expire after 24h; password-reset links after 30m. Both are single-use and hashed at rest. Actual delivery is by SMTP; local development uses Mailpit.

Example account response:

```json
{"id":"example-uuid","displayName":"Sample Owner","email":"owner@example.test","role":"CUSTOMER","emailVerified":false,"createdAt":"2026-11-23T00:00:00Z"}
```

## Public order inquiry

`POST /orders` accepts JSON (without artwork) or `multipart/form-data` with a JSON part named `order` and optional binary `artwork` part. Every submission requires a UUID `Idempotency-Key` request header and the CSRF header.

```json
{
  "customerName":"Sample Owner","email":"owner@example.test",
  "contactNumber":"09171234567","productCode":"TAPOST_STANDARD",
  "quantity":2,"customizationPreferences":"Simple black name and logo",
  "businessName":"Sample Studio","deliveryDetails":"Bohol, Philippines",
  "additionalMessage":"","privacyAccepted":true
}
```

Expected HTTP 201 response:

```json
{"reference":"TP-EXAMPLE1234567","fulfillmentStatus":"PENDING_REVIEW","paymentStatus":"UNPAID"}
```

The reference above is illustrative, not an actual issued order. Repeating the same idempotency key and payload returns the original reference; changing the payload returns HTTP 409. Customers cannot set payment or fulfillment status. Artwork accepts JPEG/PNG under 5 MB; files are re-encoded to PNG without original metadata and stored privately. WebP is not supported in Phase 1.

## Administrator read-only endpoints

- `GET /admin/orders?page=0&size=20` — requires `ROLE_ADMIN`; pageable inquiry list (size 1–100), includes customer contact/order details
- `GET /admin/orders/{orderId}/artwork` — administrator-only private PNG asset, if uploaded

No endpoint exists to mark orders paid, assign NFC cards or change fulfillment states.

## Errors and limits

A validation error returns HTTP 400:

```json
{"code":"VALIDATION_ERROR","message":"Please review your information.","fieldErrors":{"email":"Invalid value"},"requestId":"example-request-id"}
```

Other statuses: 401 invalid credentials, 403 unauthorized/CSRF rejection, 409 idempotency conflict, 422 invalid artwork, 429 excessive attempts, 503 artwork storage unavailable. Many Spring Security-generated errors may return an empty body; the frontend handles those defensively.

Rate limits (per server-observed client address unless otherwise specified): registration 8/h, verification resend 8/h, forgot 8/h, login 12 per 15m by address+email, order 12/h. Use edge controls and a stable HMAC pepper in production.

## Additional probes

- `GET /api/v1/system/ping`: `{"status":"ok","service":"tapost-backend"}`
- `GET /actuator/health`: `{"status":"UP"}` with the underlying database healthy

## TAPOST-003 profile endpoints

All endpoints use `/api/v1`. Private routes require an authenticated CUSTOMER session with CSRF for POST, PATCH and DELETE. `GET /profiles/*` routes are public and never return account data.

| Method | Route | Role | Purpose |
|---|---|---|---|
| GET | `/me/profile` | CUSTOMER | Read editable primary profile or 404 |
| POST | `/me/profile` | CUSTOMER | Create primary profile; 201 |
| PATCH | `/me/profile` | CUSTOMER | Update editable profile with `version`; 409 on stale revision |
| GET | `/me/profile/preview` | CUSTOMER | Private preview using public-visible projection |
| POST | `/me/profile/publish` | CUSTOMER / verified email | Publish complete profile |
| POST | `/me/profile/unpublish` | CUSTOMER | Return published profile to draft |
| POST | `/me/profile/avatar` | CUSTOMER | Multipart file part `file`; requires configured S3 |
| GET | `/me/profile/avatar` | CUSTOMER | Private image/png response |
| DELETE | `/me/profile/avatar` | CUSTOMER | Remove association; 204 |
| GET | `/profiles/{slug}` | PUBLIC | Published, visibility-filtered JSON or neutral 404 |
| GET | `/profiles/{slug}/avatar` | PUBLIC | Image only if published and present |
| GET | `/profiles/{slug}/vcard` | PUBLIC | Download vCard made from public fields only |
| POST | `/admin/profiles/{id}/suspend` | ADMIN | Suspend and immediately hide profile |
| POST | `/admin/profiles/{id}/restore` | ADMIN | Restore suspended profile to draft |

Example `POST /me/profile` or `PATCH /me/profile` request:

```json
{
  "slug":"alex-morgan",
  "displayName":"Alex Morgan",
  "professionalTitle":"Creative Director",
  "businessName":"Example Studio",
  "biography":"Building brands and digital experiences.",
  "contactEmail":"contact@example.org",
  "phoneNumber":"+639171234567",
  "websiteUrl":"https://example.org",
  "address":"Bohol, Philippines",
  "titlePublic":true,
  "businessPublic":true,
  "biographyPublic":true,
  "emailPublic":false,
  "phonePublic":false,
  "websitePublic":true,
  "addressPublic":false,
  "links":[
    {"type":"SOCIAL","label":"Instagram","url":"https://instagram.com/example","isPublic":true},
    {"type":"CUSTOM","label":"Private link","url":"https://example.org/private","isPublic":false}
  ],
  "version":null
}
```

For PATCH, use the current numeric `version` from `GET /me/profile`. The server ignores any supplied `ownerId` because ownership is determined by the session. API responses contain status, version and timestamps privately; the public response contains only approved fields. When no profile is public, return `PROFILE_UNAVAILABLE` and HTTP 404 rather than revealing owner identity or draft status.

Publication requires an email-verified customer, a display name, visible professional title and at least one visible contact action (contact email, phone, website or link). A suspended profile cannot be self-republished.

The original `/t/{publicToken}` NFC card resolver remains reserved for TAPOST-004. The public profile UUID persists across slug changes.

## TAPOST-004 — Card issuance, QA and activation (additive)

All JSON routes except the public resolver begin with `/api/v1`. ADMIN paths require `ROLE_ADMIN`; customer paths require `ROLE_CUSTOMER`. POST requires the existing CSRF/session header. Raw activation secrets are never in any administrator response or logs.

| Method | Path | Role | Request |
|---|---|---|---|
| POST | `/admin/cards/batches` | ADMIN | `{"reference":"BATCH-001","supplier":"Test Supplier","quantityReceived":10}` |
| GET | `/admin/cards/batches` | ADMIN | Latest 100 batches |
| POST | `/admin/cards` | ADMIN | `{"batchId":"<uuid>","demo":true}` (demo only) |
| GET | `/admin/cards?page=0&size=20` | ADMIN | Pageable, size 1–100 |
| GET | `/admin/cards/{id}` | ADMIN | Card, status history and QA results |
| GET | `/admin/cards/{id}/qr` | ADMIN | Private `image/png` attachment |
| POST | `/admin/cards/{id}/provisioning` | ADMIN | `{"action":"RESERVE","notes":"..."}`; actions: RESERVE, PRINT, ENCODE, REWORK, FINAL_PASS |
| POST | `/admin/cards/{id}/qa` | ADMIN | `{"testType":"NFC_READBACK","passed":true,"observedUrl":"<exact card URL>","notes":"..."}` |
| POST | `/admin/cards/{id}/issue-activation` | ADMIN | `{"email":"customer@example.test"}` (issues/reissues) |
| POST | `/admin/cards/{id}/revoke-activation` | ADMIN | Empty JSON; returns card to QA_PASSED |
| POST | `/admin/cards/{id}/disable` | ADMIN | `{"status":"DISABLED"\|"LOST"\|"REPLACED"}` |
| POST | `/activations/preview` | CUSTOMER | `{"token":"<private invitation secret>"}` |
| POST | `/activations/redeem` | verified CUSTOMER | `{"token":"<private invitation secret>"}` |
| GET | `/me/cards` | CUSTOMER | Only authenticated owner's linked cards |
| GET | `/me/cards/{id}/qr` | card owner | Active card QR PNG |
| POST | `/me/cards/{id}/disable` | card owner | `{"status":"LOST"\|"DISABLED"}` |
| GET | **`/t/{publicToken}`** | PUBLIC | 302 to current published /p/{slug} or neutral 404 |

Card JSON:
```json
{
  "id":"<immutable UUID>",
  "reference":"TP-<random reference>",
  "batchReference":"BATCH-001",
  "chipType":"NTAG213",
  "canonicalUrl":"http://127.0.0.1:5173/t/<random token>",
  "status":"IN_STOCK",
  "demo":true,
  "orderId":null,"ownerId":null,"profileId":null,
  "createdAt":"2026-11-24T00:00:00Z","activatedAt":null,"qaCycle":0,"version":0
}
```
The above is a **shape example**, not a real issued card. Permanent `canonicalUrl` and public token are immutable; the future NFC resolver looks up `profileId` UUID, not the mutable profile slug.

State machine: `IN_STOCK → RESERVED → PRINTED → ENCODED → QA_PASSED → ASSIGNED → ACTIVE`. `REWORK` on encoded/QA-passed returns to ENCODED and invalidates current-cycle QA evidence. Separate NFC and QR matching observations are needed for FINAL_PASS. `DISABLED`, `LOST`, `REPLACED` are terminal. Assignment status represents an **invited recipient**, not an authenticated owner until redemption.

Typical errors: 400 invalid input/QR mismatch/invitation, 403 forbidden/CSRF/unverified or wrong recipient, 404 unknown/other-owner card, 409 invalid transition, batch full, missing profile or concurrent change, 429 rate limit, 503 issuance disabled or invalid canonical domain. Never use a public card token for activation.

V6 hardens audit tables as append-only and makes invitation identity/nonextendable expiry, assigned ownership and terminal card statuses immutable at database level.

## TAPOST-005 — Commercial operations API (additive)

All JSON APIs use `/api/v1` and require the existing session cookie/CSRF for writes. ADMIN routes are role guarded; customer routes require an authenticated, email-verified CUSTOMER and ownership of the linked order.

| Method | Route | Purpose |
|---|---|---|
| GET | `/admin/dashboard` | Real operational counts |
| GET | `/admin/orders?page=0&size=20&search=&state=` | Searchable/filtered paginated orders |
| GET | `/admin/orders/{id}` | Private order, quotes, payments, cards, shipment, events |
| POST | `/admin/orders/{id}/quotation` | Store immutable quote version (centavos) |
| POST | `/admin/orders/{id}/approve` | Approve quote and email configured manual instructions |
| POST | `/admin/orders/{id}/verify-payment` | Administrator checks external funds and confirms |
| POST | `/admin/orders/{id}/reject-payment` | Reject pending claim for resubmission |
| POST | `/admin/orders/{id}/reserve-cards` | Paid-only atomic physical inventory reservation |
| POST | `/admin/orders/{id}/release-reservations` | Release only unprinted RESERVED allocations |
| POST | `/admin/orders/{id}/qa-blocked` | Audit a physical QA block |
| POST | `/admin/orders/{id}/ready-to-ship` | Require paid, correct quantity, complete NFC+QR QA |
| POST | `/admin/orders/{id}/ship` | Authorized dispatch, tracking metadata |
| POST | `/admin/orders/{id}/deliver` | Separate delivery confirmation |
| POST | `/admin/orders/{id}/refund` | Full external-refund attestation, audited |
| POST | `/admin/orders/{id}/cancel` | Controlled cancellation |
| GET | `/admin/orders/{id}/payments/{paymentId}/proof` | Administrator-only private image/png |
| GET | `/admin/inventory` | Batch and card stock reconciliation |
| POST | `/admin/inventory/commercial-batches` | Explicit-gate commercial batch registration |
| POST | `/admin/inventory/commercial-cards` | Explicit-gate non-demo permanent card |
| GET | `/me/orders` | Only explicitly linked customer orders |
| GET | `/me/orders/{id}` | Private customer status |
| GET | `/me/orders/payment-config` | Approved available methods and instructions |
| POST | `/me/orders/claim-request` | Send generic private verified-email link request |
| POST | `/me/orders/claim` | Redeem single-use order ownership secret |
| POST | `/me/orders/{id}/payment` | Exact-amount claim JSON or multipart |
| GET | `/me/orders/{id}/payments/{paymentId}/proof` | Owner-only payment proof image/png |

**Quotation body:** `{"unitCentavos":12500,"shippingCentavos":1500,"adjustmentCentavos":-250,"notes":"Approved manually"}`. Unit price and shipping are nonnegative integer centavos; the server computes items and grand total using checked integer arithmetic. The approved snapshot is immutable and only a new version may correct a pre-payment quotation.

**Payment body:** `{"method":"GCASH","reference":"<customer transaction reference>","amountCentavos":26250,"idempotencyKey":"<uuid>"}` (the example amount is illustrative). The customer can also submit multipart with JSON `payment` part and an optional `proof` PNG/JPEG. Initial state is always `PENDING_CONFIRMATION`. Supported methods are operator-configured; no real provider accounts are bundled.

**Admin payment review:** `{"submissionId":"<uuid>","notes":"Checked bank statement","fundsConfirmed":true}` for verification. A false attestation blocks approval. This flag is a manual operator assertion, not an automated bank check. Rejection uses the same submission and review notes with `fundsConfirmed:false`.

**Refund:** `{"notes":"Externally settled full refund","confirmedExternally":true}`. A refund cannot be silently recorded for an already-shipped or irreversibly produced card. Cancellation needs `{"notes":"Reason","confirmedExternally":false}`.

**Shipment:** `{"courier":"Approved courier","reference":"<actual tracking>","trackingUrl":"https://example.org/track","notes":"Dispatched"}`. Tracking URL is optional; non-HTTPS schemes are rejected.

**Commercial inventory:** `POST /admin/inventory/commercial-batches` body `{"reference":"BATCH-1","supplier":"Supplier","quantityReceived":10}`; `POST /admin/inventory/commercial-cards` body `{"batchId":"<uuid>"}`. Both operations fail closed unless three separate issuance approvals plus a verified HTTPS origin are configured. Existing `/admin/cards` demo endpoints remain isolated.

A card may be assigned to only one active order. Commercial NFC QA uses the existing TAPOST-004 endpoints, but the server requires an active paid order. Commercial activation invitations may be issued only after shipment to the verified owner associated with that order.

## TAPOST-006 crawler-visible public profile (draft PR)

`GET /p/{slug}` (public, `text/html; charset=utf-8`) is implemented in Spring Boot for direct requests and non-JavaScript social crawlers. Production Nginx forwards `/p/` to Spring Boot; development Vite may still route to the React profile. Published profiles receive escaped `og:title`, `og:description`, `og:url`, optional `og:image` (published avatar only), Twitter summary metadata, canonical URL, and a functional server-rendered public contact/links/vCard page. No login email, private address, hidden links, unpublished biography or owner-only data is emitted. Unknown/draft/suspended profiles return a neutral HTTP 404 with `noindex`, no field disclosure and no store caching. See [profile privacy](../profiles/README.md).
