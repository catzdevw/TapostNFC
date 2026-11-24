# TAPOST — Complete System Flow

> **Implementation note (24 November 2026):** The diagrams show the intended end-to-end business process, based on the *TAPOST Complete Product Requirements & System Build Blueprint v1.0* (23 November 2026). TAPOST-001 through TAPOST-005 have been merged into `main`. TAPOST-006 infrastructure and pilot-readiness changes are in [draft PR #6](https://github.com/catzdevw/TapostNFC/pull/6), subject to review. Software tests are green, but physical NFC/QR, live payment, shipping and production deployment remain unverified. Some diagrams include planned operator activities rather than automated system behavior. The previous MVP is superseded by this repository.

## 1. End-to-end business and user flow

This is the primary diagram. Read from top to bottom: **order → verification → production → activation → tap/scan → editable profile**.

```mermaid
flowchart TD
    START([Customer discovers TAPOST]) --> SITE[Explore public website and NFC products]
    SITE --> ORDER[Submit card order inquiry and design preferences]
    ORDER --> DBORDER[(Store order as PENDING_REVIEW)]
    DBORDER --> REVIEW[Admin reviews order, stock and artwork]
    REVIEW --> APPROVED{Order accepted?}
    APPROVED -->|No| CHANGES[Request changes or cancel]
    CHANGES --> REVIEW
    APPROVED -->|Yes| PAYMENT[Provide manual payment instructions]
    PAYMENT --> PAYCHECK{Admin verifies payment?}
    PAYCHECK -->|No| WAIT[Await payment or resolve discrepancy]
    WAIT --> PAYCHECK
    PAYCHECK -->|Yes| RESERVE[Reserve physical card stock for order]
    RESERVE --> ID[Create unique permanent public card token]
    ID --> URL[Generate canonical HTTPS card URL /t/token]
    URL --> QR[Generate QR using exact same URL]
    QR --> PROOF[Prepare and approve physical card print proof]
    PROOF --> PRINT[Print / customize physical card]
    PRINT --> WRITE[Staff writes the canonical URL to NFC using NFC Tools]
    WRITE --> QA{NFC read, QR scan, print and order match all pass?}
    QA -->|No| FIX[Correct or replace card; repeat QA]
    FIX --> QA
    QA -->|Yes| SHIP[Mark ready, ship and record delivery]
    SHIP --> INVITE[Admin sends expiring email-bound activation invitation]
    INVITE --> VERIFIED{Customer signs in and verifies email?}
    VERIFIED -->|No| VERIFY[Register / sign in / verify email]
    VERIFY --> VERIFIED
    VERIFIED -->|Yes| CLAIM{Valid, unused invitation and card available?}
    CLAIM -->|No| SUPPORT[Reject claim safely; show support path]
    CLAIM -->|Yes| LINK[Atomically assign card to verified customer account]
    LINK --> EDIT[Customer edits digital profile and public-field settings]
    EDIT --> PUB{Customer publishes valid profile?}
    PUB -->|No| DRAFT[Keep private draft; card shows neutral page]
    DRAFT --> EDIT
    PUB -->|Yes| ACTIVE[Activate card and publish digital profile]
    ACTIVE --> VISITOR[Another person taps NFC or scans printed QR]
    VISITOR --> RESOLVE[Server resolves /t/token]
    RESOLVE --> STATUS{Card ACTIVE and profile PUBLISHED?}
    STATUS -->|No| NEUTRAL[Show neutral inactive / unpublished page]
    STATUS -->|Yes| PROFILE[Open public profile /p/slug]
    PROFILE --> ACTION[Visitor calls, messages, visits links or saves contact]
    ACTIVE --> UPDATE[Owner updates published profile later]
    UPDATE --> SAME[Same card URL resolves to updated public profile]
    SAME --> VISITOR
```

**Important:** The public `/t/{token}` is a lookup link only, **never proof of card ownership**. Ownership is established through a separate one-time, expiring, email-bound invitation. Public tokens and invitation secrets must not be interchangeable. The card may be written before activation, and the public resolver must return a neutral page until the card and its profile are active and published.

## 2. System architecture and roles

Three web experiences share a **single React frontend and Spring Boot modular-monolith backend**, with server-enforced authorization.

```mermaid
flowchart TB
    V[Visitor] --> PUBLIC[Public website]
    C[Customer / Card Owner] --> CUSTOMER[Customer portal]
    A[TAPOST Admin] --> ADMIN[Admin portal]

    PUBLIC --> FRONT[React + TypeScript + Vite]
    CUSTOMER --> FRONT
    ADMIN --> FRONT
    FRONT --> API[Spring Boot REST API /api/v1]

    API --> SECURITY[Spring Security: sessions, roles and ownership checks]
    SECURITY --> PROFILE[Profiles: draft, publish, visibility, vCard]
    SECURITY --> CARDS[Cards: permanent tokens, QR, claims, disable]
    SECURITY --> ORDERS[Orders: payment, fulfillment, order history]
    SECURITY --> INVENTORY[Inventory: batches, production and QA]
    SECURITY --> AUDIT[Audit events and status transitions]

    PROFILE --> DB[(PostgreSQL)]
    CARDS --> DB
    ORDERS --> DB
    INVENTORY --> DB
    AUDIT --> DB

    PROFILE --> MEDIA[Object storage: approved image derivatives]
    CARDS --> EMAIL[Email provider: activation invitations]
    SECURITY --> EMAIL

    NFC[Physical NFC card] --> REDIRECT[Public HTTPS /t/token resolver]
    QRCODE[Printed QR code] --> REDIRECT
    REDIRECT --> CHECK{Active card and published profile?}
    CHECK -->|Yes| PUBPROFILE[Public digital profile]
    CHECK -->|No| INACTIVE[Neutral inactive page]
```

**Security:** React may hide unavailable actions for usability, but Spring Boot must independently validate every role, record owner, and lifecycle transition. Private account, shipping, payment, and draft details must never be returned in public profile responses.

## 3. Order, card and profile lifecycles

These are separate but coordinated state machines. Order payment and fulfillment are **not the same status**.

### Order payment

```mermaid
flowchart LR
    U[UNPAID] --> P[PENDING_CONFIRMATION]
    P -->|Verified| PAID[PAID]
    P -->|Rejected| REJECTED[REJECTED]
    PAID -->|Audited refund event| REFUNDED[REFUNDED]
```

### Order fulfillment

```mermaid
flowchart LR
    REVIEW[PENDING_REVIEW] --> AWAIT[AWAITING_PAYMENT]
    AWAIT --> PROD[IN_PRODUCTION]
    PROD --> READY[READY_TO_SHIP]
    READY --> SHIPPED[SHIPPED]
    SHIPPED --> DELIVERED[DELIVERED]
    PROD --> BLOCKED[QA_BLOCKED]
    BLOCKED -->|Fix and repeat QA| PROD
    REVIEW --> CANCELLED[CANCELLED]
```

Additional cancellations and corrections must follow an explicit audited policy, not unrestricted status edits.

### Physical card

```mermaid
flowchart LR
    STOCK[IN_STOCK] --> RESERVED[RESERVED]
    RESERVED --> PRINTED[PRINTED]
    PRINTED --> ENCODED[ENCODED]
    ENCODED --> QA[QA_PASSED]
    QA --> ASSIGNED[ASSIGNED]
    ASSIGNED --> ACTIVE[ACTIVE]
    ACTIVE --> DISABLED[DISABLED]
    ACTIVE --> LOST[LOST]
    ACTIVE --> REPLACED[REPLACED]
```

A card must pass the NFC/QR physical QA checks before it can be shipped. Ownership claims must be independently authorized.

### Digital profile

```mermaid
flowchart LR
    DRAFT[DRAFT] -->|Explicitly publish| PUBLISHED[PUBLISHED]
    PUBLISHED -->|Unpublish| DRAFT
    PUBLISHED -->|Audited admin safety action| SUSPENDED[SUSPENDED]
```

## 4. Example: what happens when someone taps?

Assume the customer has a card containing:

`https://<TAPOST-owned-domain>/t/7KXQ2M`

1. The phone reads the URL from NFC, or scans the identical URL printed as a QR code.
2. TAPOST looks up the permanent card token in PostgreSQL.
3. The server checks whether the card is active and points to a published profile.
4. If valid, the server redirects to the current profile, e.g. `/p/maria-santos`.
5. The visitor sees only approved, public contact details and links.
6. The owner can edit the profile later. The card's physical NFC payload and QR remain unchanged.

If the card is lost or disabled, the resolver instead shows a neutral TAPOST page. No owner's private information is exposed.

## 5. Primary application routes

| Path | Purpose |
|---|---|
| `/` | Public landing page |
| `/products`, `/how-it-works` | Offer and NFC instructions |
| `/order` | Order inquiry |
| `/login`, `/register` | Account access |
| `/verify-email`, `/reset-password` | Verified account recovery |
| `/activate` | Secure invitation redemption |
| `/dashboard` | Customer overview |
| `/dashboard/profile` | Edit and publish profile |
| `/dashboard/cards` | Card status and controls |
| `/p/{slug}` | Public published profile |
| `/t/{publicToken}` | Permanent card redirect |
| `/admin` | Admin operations overview |
| `/admin/orders` | Order and payment management |
| `/admin/cards` | Card generation, ownership and QA |
| `/admin/inventory` | Blank card stock |
| `/admin/customers`, `/admin/audit` | Customer support and audit history |

**Deployment caution:** `<TAPOST-owned-domain>` is a placeholder, not a confirmed production domain. Never permanently print or NFC-encode cards with a domain that TAPOST does not control.

## 6. Development phases

```mermaid
flowchart LR
    P0[0. Repository foundation] --> P1[1. Public website and auth]
    P1 --> P2[2. Digital profile system]
    P2 --> P3[3. Card links, inventory and activation]
    P3 --> P4[4. Orders, payment and admin QA]
    P4 --> P5[5. Security, device tests and pilot launch]
```

Each phase must have working backend, database, permission checks, automated tests, and documented evidence before being marked complete.

---

**Source:** TAPOST Complete Product Requirements & System Build Blueprint v1.0.  
**Document purpose:** system design, current architecture orientation, and future pilot-release gates. Actual implementation status is tracked in the root README; do not interpret planned steps or simulated CI approvals as completed live operations.

## TAPOST-004 — NFC card and activation flow

```mermaid
flowchart TD
    A[Admin registers demo NTAG213 batch] --> B[Allocate immutable 128-bit card token]
    B --> C[Store canonical URL and generate exact QR]
    C --> D[Reserve and print blank card]
    D --> E[Write URL with NFC Tools]
    E --> F[Record independent NFC readback and QR scan]
    F --> G{Both match URL in current QA cycle?}
    G -- No --> H[Record QA failure and rework]
    H --> E
    G -- Yes --> I[Pass final QA]
    I --> J[Issue 48-hour email-bound private invitation]
    J --> K[Customer signs in and verifies email]
    K --> L{Same email and unused invitation?}
    L -- No --> M[Reject without revealing owner]
    L -- Yes --> N[Customer confirms primary profile ownership]
    N --> O[Consume invitation and activate card]
    O --> P[Visitor taps NFC or scans QR]
    P --> Q[Server resolves permanent token]
    Q --> R{ACTIVE card and PUBLISHED profile?}
    R -- No --> S[Neutral unavailable 404]
    R -- Yes --> T[302 to current profile slug]
```

Physical card token is a public locator, never an ownership credential. TAPOST-004 permits **demo** provisioning only; verified payment and shipping controls belong to TAPOST-005.

## TAPOST-005 manual payment and order fulfillment

```mermaid
flowchart TD
  A[Guest creates inquiry] --> B[Admin reviews and versions quotation]
  B --> C[Admin approves price and emails instructions]
  C --> D[Verified account claims order with private one-time email token]
  D --> E[Customer submits payment reference and optional private proof]
  E --> F{Admin independently verifies bank/provider funds?}
  F -- No --> G[Reject and allow a new claim]
  G --> E
  F -- Yes --> H[Record PAID in append-only ledger]
  H --> I{Domain, inventory and operational approvals configured?}
  I -- No --> J[Stop commercial production]
  I -- Yes --> K[Reserve paid quantity with database row locks]
  K --> L[Physical printing and NFC encoding]
  L --> M{Independent NFC and QR QA pass?}
  M -- No --> N[QA block and rework]
  N --> L
  M -- Yes --> O[Ready to ship]
  O --> P[Admin records actual dispatch]
  P --> Q[Admin confirms delivery separately]
  P --> R[Email-bound owner activation invitation]
  R --> S[Verified owner explicitly activates card]
  S --> T[Public permanent tap token resolves current published profile]
```

This chart describes the manually operated business process; CI uses simulated money and shipping states and does not prove real payment, delivery or physical NFC compatibility.

## TAPOST-006 production topology and release gating

The same-origin HTTPS edge sends `/api/*`, `/t/*` and `/p/*` to Spring Boot and serves all other React routes statically. Public `/p/{slug}` metadata is rendered server-side from a published public projection. Production external providers are required (PostgreSQL, private S3, authenticated SMTP), backed by an operator recovery plan. Commercial issuance stays independently disabled until signed business/domain/operations approvals and **physical NFC/QR testing** are recorded. See [deployment](operations/production-deployment.md) and [physical pilot checklist](pilot/README.md).
