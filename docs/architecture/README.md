# TAPOST modular monolith

A single Spring Boot service rooted at `ph.tapost`, organized into separate `accounts`, `profiles`, `cards`, `inventory`, `orders`, `media`, `audit` and `common` packages. Future features use Controller → Service → Repository layering, DTOs and backend-enforced ownership rules. React uses public, customer and admin route namespaces. Route placeholders are not authentication.

PostgreSQL schemas are owned by Flyway; `ddl-auto=validate` avoids production schema mutations on startup.

The NFC public route `/t/{publicToken}` must be permanent for the physical card's lifetime and resolve to a mutable profile link. Public tokens must be unpredictable (>=96 cryptographic random bits), while activation tokens are **separate, private, expiring, single-use credentials**. Scanning an NFC tag never proves account ownership. Resolve domain ownership and URL continuity before shipping physical cards.
