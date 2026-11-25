# Design

## Context

`schema.sql` creates three tables, a singleton quota lock row, and ordering and quota indexes. IDs are application-generated UUID strings. History JSON and snapshots use TEXT; timestamps are offset-aware, currently declared with H2's nanosecond precision. Quota uses `SELECT ... FOR UPDATE` and conditional native updates. History save/trim and cleanup rely on a JVM-local lock, while save and quota finalization share a transaction. The current H2 database and quota state vanish on shutdown. The existing history specification assumes that lifetime, and the completed, unarchived quota delta makes the same assumption.

## Goals / Non-Goals

**Goals:** Preserve the existing observable retention, ordering, quota, retry, and transaction semantics on both databases; use the production database across process restarts; verify actual PostgreSQL behavior.

**Non-Goals:** Data transfer from volatile H2, cloud deployment, audio storage, new scheduling, frontend or API changes, and provider-specific dependencies. This design does not promise multi-instance audio-cache coordination.

## Decisions

1. Use `local` as the default profile with in-memory H2 and a `prod` profile requiring `DB_URL` (JDBC URL), `DB_USERNAME`, and `DB_PASSWORD`. Do not define production credential defaults or fall back to H2. Add the standard PostgreSQL driver and Flyway modules compatible with the project's Spring Boot version. This keeps local setup simple and makes production selection explicit; a single environment-sensitive configuration would be easier to misconfigure.
2. Use Flyway as the sole schema initializer for both profiles. Establish a versioned initial migration for the three existing tables, lock row, constraints and indexes; use compatible SQL or vendor-specific migration locations where necessary. Disable competing `schema.sql` initialization and use Hibernate `validate` in production, with mappings explicitly matching actual TEXT and timestamp types. Existing deployments are in-memory, so target a fresh PostgreSQL database; do not silently baseline an unknown nonempty schema. Later changes use new migrations, never edit applied ones.
3. Keep string UUIDs, nullable unique idempotency keys, state checks, singleton lock row, and indexes. PostgreSQL supports `FOR UPDATE` and conditional updates; test them rather than assume ORM defaults match. Use time-zone-aware timestamps with PostgreSQL-supported microsecond precision and normalize persistence timestamps consistently on both databases. Explicitly test equal-time UUID ordering, boundary cleanup and quota period equality, including sub-microsecond inputs; avoid relying on original nanoseconds surviving a round trip. Preserve UTC instant semantics and calendar timezone calculations.
4. Serialize history insert/trim and expiration across application instances with a database row lock held until transaction commit, using a consistent lock acquisition order with quota finalization to avoid deadlocks. Keep existing JVM coordination for local audio lifecycle; provider calls remain outside locks. This supports the existing atomic ten-record contract, which a JVM-only lock cannot guarantee with a shared database. Avoid introducing cross-instance audio guarantees.
5. Set production Hikari minimum idle to zero, a finite idle timeout, a small bounded maximum pool, and keepalive disabled. Configure connection timeout and lifetime deliberately, avoiding probes or startup settings that retain idle connections; validate behavior with the actual pool. Scheduled cleanup still opens a connection at its existing cadence and may wake a serverless database; scale-to-zero is possible between work, not guaranteed continuously. A zero-sized pool permanently would prevent requests.
6. Run dedicated integration tests against real PostgreSQL (for example Testcontainers), in addition to existing H2 tests. Exercise clean migration and restart, validation failures, long text, constraints, timestamp precision, quota concurrency and idempotency, atomic history retention and rollback, cleanup, and connection idle behavior where practical. Document Docker or equivalent prerequisites and a reproducible command; do not silently substitute H2.

## Risks / Trade-offs

- Persistent `reserved` rows survive crashes, whereas H2 restart used to erase them → document this behavior and test it; no timeout or recovery policy is introduced because it changes quota semantics.
- PostgreSQL timestamps have lower precision than H2's current schema → normalize and test tie-breaking and inclusive expiration boundaries.
- Persistent text outlives process shutdown and existing UI still mentions shutdown → document this known frontend wording mismatch; changing frontend behavior is out of scope.
- Idle cleanup and external connection poolers can wake or retain database sessions → document the limits and verify deployment-specific settings separately.
- Shared database locking can affect latency or deadlock with quota locks → enforce and test a consistent acquisition order with concurrent operations.
- Existing local audio cache is process-scoped → retained text can outlive audio and remains subject to existing retry behavior.

## Migration Plan

Provision an empty standard PostgreSQL database, set the production profile and external credentials, then start the application so Flyway migrates before validation. There is no durable H2 data to import. Back up any pre-existing database and resolve its schema explicitly rather than baselining automatically. Roll back the application to the previous local H2 configuration if necessary; retain the PostgreSQL database and backups because the previous version cannot use it. Do not assume reverse migrations or transfer of new production data back to H2.
