# Design

## Context

See proposal.md for motivation. The default profile is local, whose datasource is H2. Prod and local-auth already use PostgreSQL with DB_URL, DB_USERNAME, and DB_PASSWORD. Common settings disable SQL script initialization, while Flyway V1 and V2 create history/quota and account tables. Numerous Spring tests override the datasource with H2; standalone migration and constraint tests also create H2 databases. Existing PostgreSQL tests use environment flags and disposable schemas. No Compose configuration currently exists.

The product proposal describes an earlier MVP without history or accounts; source code already implements both. This work follows implemented behavior rather than removing those features to match that earlier document.

Baseline history specifies volatile storage. Completed but unarchived migration and quota changes also retain local H2 language. The new local-database delta deliberately supersedes those local lifecycle assumptions; integration must reconcile them. Preserve the existing database-persistence capability for production and schema evolution when that change is archived, rather than creating a duplicate of its requirements here.

## Goals / Non-Goals

**Goals:** One database engine for runtime and persistence tests, repeatable local provisioning, durable development state, and no risk of test cleanup touching development records.

**Non-Goals:** Containerizing the application, deploying production infrastructure, transferring volatile H2 data, changing quota limits or authentication policy, rewriting applied migration history, or persisting audio in PostgreSQL.

## Decisions

1. Add a root Compose configuration using postgres:17, matching the existing README Docker example. Run only PostgreSQL; the application continues running on the host. Bind the development port to 127.0.0.1:5432 with an override for conflicts, add a pg_isready health check, and store data in a named volume. Document Compose startup with readiness waiting, ordinary shutdown, and an explicit volume reset. A raw docker run command is possible but Compose makes lifecycle and volume ownership reviewable.
2. Keep local as the default profile. Give it loopback PostgreSQL defaults matching Compose and clearly labeled development-only credentials, with DB_URL/DB_USERNAME/DB_PASSWORD overrides. Local-auth uses the same local defaults; production retains mandatory external settings and current pool behavior. Remove the H2 dependency and console property. Do not introduce Spring-managed automatic Docker startup: an explicit Compose command keeps failure behavior and prerequisites clear.
3. Keep Flyway as the sole schema initializer, preserve V1/V2 bytes and checksums, and use Hibernate validate locally as already done in prod/local-auth. Existing migrations are shared PostgreSQL-compatible SQL, not disposable H2 schema files. There is no reason to delete them; remove H2-only setup and assumptions from tests instead. Future schema changes, if needed, require new migrations.
4. Add a disposable Compose test service/profile on a separate loopback port (default 55432), using its own database and storage without the development volume. Retain the existing environment-driven approach rather than adding Testcontainers. Database-backed tests obtain connection settings through shared test support using TEST_DB_URL, TEST_DB_USERNAME, and TEST_DB_PASSWORD; each test context or standalone fixture owns a uniquely named schema and drops only that schema. Validate required settings early and keep destructive access restricted to the dedicated test database. Test-only processes may map these settings to application DB_* values. Unit tests stay independent of Docker.
5. Replace H2-backed Spring contexts, driver-manager tests, and migration checks with the shared PostgreSQL support. Rewrite HistoryLifetimeTests to verify persistence, and retain PostgreSQL rollback, concurrency, precision, constraints, account migration, and restart coverage. Restart tests reuse their owned schema across contexts before teardown. Eliminate gates that silently skip required database coverage; optional slow idle and live provider checks retain their explicit opt-in behavior. Adapt BrowserTestApplication and README fixture commands to PostgreSQL.
6. Preserve history retention and quota semantics across restarts, including surviving reserved requests; do not add reservation recovery. Align any displayed shutdown warning with persistence, without promising durable audio. If UI text changes, follow AGENTS.md by delegating browser testing to playwright-tester using Playwright MCP, capturing screenshots and fixing failures before retesting.

## Risks / Trade-offs

- Docker becomes a prerequisite for database tests and local setup → provide exact commands and actionable connection failures; pure unit tests remain usable independently.
- Persistent quotas surprise developers used to restarting → explain retained reservations, usage, and idempotency plus the explicit destructive reset.
- Tests delete developer data → separate test service/database, TEST_DB_* settings, unique owned schemas, and cleanup tests proving isolation.
- Existing volumes or port conflicts break startup → document port overrides and volume credential initialization behavior; never reset storage automatically.
- Prior OpenSpec changes restore contradictory H2 requirements during archive → reconcile their transient-local and quota reset language with this change when integrating, preserving all unrelated production requirements.

## Migration Plan

Start the Compose development database, configure overrides if needed, and start the local application; Flyway initializes a fresh database. Existing PostgreSQL volumes migrate normally without checksum changes or automatic baselining. No H2 data export is needed because the old database was volatile.

Validate startup, restart persistence, explicit reset, schema failures, and the isolated PostgreSQL test suite. Update README setup, authentication, browser fixtures, testing, lifecycle, and rollback guidance together. Rollback can use the previous application and H2 configuration while retaining the PostgreSQL volume; it does not transfer PostgreSQL records into H2. Never delete the retained volume as part of rollback.
