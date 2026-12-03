# Implementation verification

## Automated checks

- Complete `./mvnw clean package -DargLine=-Djava.io.tmpdir=/private/tmp` with
  `TEST_DB_URL=jdbc:postgresql://localhost:55434/ecospeak_test`,
  `TEST_DB_USERNAME=ecospeak_test`, `TEST_DB_PASSWORD=ecospeak-test-only` passed:
  129 tests, zero failures/errors, two optional skips (paid live audio and idle pool).
- Verified in `/private/tmp/ecospeak-postgresql-verification`, a source copy,
  because the workspace's shared `target` was overwritten with Java 25 classes
  during Java 21 verification. Frontend and packaged application built successfully.
- Required PostgreSQL coverage executed: history ordering/retention, precision,
  concurrent quota admission, rollback, authentication, account migrations,
  application restart, schema ownership, and cleanup isolation.
- Startup checks passed for unavailable PostgreSQL, invalid credentials, missing
  production settings, incompatible entity schema, and unmanaged nonempty schemas.
  Missing test settings produce actionable prerequisite errors; development database
  URLs are rejected. Required database suites have no environment skip gates.
- Maven dependency inspection and packaged JAR inspection found no H2 dependency.
  Runtime profiles, fixtures and test connection settings contain no executable H2
  datasource configuration. The negative driver-absence assertion and historical
  README rollback explanation intentionally reference the removed engine.
- V1 and V2 are byte-identical to HEAD. SHA-256:
  - V1: `f3bc8d41f59b7f90c69ac21681d108a56688f73f7ac71ccc3293435d80eae5ba`
  - V2: `1d12e9305cef393eb7201ec5c87f7620d19a1cfe08f5624cf4a9f9f82a64b66f`
- `git diff --check` passed.

## Compose and live API checks

- Development service on loopback 5432 and disposable test service on 55434 became
  healthy. Ports 55432 and 55433 belong to existing containers and were preserved.
- Recreated the tmpfs test service and ran the complete suite; the development
  sentinel record remained unchanged. Test schemas are unique and cleanup drops
  only the owner's schema. Test storage never mounts the development volume.
  After verification, removed only the verifier-created sentinel table so the
  initially empty development schema could be initialized normally by Flyway.
- Used a separate `ecospeak-lifecycle` Compose project on 55435 to execute the
  documented stop/start and explicit volume-reset lifecycle: stop/start retained
  the sentinel, and reset removed it.
- Started the packaged local application on 8082 against that lifecycle database.
  Seeded three history records, completed usage with replay snapshot, an active
  reservation, and an account. Restarted the application and force-recreated its
  database container while retaining the named volume. History/request/account
  table fingerprints were identical before and after.
- Real HTTP responses before/after restart were identical: history listing,
  retained UUID detail, daily used=1/reserved=1, successful idempotency replay,
  and pending admission returning 409. No real provider was invoked.
- Executed the documented `spring-boot:test-run` fixture command on 8081 with
  TEST_DB settings. Stub generation saved a retrievable PostgreSQL history UUID
  without paid calls.

## Browser acceptance

The owner explicitly stopped Playwright MCP testing and took over browser
acceptance. On 2026-12-03 (Asia/Taipei), the owner confirmed: "UI web test passed".
Task 4.2 is complete based on that manual acceptance, together with the earlier
delegated checks and captured screenshots. Playwright MCP testing was not resumed.

Before the stop request, the delegated Playwright tester reported passing listing,
seven-day/ten-record notices, all three remaining-time labels, UUID detail with
four ordered A/B lines, and Home/Go back navigation. It captured:

- `test-evidence/remove-h2-use-local-postgresql/history-before-restart.png`
- `test-evidence/remove-h2-use-local-postgresql/detail-before-restart.png`

Post-restart automated browser verification was not performed. The manual handoff
provided `http://localhost:8082/history.html` and the retained UUID detail at
`http://localhost:8082/dialogue.html?id=06490fe2-1fe2-43a4-b14f-8f9f547a23a4`,
with checks for retained text, navigation, seven-day/ten-record notices, and the
near-expiry/due-for-deletion labels. The owner's confirmation records overall UI
acceptance; no additional per-scenario report was supplied.

The active Vue page already had correct retention copy; the stale shutdown-clears
warning was removed from the legacy static source. Audio cache behavior is unchanged
and its automated tests passed independently of PostgreSQL persistence.

## Java runtime repair

After the owner reported a class-version error, confirmed workspace main classes
were Java 25 bytecode (69) while Java/Maven ran Java 21 (65). Set the ignored local
editor runtime and Eclipse compiler preferences to Java 21, removed old build
outputs, restored frontend dependencies, and rebuilt the workspace JAR successfully
with tests skipped (the complete test results above still apply). Both the loose
main class and packaged main class now report bytecode version 65.
