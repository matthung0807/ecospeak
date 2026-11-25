# Proposal

## Why

The current in-memory H2 database loses dialogue history and quota state when the application stops and cannot provide durable storage for a future cloud deployment. PostgreSQL provides a standard persistent database while retaining the lightweight local workflow.

## What Changes

- **BREAKING**: Production history, quota usage, reservations, and idempotency records survive application restarts; local in-memory H2 remains volatile.
- Separate local and production database profiles, with production connection settings supplied by environment variables and a low-idle HikariCP pool.
- Replace schema initialization with versioned Flyway migrations and validate production mappings with Hibernate.
- Resolve PostgreSQL schema, timestamp precision, SQL, locking, and persistence compatibility while preserving existing retention, cleanup, quota, and API behavior.
- Add real PostgreSQL integration coverage and document setup, configuration, and operational limitations.
- Exclude deployment infrastructure, audio storage and scheduling changes, API changes, and frontend changes.

## Capabilities

### New Capabilities

- `database-persistence`: Profile-specific database configuration, versioned schema management, and durable production persistence.

### Modified Capabilities

- `dialogue-history`: History persists across production restarts while retaining local volatility, retention, and cleanup behavior.

## Impact

Database dependencies, Spring configuration, schema initialization, JPA mappings and persistence tests are affected. Production requires a standard PostgreSQL database and credentials supplied outside the repository. REST interfaces and frontend behavior remain unchanged. The completed but unarchived quota change specifies H2-lifetime state; its eventual integration must reconcile that requirement with durable production state.
