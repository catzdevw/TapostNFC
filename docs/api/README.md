# API baseline

Base path: `/api/v1`.

- `GET /api/v1/system/ping` → HTTP 200, `{"status":"ok","service":"tapost-backend"}`.
- `GET /actuator/health` → Actuator health probe.

Future errors use the envelope `{"code":"NOT_FOUND","message":"Resource not found","timestamp":"..."}`; avoid exposing stack traces. All future business APIs require authenticated sessions, ownership authorization, request DTO validation, consistent status handling, appropriate CSRF protection and integration tests.

`/t/{publicToken}` is reserved as a public frontend route until a backend card resolver is implemented; it must never function as an activation credential.
