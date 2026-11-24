# TAPOST-005 — Manual commerce operations

TAPOST-005 connects existing public inquiry orders to **audited quotations, manual payment verification, non-demo card inventory, NFC/QR production QA, fulfillment, and delivery**. The system is not an automatic payment gateway or a verified live deployment. All money is stored as integer **PHP centavos**.

## Operator duties and release boundary

A successful software CI run or customer-uploaded receipt does **not** prove funds, domain ownership, supplier shipment or NFC encoding. The business operator must verify every real-world claim independently. The commercial release policy is **off by default** and independent of `TAPOST_CARD_DEMO_ENABLED`.

Commercial issuance requires **all** of: `TAPOST_COMMERCE_ENABLED=true`, `TAPOST_DOMAIN_APPROVED=true`, `TAPOST_OPERATIONS_APPROVED=true`, and `TAPOST_VERIFIED_CARD_ORIGIN` equal to an owned, permanent HTTPS root origin with no path/port/user-info. The origin is persisted on the card and can never be rewritten, even if the customer's profile slug changes. Setting flags without actual approvals is unsafe. CI simulates flags only in an ephemeral test environment using a fictional host and **does not authorize production**.

The customer sees an approved quotation and manual instructions only if the business configures actual methods and instructions; no GCash/Maya/bank account was supplied by the owner, so the defaults are intentionally empty. No payment gateway/provider is connected.

## Daily operator checklist

1. Open **Admin → Orders** and review an actual `PENDING_REVIEW` inquiry, customization and artwork. Do not assume order price or shipping rate.
2. Enter an integer-centavo unit price, shipping, and adjustment. Save one immutable quote version; corrections create a **new version before approval**.
3. Approve the chosen quote. Server transitions to `AWAITING_PAYMENT` and emails the customer. Explicit configured payment instructions are required.
4. Ask the customer to register and verify email, then open **Customer → My orders** and request a private claim email using their reference. The customer must explicitly consume that single-use token to associate a guest inquiry with their account; **matching email text alone is never authorization**.
5. Customer submits payment method, transaction reference, exact approved centavo amount and optional private PNG/JPEG receipt. The claim changes state only to `PENDING_CONFIRMATION`.
6. Check the bank/GCash/Maya records **outside TAPOST** for settled funds and exact amount/reference. If absent, reject and request a new claim. If present, check the explicit attestation box and confirm. Only an administrator can change status to `PAID`. Replays and conflicting approvals are denied.
7. For commercial inventory, first have verified HTTPS origin approval and business/ops sign-off. Register **commercial** supplier batches (not demo batches), then allocate permanent non-demo card identities under the gate. Stock count cannot exceed recorded blank cards. **Do not encode or print before payment is verified.**
8. On each paid order, choose **Reserve cards** to atomically reserve exactly the ordered number of non-demo cards. Postgres row locks plus an active-allocation uniqueness index prevent two orders using the same card.
9. Open **Admin → NFC Provisioning** for every allocated card. Record `PRINT`, `ENCODE`, physical `NFC_READBACK` and independent printed `QR_SCAN` with the **exact canonical URL**. If either fails, choose REWORK and record fresh evidence. A failed QA order can be placed in `QA_BLOCKED`.
10. **Ready to ship** is available only when the order is `PAID`, allocation count equals purchased quantity, and every allocated card is `QA_PASSED`.
11. **Ship** records courier, reference, optional validated HTTPS tracking URL, actor and timestamp. It does not imply delivery. **Deliver** requires a separate operator confirmation after dispatch.
12. The authenticated, verified owner can activate shipped commercial cards via the separate TAPOST-004 email-bound invitation. The public NFC token never grants ownership, and shipping cannot automatically activate a card.

## Financial ledger and refund/cancellation policy

- Lifecycle: `PENDING_REVIEW → AWAITING_PAYMENT → IN_PRODUCTION → READY_TO_SHIP → SHIPPED → DELIVERED`. `QA_BLOCKED` and `CANCELLED` are exceptional states.
- Payment: `UNPAID → PENDING_CONFIRMATION → PAID`; rejection returns `REJECTED` and permits a new claim. A full externally settled refund is separately recorded as `REFUNDED`.
- Quote versions, payment decisions, order transitions and allocation events use **append-only** database history. No hard deletes.
- Never silently change quote totals after payment. Refunds need actual external-settlement confirmation and a reason; the initial implementation supports **full refunds before irreversible production/shipping only**. Partial refunds, chargebacks, disputes and post-shipment return merchandise authorization require a separately approved business workflow.
- Cancelling a paid order requires a recorded **REFUNDED** state first. Only still-unprinted `RESERVED` cards can be released; printed/encoded cards are not silently returned to blank inventory. Terminal NFC cards remain terminal.
- Paid orders cannot enter commercial production until the separate release policy permits it. A proof upload alone never marks payment verified.
- Exact provider account details, payment-receipt retention period, refund timeframes, customer support, pickup/courier scope, cancellation fees and shipping policy need business-owner approval before real orders.
- Request the business owner's approval for an operational refund policy and customer-facing terms before release.

## Privacy and security

- Private order access is enforced by `orders.owner_user_id` set only via verified session plus a 24-hour, 32-byte, one-time **email claim secret**, hashed at rest. Anonymous inquiries never auto-attach.
- Financial submissions require owner authentication and CSRF. Admin payment verification, pricing, card reservation and shipping require an ADMIN session.
- Proof images are re-encoded as metadata-stripped PNG (max 5 MB input, 4000px dimensions, 12 megapixels), in private S3-compatible storage. Only the owning customer and admins can fetch them through authenticated API routes; receipts are not public assets.
- Database row locks protect order status transitions; `SKIP LOCKED` protects stock reservation; partial unique indexes prevent multiple pending payment claims or active allocation of a single card.
- No public card profile ever includes private shipping addresses, customer payment data or bank references.
- Production still needs a verified payment destination, domain ownership, HTTPS/reverse proxy controls, sender SPF/DKIM, real inventory counts, physical multi-device NFC/QR test evidence, actual delivery confirmation, backup/restore/retention planning and owner-approved policies.
- Historical GitGuardian incident 37217747 remains subject to separate owner disposition; no scanner is disabled.

## Technical validation

`backend/src/main/resources/db/migration/V7__order_commerce.sql` extends `orders` and adds immutable quotation/payment/order/allocation event tables, payment submissions, shipments, and private order-claim tokens. Existing V1–V6 and card identity triggers are unchanged.

`scripts/smoke_commerce.py` runs with PostgreSQL, Mailpit and S3Mock in GitHub Actions, and checks scoped ownership, quotation versions, approval/rejection, idempotency, simulated settlement attestation, non-demo stock registration and allocation, NFC/QR QA, dispatch/delivery and refund/cancellation. **CI uses fictional payment and domain approvals only**, not real money or physical hardware. Captured browser screenshots live in the workflow artifact.

See [API](../api/README.md), [operations](../operations/README.md) and [physical NFC SOP](../cards/README.md).
