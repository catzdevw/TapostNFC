# TAPOST-004 — NFC provisioning and secure activation SOP

## Release boundary

TAPOST-004 **does not authorize commercial card issuance**. TAPOST-005 adds audited manual payment/fulfillment integration and a **separate default-off commercial policy**, now merged to `main`. The software integration is tested, but it does not verify a real payment, shipment, physical QA result or domain approval. Production/default `TAPOST_CARD_DEMO_ENABLED=false` blocks issuance and invitation creation. In a `prod` Spring profile, issuance stays blocked even if the demo flag is mistakenly true. Only local or CI environments with `TAPOST_CARD_DEMO_ENABLED=true`, `TAPOST_CARD_BASE_URL` set and **`demo:true`** on the card create request may create/activate test cards. Do not ship demo cards.

No verified TAPOST domain has been supplied. Do not assume ownership of tapost.ph. For local development set:
```bash
TAPOST_CARD_DEMO_ENABLED=true
TAPOST_CARD_BASE_URL=http://127.0.0.1:5173
TAPOST_CARD_INVITATION_HOURS=48
```
The last setting must remain between 1 and 72 hours. The card origin is validated at issuance and stored **immutably**, along with the 128-bit random token. Changing the configuration later does **not** change printed QR/NFC payloads. An admin must not repoint an already issued card to another origin. Actual production authorization still needs verified domain ownership, a written change-control process, full HTTPS, approved real-world business operations, and the TAPOST-005 payment/fulfillment controls.

## Physical workflow — NTAG213

1. Buy **blank NTAG213 PVC cards** and record the supplier, received quantity and unique batch reference in **Admin → NFC Cards** (`/admin/cards`).
2. Register one **demo** card record per blank card. It receives an internal UUID, `TP-...` reference, cryptographically random 128-bit public token, and one canonical URL `<origin>/t/<token>`.
3. Compare the canonical URL against intended physical card artwork. Download the **server-generated QR PNG** and print the code without changing it.
4. Record **RESERVE** and **PRINT** in the admin checklist (only in that order).
5. On an NFC-enabled phone, open **NFC Tools** → Write → Add Record → URL/URI; paste **the exact canonical URL**; write it to the selected physical card. Record **ENCODE**.
6. **Independent NFC test:** use an Android phone with NFC enabled, and, where supported, a compatible iPhone. Tap/read the programmed card; record the actual URL returned, test type `NFC_READBACK`, PASS/FAIL, and admin notes.
7. **Independent QR test:** scan the printed QR using a camera/QR app on a separate phone; record actual destination URL with test type `QR_SCAN` and PASS/FAIL. Do not infer QR correctness from visual appearance alone.
8. **Final QA** accepts only when the latest NFC readback and QR result for the current QA cycle are both PASS **and** match the exact canonical URL. If a test fails, correct/rewrite the physical card and use **REWORK** to start a fresh QA cycle. Every prior result and transition stays in history.
9. After QA passes, use **Issue activation** to send a one-time invitation to the intended customer's email. They must sign in, verify the same email, open `/activate`, review the request and **explicitly confirm**. The NFC token itself is never a claim credential.
10. Customer views activated cards in `/dashboard/cards`, including the immutable URL and the protected QR download. A lost/disabled card immediately stops resolving; issue a **new card identity** for replacement.

**Real physical compatibility, readback and print-scanning must be tested by an operator.** CI can verify generated QR content, HTTP routing and recorded QA criteria; CI cannot touch actual NTAG213 hardware or prove artwork was correctly printed. NXP's [NTAG213/215/216 datasheet](https://www.nxp.com/docs/en/data-sheet/NTAG213_215_216.pdf) specifies NTAG213 **144 bytes user memory**, including space consumed by NDEF structures. The backend applies a conservative URL UTF-8 plus 16-byte budget of ≤144 bytes, not a claim that every device's NDEF layout has been physically verified. Verify actual tag bytes and URI prefix optimization before printing production batches.

## Security and ownership

- Permanent public token: a random 16-byte URL-safe Base64 string without padding (22 characters). The card record stores the exact issued URL. Database trigger rejects token/URL/reference mutation.
- Invitation: a distinct 32-byte random, single-use secret; only SHA-256 stored in database; issued by admin to a normalized recipient email; 48-hour default expiry; outstanding invitations can be revoked or reissued, invalidating older links.
- The secret is delivered only by SMTP. The `/activate` page removes `?token=` from browser history, keeps pending token in **tab-scoped sessionStorage only** until activation, and never redeems automatically on GET.
- Only verified matching `CUSTOMER` sessions may redeem. Activation links to the customer's already-created stable `profiles.id`. Card scans cannot claim identity; customers cannot link arbitrary card IDs.
- Public `GET /t/{publicToken}` is handled by **Spring Boot**, not the React SPA. If the card is ACTIVE **and** linked to a PUBLISHED profile, it returns HTTP 302 to that current profile's `/p/{slug}` on the card's immutable origin. All other states (including unknown/disabled/lost/suspended/unpublished) produce a common neutral HTTP 404 HTML page. Both have `Cache-Control: no-store`.
- Card QA and lifecycle history are separate append-only tables; ADMIN-only operations, owner-only card management and CSRF for writes are enforced by Spring Security. Failed redemption attempts are recorded without the raw token. Redemption rate events persist independently from failed transactions.
- Disable/LOST/REPLACED are terminal, not toggleable. One owner can hold multiple cards pointing to the same stable profile UUID; disabling one does not affect the other.

## Reverse proxy and deployment

During local Vite development, `/api/*` **and** `/t/*` proxy to Spring Boot at localhost:8080. In production, deploy under one HTTPS origin with a reverse proxy rule that sends `/t/` to Spring Boot **before** the React SPA catch-all. For example, a conceptual Nginx arrangement:

```nginx
location ^~ /t/ { proxy_pass http://tapost-backend:8080; }
location ^~ /api/ { proxy_pass http://tapost-backend:8080; }
location / { try_files $uri $uri/ /index.html; }
```

This is a template, **not an installed production configuration**. Set TLS, forwarded headers, HSTS, host allowlisting and proxy-aware security before deployment. Never send `/t/*` to a frontend placeholder or redirect to a user-supplied external target. Do not move an issued token to another domain without explicit replacement handling.

## Demo test matrix and remaining blockers

Flyway V6 enforces append-only QA/card/attempt evidence, immutable invitation bindings, nonextendable invitation expiry, and terminal card ownership/status guards.

GitHub workflow `.github/workflows/phase1.yml` runs the existing Phase 1/2 E2E plus `scripts/smoke_cards.py`: server-issued URLs, disabled/unknown neutral response, stored QR PNG, separate NFC/QR test evidence, state transitions, SMTP activation, wrong recipient, replay, slug changes, one profile/multiple cards, customer ownership, disabled isolation, and audit events. Java test `CardQrServiceTest` decodes QR pixels with ZXing to verify exact URL content. V5 migration is exercised against actual PostgreSQL 17 with Hibernate validation.

Production blockers: proven domain ownership and permanent HTTPS origin, **external authorization of TAPOST-005 commercial payment/fulfillment gates**, real NFC hardware and QR print tests on several phone models, verified mail sending domain, security/QA policy sign-off, operational support and card replacement process, policy/legal approval, backups/restore and storage, existing GitGuardian incident review, server-rendered public profile social metadata, and shipping/pricing rules. No revenue or successful physical activation is implied by software tests.

## TAPOST-005 commercial allocation (separate from demo)

Commercial cards must be registered in an approved non-demo stock batch, without using `TAPOST_CARD_DEMO_ENABLED`. For each paid order, administrator reservation binds exactly the purchased number of registered cards and changes their state to RESERVED. Releasing before printing is allowed with audit; printing/encoding prevents reuse as a blank. Physical NFC Tools writing, independent NFC and QR readback, pass/fail records and QA cycle history remain unchanged. Both tests must pass before order dispatch. Commercial activation invitations are authorized **after** shipping and only for the customer whose verified account explicitly owns the order.

The three separate production issuance approvals default false, and no real domain or hardware test is claimed. See [commerce SOP](../commerce/README.md).
