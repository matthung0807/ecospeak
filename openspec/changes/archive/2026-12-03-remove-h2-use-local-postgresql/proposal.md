# Proposal

## Why

Local H2 differs from the PostgreSQL database already used by production and local authentication, and loses history and quota state at shutdown. Using Docker PostgreSQL locally removes that split and exercises the same database behavior during development and testing.

## What Changes

- **BREAKING**: Remove the H2 dependency, local datasource and console settings, H2-only schema assumptions, and H2 test configurations.
- Provide Docker Compose PostgreSQL with persistent storage, a health check, and documented startup, shutdown, and explicit reset commands.
- Use PostgreSQL for the default local profile and local-auth; preserve externally configured production connections.
- Retain the existing versioned Flyway migrations and validate local entity mappings. Remove only H2-specific initialization, without deleting the PostgreSQL schema or rewriting applied migrations.
- Move database-backed tests to isolated PostgreSQL schemas in a disposable Docker test database.
- **BREAKING**: Local history, quota reservations, usage, and idempotency records survive application and container restarts until retention rules or an explicit database reset remove them.
- Update setup documentation and any stale shutdown-related history copy.

## Capabilities

### New Capabilities

- `local-database`: Reproducible Docker PostgreSQL development storage, persistent lifecycle, startup failure behavior, and isolated database testing.

### Modified Capabilities

- `dialogue-history`: Replace the in-memory/shutdown contract with PostgreSQL persistence and align retention notices and missing-record behavior.

## Impact

Affects Maven dependencies, Spring profiles, database-backed tests and fixtures, local Docker configuration, README, and potentially history UI text. REST contracts, authentication policy, quota limits, and audio-cache lifecycle remain unchanged.

The completed, unarchived `migrate-postgresql-persistence` change introduces `database-persistence` with a transient-local requirement, and `single-user-dialogue-generation-limits` still specifies local H2 resets. This proposal intentionally supersedes those local assumptions; reconcile them when integrating specs rather than silently preserving contradictory contracts. Neither capability currently exists in the baseline inventory, so this proposal does not target them as baseline modifications.
