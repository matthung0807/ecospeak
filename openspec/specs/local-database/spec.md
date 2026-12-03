# local-database Specification

## Purpose

Provide a reproducible PostgreSQL development database with durable local state and safe isolation for automated database tests.

## Requirements

### Requirement: Run local PostgreSQL with Docker
The project SHALL provide a documented Docker Compose workflow to start a PostgreSQL database for the default local and local-auth profiles, report readiness, stop it without data loss, and explicitly reset its storage. The database port SHALL bind only to loopback by default.

#### Scenario: Start development database
- **WHEN** a developer follows the documented setup on a machine with Docker Compose
- **THEN** PostgreSQL becomes healthy and the local application connects using the documented settings

#### Scenario: Stop and restart
- **WHEN** the developer stops and recreates the database container without deleting its persistent storage
- **THEN** previously committed database state remains available

#### Scenario: Explicit reset
- **WHEN** the developer follows the documented destructive reset procedure
- **THEN** the next startup initializes an empty database
- **AND** documentation clearly identifies the loss of local history, accounts, and quota state

### Requirement: Use PostgreSQL without embedded fallback
Local runtime and database-backed automated tests SHALL use PostgreSQL. The application SHALL NOT include an H2 driver or fall back to embedded storage. Missing required settings, unavailable PostgreSQL, or invalid credentials SHALL prevent successful startup. Production SHALL continue to require external connection settings.

#### Scenario: Database unavailable
- **WHEN** local startup cannot connect to PostgreSQL
- **THEN** startup fails without creating an embedded database

#### Scenario: Production configuration missing
- **WHEN** production starts without required database connection settings
- **THEN** startup fails without using local development defaults

### Requirement: Preserve versioned schema evolution
Local PostgreSQL SHALL apply the existing ordered migrations before validating entity mappings. Startup SHALL fail on migration or schema validation errors. Previously applied migration checksums and data SHALL be preserved; unmanaged nonempty schemas SHALL NOT be silently baselined.

#### Scenario: Fresh and repeat startup
- **WHEN** the application starts against a fresh database and subsequently restarts against that migrated database
- **THEN** each pending migration is applied once and schema validation succeeds on both startups

#### Scenario: Incompatible schema
- **WHEN** migration fails or the database schema does not match entity mappings
- **THEN** application startup fails

### Requirement: Retain local quota and account state
Local PostgreSQL SHALL retain accounts, quota usage, active reservations, and idempotency records across application and database-container restarts when storage is retained. History deletion SHALL NOT restore quota or remove idempotency records. Existing quota periods and authentication behavior SHALL remain unchanged.

#### Scenario: Restart after generation
- **WHEN** local services restart after a completed generation using retained storage
- **THEN** its usage still counts in the applicable quota periods and its idempotency key replays the saved response

#### Scenario: Restart with active reservation and account
- **WHEN** local services restart with an active reservation and a saved account
- **THEN** both records remain available under their existing rules

### Requirement: Isolate automated database tests
The documented database test workflow SHALL use disposable PostgreSQL storage isolated from developer data. The normal database-backed suite SHALL execute against PostgreSQL without silently skipping its required coverage when test database configuration is missing.

#### Scenario: Database suite runs
- **WHEN** a developer follows the documented test workflow
- **THEN** migrations, persistence, quota, authentication, and restart checks execute against PostgreSQL
- **AND** cleanup cannot remove records from the developer database

#### Scenario: Test prerequisites missing
- **WHEN** a database-backed suite is invoked without its required PostgreSQL connection
- **THEN** it fails with an actionable prerequisite error rather than passing with required checks skipped
