# TAPOST pilot release authorization — BLANK approval form

**NO APPROVALS ARE RECORDED IN THIS TEMPLATE.** Do not set `TAPOST_COMMERCE_ENABLED`, `TAPOST_DOMAIN_APPROVED`, `TAPOST_OPERATIONS_APPROVED`, or `TAPOST_VERIFIED_CARD_ORIGIN` to release values solely because software CI is green.

## Checklist (business owner must attach dated evidence)

- [ ] TAPOST-owned permanent domain validated with registrar/WHOIS/account proof; named renewal and DNS continuity owners
- [ ] Real CA-issued HTTPS certificate and expiry alert tested; same-origin gateway `/api/*`, `/t/*`, `/p/*` verified on the actual domain
- [ ] Production infrastructure tested (managed PostgreSQL, HTTPS SMTP sender, S3 private bucket, CSRF/session, rate limits, backups and restore)
- [ ] Administrator(s) provisioned securely and their permissions tested on the production environment
- [ ] Payment provider beneficiary and account number confirmed independently out-of-band with business owner
- [ ] Pricing and quotations approved in PHP, including shipping, adjustment and refund policy
- [ ] Business identity, support contact, escalation path and working hours published and tested
- [ ] Privacy notice, terms, returns/shipping policy, records retention and breach response approved by authorized counsel/operator
- [ ] Domain, TLS, deployment and secrets renewal owners assigned; monitoring and alert escalations tested
- [ ] Initial supplier stock physically received and reconciled against registered batches
- [ ] NFC Tools programming + independent Android/iPhone NFC readback and **physical printed QR scanning** tested on actual NTAG213 cards
- [ ] 100% QA evidence recorded for every physical card intended for shipment
- [ ] One controlled, paid end-to-end test with real bank settlement and acknowledged courier delivery documented
- [ ] Production data backup and isolated restore drill **performed**, with evidence and RPO/RTO sign-off
- [ ] Historical GitGuardian incident 37217747 formally reviewed and closed/deferred by a responsible owner with written rationale
- [ ] All TAPOST CI/security checks green on the approved release commit
- [ ] Separate explicit business-owner authorization to enable commercial cards (not implied by this checklist)

## Signed approval

Business owner: ____________________  Signature: __________  Date: __________

Technical lead: _____________________  Signature: __________  Date: __________

Operations / QA lead: _______________  Signature: __________  Date: __________

Approved canonical HTTPS origin: ______________________________

Approved release Git SHA: _____________________________________

Evidence repository/location (restricted access): _______________

Approval expiry / next review date: ____________________________

If any field is blank, **no commercial release is authorized**. All code-level toggles must remain off.
