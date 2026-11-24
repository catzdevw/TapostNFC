# TAPOST-006 — Physical NFC and paid-customer pilot acceptance

**Status:** operator playbook and blank evidence templates. **Zero real-device/real-payment pilot results are provided.** Software E2E tests simulate paid approval, QA, shipment and delivery; these DO NOT count as physical device results.

## Gate 0 — authorized readiness meeting

The business owner, technical lead and operations lead must record explicit sign-off on [release controls](launch-gates.md). Pay particular attention to a real owned permanent HTTPS domain and cert-renewal owner; validated bank/GCash/Maya recipient; private storage and sender; production restore test; customer support; pricing/returns/legal terms; and approved release to handle real customers. Commercial issuance flags stay false until all sign-offs and hardware checks are complete.

## Device acceptance — each NTAG213 card

1. Physically receive a blank supplier card and record batch/reference/chip type/quantity received and condition. Reject suspected incompatible, cloned or damaged stock.
2. Register card identity **only after** permanent-domain approval and its associated verified paid order. Record immutable `/t/{token}` URL and printed QR payload; note byte length/NDEF size against NTAG213's 144-byte user memory limit.
3. Use an actual NFC-capable phone with **NFC Tools → Write → URL/URI** and record exact device, OS/app version, date and operator. Never write private invitation tokens or account identifiers.
4. Independently **read back** from the physical card, not the software preview. Record full observed URL and compare byte-for-byte with the server's canonical URL.
5. Print the corresponding QR on the PVC card. Independently scan **the physical print** with a second camera/QR reader and record observed URL, device, result and lighting/print conditions.
6. Check printing, legibility, scratch/finish, card alignment, supplier/order match, no print artifact and correct branding. A passing generated PNG alone is not print QA.
7. Test Android NFC/QR and compatible iPhone NFC/QR with actual taps. Record per-device attempts and successes. A failed URL, card state or incompatible phone must be recorded—not averaged away.
8. Require **both** current-cycle `NFC_READBACK` and `QR_SCAN` to match the exact canonical URL. On failure use REWORK and re-test; retain full audit trail.
9. Verify customer receives a private invitation **after shipment** (or approved operator sequence), signs in with the intended verified email, explicitly confirms activation, and a published profile opens.
10. Edit the owner's published profile **after** physical card encoding; re-tap/re-scan to prove the immutable URL resolves the new content.
11. Mark the card lost/disabled (using a designated test identity), verify subsequent NFC/QR scans show neutral 404 and no other card is affected. Do not re-enable terminal cards.
12. Operator signs QA and customer confirms receipt before marking test complete. Record every attempt with timestamp, card ID, device, test type, observed URL and pass/fail using [blank QA sheet](physical-qa.csv).

**Shipping is blocked until 100% of cards in the order pass recorded independent NFC and QR QA.** Physical evidence must be collected by real staff, never generated from the automated test suite.

## Small paid pilot — proposed targets (not actuals)

Suggested initial scope: **5 independent paid customers** selected with consent, documented pricing, real receipts and independently confirmed provider settlements. Pilot goals are:
- At least **4/5 (80%)** activate **and publish** their digital profile within **7 calendar days** from documented receipt/invitation.
- **More than 95%** tested actual tap/scan attempts succeed (successful attempts / total attempts × 100). Exactly 95% does **not** exceed the target. Count both successes and failures by phone/test type and record excluded invalid-device cases separately with justification.
- **100%** of delivered cards passed **physical NFC readback, printed QR scan and print inspection before dispatch**.
- **0** commercial cards issued with unverified payments, unknown domain, or missing supplier/fulfillment authorization.

Use [blank customer pilot tracker](pilot-results.csv) and record real dates, signed approvals, attempts, failures, activation/publication timestamps and support outcomes. Do not fill metrics from CI test fixtures. A failed criterion requires a documented corrective-action plan, retest and owner acceptance decision.

## Pilot stop conditions

Immediately suspend issuance for a compromised domain/certificate, unverified bank destination, suspicious token exposure, unresolved customer privacy/security incident, payment verification error, unreadable NFC batch, widespread QR-print failures, missing inventory reconciliation, unavailable restore capability, or inability to deliver/answer customers. Disable commercial issuance, preserve append-only financial/card events and notify the authorized response team. Do not reuse lost/disabled cards.

**Evidence distinction:** A pass in GitHub CI validates code and synthetic database/auth flow. This checklist requires real operators, hardware, customers and money and is **not yet completed**.
