# TAPOST-002 — Phase 1 product boundaries (historical scope)\n\n> This page records TAPOST-002's original **Phase 1 acceptance scope**, not the current limits of the full application. Digital profiles and demo NFC activation were added in TAPOST-003/004; TAPOST-005 payment, inventory and fulfillment software is implemented in [draft PR #5](https://github.com/catzdevw/TapostNFC/pull/5), pending review/merge. Real production issuance remains disabled pending external approvals. See the [current README](../../README.md).

TAPOST begins with NFC business cards purchased blank from suppliers, customized/encoded manually by TAPOST after an inquiry and confirmed order. Each card's NFC URL and printed QR code must match. Actual physical provisioning, profile publishing, payment verification, issuance and card activation are **later phases**.

## What customers can do in Phase 1

- View public product information, how-it-works steps, FAQ, draft policies and support guidance.
- Send a real quote inquiry (stored in PostgreSQL) and receive a reference number.
- Create a customer account and verify the email using a single-use link.
- Sign in to see account/verification status and sign out.
- Request and consume a password-reset link.

The dashboard does not fabricate owned cards, editable profiles or sales analytics. Order inquiries are not payments or confirmed purchases. No physical stock, shipping rate, price, production finish or contact address is implied as guaranteed.

## What administrators can do

Only separately provisioned administrators may sign in to the administrator portal to read incoming inquiries and retrieve privately stored artwork when enabled. No order modifications, payment decisions or fulfillment workflows are implemented yet.

## Publication tasks before taking payments

Business owner must approve company identity, contact address, support channel, price/quote policy, delivery regions, refunds, official privacy/terms, retention and deletion policy, permanent card domain, and support continuity terms. The policy pages explicitly say draft; no fabricated legal approval is implied.
