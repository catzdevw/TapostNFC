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
