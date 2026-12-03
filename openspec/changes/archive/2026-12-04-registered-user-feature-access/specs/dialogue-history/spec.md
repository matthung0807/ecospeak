# Spec Delta

## MODIFIED Requirements

### Requirement: Retain the newest ten records atomically
The system SHALL retain at most ten committed records per account. Each save SHALL atomically insert the record and remove records outside that owner's newest ten. Ordering SHALL use creation time descending, followed by canonical UUID string descending for equal timestamps. Reads and retention SHALL use the same ordering. Concurrent saves SHALL preserve this per-account limit and rollback SHALL preserve previous history.

#### Scenario: Eleventh record evicts oldest
- **GIVEN** ten saved records exist for one account
- **WHEN** another record is successfully saved for that account
- **THEN** exactly that account's newest ten records remain and other accounts' records are unaffected and the removed UUID is no longer retrievable

#### Scenario: Concurrent saves and tied timestamps
- **WHEN** concurrent saves for one account produce more than ten records, including equal timestamps
- **THEN** that account's committed history contains the newest ten under the defined timestamp and UUID ordering
- **AND** repeated reads return the same order and no read observes an intermediate eleventh record

#### Scenario: Save transaction fails
- **WHEN** insertion or retention cleanup fails
- **THEN** both operations are rolled back and the previous records remain unchanged

#### Scenario: Duplicate topics
- **WHEN** two successful saves have identical topics
- **THEN** they have distinct UUIDs and can each be retrieved while retained

### Requirement: Retrieve saved history without generation
The system SHALL expose `GET /api/dialogs/history` returning HTTP 200 with an array of the authenticated account's retained summaries containing `id`, `createdTime`, and `topic` in newest-first order. `GET /api/dialogs/history/{id}` SHALL return HTTP 200 with the owning account's saved metadata, scenario, target phrase, and ordered dialogue. Unknown or other-account UUIDs SHALL return 404 and malformed UUIDs SHALL return 400. Read failures SHALL return non-success status. Reads SHALL NOT invoke AI generation.

#### Scenario: Empty and populated list
- **WHEN** an authenticated account requests history
- **THEN** an account with no history receives `[]` and other accounts' records are excluded; populated account history returns at most ten ordered summaries

#### Scenario: Retrieve by UUID
- **WHEN** an account requests its own retained UUID
- **THEN** its original content is returned without generating another conversation

#### Scenario: Missing or malformed record
- **WHEN** a detail request uses an unknown or other-account UUID, or a malformed UUID
- **THEN** it returns 404 or 400 respectively without an AI request

#### Scenario: Database read fails
- **WHEN** a history read cannot complete because storage is unavailable
- **THEN** a non-success response is returned rather than an empty successful history

### Requirement: Store complete dialogue records in PostgreSQL
The system SHALL store owner internal account ID, UUID, UTC completion time, topic, target phrase, normalized scenario, and ordered speaker/text lines in PostgreSQL. History SHALL survive application and container restarts with retained storage, subject to retention rules. History reads SHALL require an authenticated owning account. WAV audio and temporary assembly files SHALL remain restricted to the managed audio cache.

#### Scenario: Save complete content
- **WHEN** a valid dialogue is saved for a normalized scenario
- **THEN** its record contains all specified fields and preserves every line and its position

#### Scenario: Restart preserves history
- **GIVEN** saved records exist
- **WHEN** the application shuts down and starts again
- **THEN** retained history and its UUIDs remain retrievable exclusively by their owning accounts
- **AND** audio-cache startup cleanup continues under its existing rules independently of database persistence

## ADDED Requirements

### Requirement: Keep legacy unowned history inaccessible
Previously saved history without a known owner SHALL remain unassigned and inaccessible through account-facing lists, detail, or audio endpoints. It SHALL NOT count toward any account's ten-record limit. Migration SHALL preserve accounts and existing unowned rows without assigning them to the first person who signs in; normal age cleanup SHALL continue.

#### Scenario: Existing shared database
- **WHEN** a registered user signs in after migration
- **THEN** no legacy unowned dialogue appears in their history or resolves by its UUID and their retention capacity is independent of legacy rows
