# TAPOST-003 — Customer digital profiles

TAPOST-003 is the digital destination for a future NFC card, not the physical card allocator. Each verified customer can maintain **one primary profile** and publish it on `/p/{slug}`.

## Owner workflow
1. Create an account and verify its authentication email.
2. Open **Customer dashboard → Create profile** (`/dashboard/profile`).
3. Set a unique URL slug, display name, professional title, biography, optional business information and links.
4. All contact email, phone, website and address fields start **private**. Account login email is **never copied** into contact email.
5. Add up to 20 links. Reorder, hide, edit and remove them, and explicitly save.
6. Preview the **saved** profile at `/dashboard/profile/preview` (requires customer session).
7. Publish when the name, visible title and at least one public contact action are present. Email must be verified.
8. Unpublish whenever desired. An admin-suspended profile is not available publicly and cannot be self-published until an administrator restores it to draft.

Saving a published profile changes its public content immediately. If draft/private content needs an approval workflow, that must be designed separately.

## State and identity

- **DRAFT:** private; public profile, vCard and public avatar routes return 404.
- **PUBLISHED:** public projection; only fields with visibility enabled appear.
- **SUSPENDED:** hidden from visitors; owner cannot edit/publish; administrator may restore it to **DRAFT**.

The `profiles.id` UUID never changes when `slug` changes. **TAPOST-004 must resolve /t/{publicToken} → profile UUID** (or a stable card-to-profile association), never write the mutable slug directly to shipped NFC media. Changing the slug changes the public `/p/` URL and does not preserve the previous slug as a redirect.

Owner APIs derive ownership exclusively from the authenticated Spring Security session and the `users.id` database record. There is no arbitrary owner ID accepted in requests. `version` on PATCH uses JPA optimistic locking and returns HTTP 409 for stale edits.

## Privacy

- Public DTOs have **no authentication email or account fields**.
- Contact email, phone, website and address appear only when explicitly enabled.
- Biography, business and professional title each have visibility controls.
- Hidden links are filtered from public responses, public profile UI and contact downloads.
- The preview endpoint returns the **public projection of a draft** to the authenticated owner.
- Public reads are restricted to `PUBLISHED`. Unknown, draft and suspended profiles use one neutral unavailable response.
- URL schemes are limited to absolute `http`/`https` links without embedded credentials; `javascript:`, `data:`, etc. are rejected.
- Public profile text is React-escaped; no raw HTML is rendered.
- No profile views or edits require physical NFC ownership.

## Avatar media

Profile media is stored in **profile_assets**, with a profile and owner ID. The original order-bound `assets` table is unchanged. The backend validates PNG/JPEG signatures, limits input size to **5 MB**, dimensions to 4000 pixels per side and 12 megapixels, and re-encodes to PNG without original metadata. Object keys contain a new random UUID; the bucket stays private.

The owner fetches via `GET /api/v1/me/profile/avatar`; a public avatar is only served when the profile is published through `GET /api/v1/profiles/{slug}/avatar`. Both are backend-proxied PNG bytes, not public storage URLs. Uploading/replacing/removing an avatar requires an owner session and CSRF. Database metadata changes occur in a transaction; old objects are deleted **after commit**, and new objects are removed on rollback. Failed post-commit cleanup may leave orphaned private objects; operations must reconcile orphan objects by listing the storage prefix and comparing keys with `profile_assets` before production.

The existing S3Mock container is **testing only**. Configure managed, private object storage and credentials before storing customer uploads. A business logo is not implemented in this phase.

## Public contact and vCard

`GET /api/v1/profiles/{slug}/vcard` returns a vCard 3.0 attachment using only the published projection. Text values escape backslashes, commas, semicolons and newlines. No hidden email or phone is emitted. `mailto:`, `tel:` and website actions use only publicly opted-in data. The public page works without sign-in.

## Social crawler metadata — RELEASE BLOCKER

TAPOST-006 adds a dedicated Spring Boot-rendered `GET /p/{slug}` endpoint in draft PR #6. It creates escaped Open Graph/Twitter tags, canonical URL and a no-JavaScript public profile page from the **published and visibility-filtered public projection only**. Draft/suspended/unknown profiles return a neutral `noindex` 404. Nginx must forward `/p/` to Spring Boot in production; Vite's local development frontend continues to handle the React route. CI includes crawler-style tests without JavaScript. This resolves the **software metadata implementation**, but public CDN/social previews remain an **unverified real-domain release gate** until an actual deployment and provider testing.

## API reference and tests

See [API details](../api/README.md) and [operations runbook](../operations/README.md). `scripts/smoke_profiles.py` runs alongside the existing Phase 1 E2E workflow with actual PostgreSQL, Mailpit email verification and S3-compatible storage.

TAPOST-003 originally scoped profiles only. TAPOST-004 subsequently added the NFC identity and activation subsystem; TAPOST-005 added payment and fulfillment software, now merged into `main`. See the [current README](../../README.md).
