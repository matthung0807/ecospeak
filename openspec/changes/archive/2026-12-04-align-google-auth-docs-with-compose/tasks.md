# Tasks

## 1. Canonical Compose authentication setup

- [x] 1.1 Replace standalone database creation and daily startup instructions in docs/google-authentication.md with the Compose postgres service and current local/local-auth defaults; verify every default URL, database name, username, password, port, health check, and persistence description matches compose.yaml and application-local*.properties. Remove the legacy setup guide entirely.
- [x] 1.2 Document clearing stale DB_URL, DB_USERNAME, and DB_PASSWORD in the launching shell, checking IDE/explicit Spring datasource overrides, and restarting EcoSpeak; verify default instructions resolve to localhost:5432 and intentional LOCAL_DB_PORT/LOCAL_DB_PASSWORD changes explain corresponding DB_URL/DB_PASSWORD settings. Explain that Compose does not update the application's environment and changing the connection does not transfer records.
- [x] 1.3 Replace SQL-access and connection-refused troubleshooting commands with service-based Compose commands, and document retained postgres-data persistence; verify no current setup step creates, starts, or depends on ecospeak-local-auth or localhost:55433 and no instructions remove containers/volumes or reset data.

## 2. Align related documentation and verification

- [x] 2.1 Align README.md and current automated verification commands in the authentication documents with the separate postgres-test service, dedicated ecospeak_test database, and TEST_DB_URL/TEST_DB_USERNAME/TEST_DB_PASSWORD; verify examples use either Compose's default test port 55432 or an explicit TEST_DB_PORT=55434 paired with the same TEST_DB_URL port, without using the owner database for destructive tests.
- [x] 2.2 Update reusable UAT prerequisites and SQL commands to use Compose, clearly separating dated historical environment details from current instructions; verify original owner acceptance evidence and the registration-cap acceptance-pending status remain unchanged, and no historical result is presented as new validation.
- [x] 2.3 Review the final documentation diff, links, shell snippets, and all remaining 55433/ecospeak-local-auth references in README.md and docs; verify remaining references are confined to explicitly identified historical evidence, every actionable command agrees with current configuration, and git diff --check and strict OpenSpec change validation pass. Record the documentation checks without starting databases, changing data, running application regression tests, or performing frontend UI tests.

## Verification record — 2026-12-04

- Reviewed documentation commands against compose.yaml, application-local.properties,
  application-local-auth.properties, and the TestDatabase prerequisite validation.
- All 16 shell blocks in the three edited documents passed `zsh -n` syntax checks;
  local Markdown links and heading anchors resolved.
- The only remaining legacy container/port reference in README.md and docs is
  explicitly dated historical UAT evidence. Acceptance records were preserved.
- `git diff --check` and `openspec validate align-google-auth-docs-with-compose --strict`
  passed. No databases were started or modified, and no application or UI tests ran.
- A separate design document remains deliberately omitted for this documentation-only
  change, as decided during proposal. No delta specs are required (`skip_specs: true`).
