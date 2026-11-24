# TAPOST-006 — Backups, restoration and migration safety

**Status:** runbook, not a completed backup or recovery exercise. An operator must perform and document a real restore before pilot launch. Choose and approve RPO/RTO before provisioning live customers.

## What must be recoverable

- PostgreSQL: users, session records, authentication tokens, profiles, card IDs and immutable canonical URLs, card QA and activation history, orders, financial/audit ledgers, inventory batches/allocations and Flyway schema history.
- Private object storage: artwork, profile avatars and payment-proof objects, with object metadata and access policy. Database backups alone cannot restore stored images.
- Separate secure backups of deployment configuration, TLS renewal configuration, DNS registrar details and the secrets-manager recovery procedure. Never put cleartext secrets inside Git backups.

## PostgreSQL custom-format backup

Use a dedicated restricted backup identity and enforced TLS. The connection string/credentials must come from a secure local environment, **not shell history or PR text**.

```bash
# DB_BACKUP_URL is provided out-of-band and must use sslmode=verify-full.
: "${DB_BACKUP_URL:?Set restricted PostgreSQL backup URL securely}"
umask 077
STAMP=$(date -u +%Y%m%dT%H%M%SZ)
mkdir -p backups
pg_dump --dbname="$DB_BACKUP_URL" --format=custom --no-owner --no-acl \
  --file="backups/tapost-$STAMP.dump"
sha256sum "backups/tapost-$STAMP.dump" > "backups/tapost-$STAMP.dump.sha256"
# Encrypt before exporting off-host; use the approved organization's KMS/backup tool.
```

Check the backup process exit code, file size, checksum and backup-job alert. Schedule automated encrypted DB snapshots separately, with off-site geographic redundancy and retention approved by the owner. Restrict who can restore financial and personal records.

## **Restore drill — isolated NON-production database**

1. Provision a **new empty** PostgreSQL 17 database, separate from production, with an isolated network and test users. Ensure no ability to send live customer email.
2. Obtain the approved encrypted snapshot through the backup system; verify integrity/checksum and decrypt only in a secured temporary folder.
3. Run:
   ```bash
   : "${DB_RESTORE_TEST_URL:?Set NON-PRODUCTION restore URL}"
   sha256sum -c backups/tapost-YYYYMMDDTHHMMSSZ.dump.sha256
   pg_restore --dbname="$DB_RESTORE_TEST_URL" --no-owner --no-acl \
     --exit-on-error backups/tapost-YYYYMMDDTHHMMSSZ.dump
   ```
4. Confirm row counts, PostgreSQL constraints and `flyway_schema_history` reflect exactly the saved migration state, then start a compatible app build with outbound email/payment delivery **disabled**.
5. Verify a known **test** card token still resolves the same profile UUID/slug behavior, a suspended/lost card stays unavailable, and a protected customer/payment proof cannot be accessed anonymously. Cross-check private S3 object backups match the restored `assets`, `profile_assets` and `payment_submissions` keys.
6. Record date/time, operator, snapshot ID, RPO/RTO observed, evidence and pass/fail. Securely delete decrypted drill materials after the approved retention period.

## Recovering from a bad migration

**Never edit or remove an already applied V1–V7 Flyway file.** Flyway cannot safely roll back arbitrary schema changes automatically. For a bad additive migration: stop all application writes, take fresh snapshots, evaluate forward-fix versus restoring an isolated pre-migration snapshot, and obtain approval for any production cutover. After recovery, revalidate account login, orders, financial audit, immutable card URLs, QA data, and session invalidation.

## Sensitive data retention/deletion

Create and approve a table-by-table schedule for verified/reset/activation tokens, session entries, rate-limit and login records, customer PII, payment proofs, order and immutable audit ledgers, and abandoned private storage objects. Preserve any statutory bookkeeping or dispute records subject to applicable advice; do not hard-delete audit evidence to satisfy a generic retention request. Handle user data requests through an authenticated administrative process with verified identity, lawful retention exceptions, action records and tested object cleanup. Avoid logging raw tokens. No automated deletion job or legal retention schedule is asserted as shipped.

**External proof required:** real encrypted backup artifact, private-object backup, successful isolated restore, checksum and migration validation, monitored backup failures, owner-approved RPO/RTO and retention period.
