# Spec Delta

## Purpose

Provide profile-specific database storage and safe schema evolution for local and production operation.

## ADDED Requirements

### Requirement: Configure production database externally
The production profile SHALL use standard PostgreSQL with connection URL, username, and password supplied by `DB_URL`, `DB_USERNAME`, and `DB_PASSWORD`. Credentials SHALL NOT be committed. Missing or invalid connection settings SHALL prevent successful startup.

#### Scenario: Production startup
- **WHEN** production starts with valid database settings
- **THEN** it connects to the configured PostgreSQL database

#### Scenario: Missing configuration
- **WHEN** a required production connection setting is missing or invalid
- **THEN** startup fails without falling back to H2

### Requirement: Keep local storage transient
The local profile SHALL provide an in-memory H2 database suitable for local development and automated tests.

#### Scenario: Local restart
- **WHEN** the local in-memory database is stopped and restarted
- **THEN** its history and quota state start empty

### Requirement: Initialize and validate database schema
The system SHALL apply ordered, versioned schema migrations before validating production entity mappings, and SHALL fail startup if migration or validation fails. Production SHALL NOT automatically create or modify the schema through ORM schema generation.

#### Scenario: Fresh or existing database
- **WHEN** the application starts against an empty or previously migrated database
- **THEN** pending migrations are applied once and schema validation succeeds

#### Scenario: Invalid schema
- **WHEN** migrations fail or the resulting schema is incompatible with the mappings
- **THEN** application startup fails

### Requirement: Release idle production connections
The production connection pool SHALL allow idle connections to fall to zero and SHALL avoid periodic connection activity that prevents an idle serverless PostgreSQL database from scaling to zero.

#### Scenario: Idle application
- **WHEN** the application has no database work beyond the configured idle timeout
- **THEN** the pool releases idle connections and does not keep them alive

### Requirement: Preserve durable quota state
Production SHALL retain generation usage, active reservations, and idempotency records across application restarts independently of history eviction. Existing quota admission, replay, and transactional behavior SHALL remain intact.

#### Scenario: Restart after a completed generation
- **WHEN** production restarts after a successful generation
- **THEN** its usage still counts in the applicable periods and its idempotency key can replay the stored result

#### Scenario: History expires
- **WHEN** a retained dialogue is deleted or evicted
- **THEN** its usage and idempotency record remain available under existing rules
