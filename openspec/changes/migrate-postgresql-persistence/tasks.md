# Tasks

## 1. Profiles and schema

- [x] 1.1 Add PostgreSQL and compatible Flyway dependencies, configure default local H2 and explicit production profiles with environment-supplied credentials, and verify local startup and production failure on missing settings.
- [x] 1.2 Configure a bounded production Hikari pool with zero minimum idle, finite idle timeout, and no keepalive.
- [x] 1.3 Replace `schema.sql` initialization with versioned migrations for the current tables, lock row, constraints, and indexes; verify clean migration and repeat startup on H2 and PostgreSQL, including rejection of an unmanaged nonempty schema.
- [x] 1.4 Align entity mappings with migrated types and enable production Hibernate validation; verify startup succeeds for the correct schema and fails for an incompatible schema.
- [x] 1.5 Update README with profiles, JDBC environment variables, secret handling, pool and scheduled-cleanup limitations, PostgreSQL setup and rollback; verify local and production setup commands and test prerequisites.

## 2. Persistence compatibility

- [x] 2.1 Preserve UUID strings, long text, nullable unique keys, checks, indexes, and SQL updates; verify these with PostgreSQL integration tests and existing H2 schema tests.
- [x] 2.2 Normalize timestamp precision consistently and preserve UTC instants and quota calendar boundaries; test offset round trips, sub-microsecond ties, ordering, quota equality, and inclusive expiration boundaries on both databases.
- [x] 2.3 Coordinate history save/trim and cleanup with a transaction-held database lock and a consistent quota lock order; verify simultaneous writers, cleanup, atomic rollback, and the ten-record limit using independent PostgreSQL transactions.
- [x] 2.4 Verify PostgreSQL quota reservations, concurrent final-slot admission, idempotency replay and conflicts, and atomic history/finalization rollback; retain existing H2 coverage.
- [x] 2.5 Verify PostgreSQL history, completed usage, active reservations, and idempotency state across application restart, including retention and cleanup independent of quota records; document persistent abandoned reservations and audio-cache limitations.

## 3. Integration verification

- [x] 3.1 Run the existing automated suite and the documented real-PostgreSQL integration suite; resolve regressions and report results.
- [x] 3.2 Review final configuration and migrations for secrets, provider-specific dependencies, unchanged APIs and scheduling, and reconcile the unarchived quota specification's H2-only lifetime when changes are integrated.
