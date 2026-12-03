# Tasks

## 1. Docker database workflow

- [x] 1.1 Add Compose development PostgreSQL 17 with loopback port override, named volume, and health check; verify configuration with docker compose config and start it healthy.
- [x] 1.2 Add the separate disposable test service/profile and test database settings; verify it shares no development volume and can be recreated without changing a sentinel development record.
- [x] 1.3 Document prerequisites, local connection defaults, credential initialization, port overrides, readiness, stop/start, and explicitly destructive volume reset in README; execute the documented lifecycle and verify stop/start retains data while reset removes it.

## 2. PostgreSQL-only runtime and schema

- [x] 2.1 Remove the Maven H2 dependency and H2 console/datasource settings; configure default local and local-auth PostgreSQL while keeping prod external-only; verify dependency inspection shows no H2 and local, local-auth, and prod resolve their intended settings.
- [x] 2.2 Enable local schema validation using the existing Flyway migrations without changing V1/V2; verify clean migration, repeat startup, unchanged checksums, incompatible-schema failure, and rejection of unmanaged nonempty schemas on disposable PostgreSQL.
- [x] 2.3 Add configuration coverage for unavailable PostgreSQL, invalid credentials, and missing production settings; verify startup fails without embedded fallback or production use of local defaults.
- [x] 2.4 Update README profile, authentication, schema, rollback, and persistence guidance; verify its startup commands connect to Compose PostgreSQL and accurately describe persisted reservations and quota state.

## 3. Migrate database tests and fixtures

- [x] 3.1 Introduce shared test support requiring TEST_DB_* and allocating uniquely owned PostgreSQL schemas; verify teardown removes only owned schemas, restart contexts can share their schema, and missing test settings produce actionable failures.
- [x] 3.2 Convert H2 Spring contexts in history, quota, mapping, account, auth API, cookie, and live-audio tests, plus standalone quota-schema and account-migration tests, to the shared support; verify their relevant assertions pass on PostgreSQL and remove obsolete H2 test resources.
- [x] 3.3 Rewrite HistoryLifetimeTests for durable restart behavior and consolidate duplicate migration checks; verify history UUID retrieval, usage, active reservations, accounts, and idempotency survive application restart and database-container recreation with retained storage.
- [x] 3.4 Move existing PostgreSQL suites to the isolated test settings and remove silent skips for required database coverage while retaining optional idle/live-provider opt-ins; verify migration, rollback, concurrent quota admission, ordering, retention, precision, and authentication tests execute.
- [x] 3.5 Adapt browser fixtures and README test commands to the PostgreSQL workflow; execute documented fixture startup and database suite commands against the disposable database.

## 4. History lifecycle consistency

- [x] 4.1 Review current history lifetime text and remove any shutdown-clears-history claim; verify retention notices still describe seven elapsed days and the ten-record limit, and audio-cache behavior remains independent.
- [x] 4.2 If web UI text changes, delegate testing to playwright-tester using Playwright MCP; verify history listing, retained detail after restart, and retention notices, capture screenshots, report results, and fix/retest failures until passing. If no UI changes are needed, record the inspection evidence.

## 5. Integration verification

- [x] 5.1 Run the complete normal automated suite using disposable PostgreSQL and the project build; verify required database coverage executes and no test cleanup changes development data.
- [x] 5.2 Audit runtime dependencies, active configuration, test fixtures, and README for remaining executable H2 usage or transient-local promises; verify none remain and report lifecycle, failure-path, and isolation results.

## Workflow follow-up

- When integrating specs, reconcile the completed migration change's transient-local requirement and quota change's local-reset requirement with this change's persistent-local contract, preserving unrelated production requirements.
- Archive after implementation and review, and verify the resulting baseline has no contradictory local H2 lifetime requirements.
