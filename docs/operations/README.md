# Operations baseline

Use `.env.example` to create a local untracked `.env`, changing local database credentials. Docker Compose binds PostgreSQL only to loopback, not a public network interface.

Start PostgreSQL first, then Spring Boot on port 8080, then Vite on port 5173; Vite proxies `/api` to Spring Boot. Never commit real credentials, private activation codes, or customer data.

Required prelaunch gates: verified permanent domain, managed secrets, PostgreSQL backup/restore exercise, object storage policy, secure same-origin session cookies, authenticated owner/admin authorization, verified fulfillment operations, physical NFC/QR test matrix and a passing CI pipeline.
