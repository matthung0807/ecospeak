# Proposal

## Why

Google authentication instructions still direct users to a standalone PostgreSQL container on port 55433, although compose.yaml and both local profiles default to port 5432. Following those instructions leaves stale environment overrides that cause connection failures with the current Compose setup.

## What Changes

- Make the Compose `postgres` service the single documented local database setup for both `local` and `local-auth`, with default host port 5432, database/user `ecospeak`, and development password `ecospeak-local-only`.
- Remove the standalone `ecospeak-local-auth` setup, startup, volume, SQL-access, and troubleshooting instructions; do not retain a legacy setup guide.
- Use service-based commands such as `docker compose up -d --wait postgres` and `docker compose exec postgres psql -U ecospeak -d ecospeak`.
- Explain stale `DB_URL`, `DB_USERNAME`, and `DB_PASSWORD` overrides, how to clear them in the launching terminal or IDE, and restarting the application. Explain matching both sides of an intentional port/password override.
- Align current automated-test instructions with the separate Compose `postgres-test` service and required `TEST_DB_*` variables, keeping test and owner databases distinct.
- Update reusable UAT instructions while preserving dated evidence and acceptance status as historical facts, rather than treating historical container details as current setup instructions.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

None. This is a documentation-only correction to describe existing behavior. `skip_specs: true` applies; the existing local-database and user-authentication requirements remain unchanged.

## Impact

Update README.md, docs/google-authentication.md, and docs/google-authentication-uat.md as needed. compose.yaml and application profile properties are the existing source of truth and require no changes. No application/UI code changes, database migration, container/volume removal, data transfer, or runtime infrastructure changes are included. Removing obsolete documentation does not delete an existing database. Archived OpenSpec records remain historical and are not rewritten.
