# Spec Delta

## MODIFIED Requirements

### Requirement: Expire old history on a schedule
The system SHALL run cleanup at least hourly while running, deleting records whose UTC generation-completion time is at least seven elapsed 24-hour days before the cleanup time. Cleanup SHALL preserve newer records and the existing ten-record policy.

#### Scenario: Cleanup at the age boundary
- **WHEN** cleanup runs at a given instant
- **THEN** it deletes records created at or before seven days before that instant and retains newer records
- **AND** deleted records no longer appear in history or resolve by UUID

#### Scenario: Cleanup failure
- **WHEN** the deletion transaction fails
- **THEN** it leaves the affected history unchanged and a subsequent scheduled run retries cleanup

### Requirement: Store complete dialogue records in memory
The system SHALL store UUID, UTC generation-completion timestamp, topic, target phrase, normalized user scenario, and ordered speaker/text lines for each saved generation. Local in-memory H2 history SHALL be discarded on shutdown; production PostgreSQL history SHALL survive restarts until removed by retention or cleanup. Synthesized WAV audio and temporary assembly files SHALL be allowed only in the managed audio cache. History SHALL have no user partitioning or authentication requirement.

#### Scenario: Save complete content
- **WHEN** a valid dialogue is saved for a normalized scenario
- **THEN** its record contains all specified fields and preserves every line and its position

#### Scenario: Restart clears history
- **GIVEN** saved records exist in local in-memory H2
- **WHEN** the application shuts down and starts again
- **THEN** history is empty and earlier record UUIDs are not found
- **AND** no dialogue-record storage files were created and orphaned audio cache files are cleaned at startup

#### Scenario: Production restart retains history
- **GIVEN** saved records exist in PostgreSQL and remain within retention
- **WHEN** the application restarts against the same database
- **THEN** the records and their UUIDs remain available
