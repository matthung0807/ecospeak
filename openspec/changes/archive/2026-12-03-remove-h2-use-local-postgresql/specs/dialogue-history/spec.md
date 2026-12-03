# Spec Delta

## MODIFIED Requirements

### Requirement: Expire old history on a schedule
The system SHALL run cleanup at least hourly while running, deleting records whose UTC generation-completion time is at least seven elapsed 24-hour days before the cleanup time. Cleanup SHALL preserve newer records and the existing ten-record retention policy.

#### Scenario: Cleanup at the age boundary
- **WHEN** cleanup runs at a given instant
- **THEN** it deletes records created at or before seven days before that instant and retains newer records
- **AND** deleted records no longer appear in history or resolve by UUID

#### Scenario: Cleanup failure
- **WHEN** the deletion transaction fails
- **THEN** it leaves the affected history unchanged and a subsequent scheduled run retries cleanup

### Requirement: Explain remaining history lifetime
The history page SHALL show a remaining-time notice for each listed dialogue based on its creation instant plus seven elapsed days. It SHALL state that the ten-record limit can remove dialogues earlier. Remaining whole days SHALL round up; under one day SHALL read `Less than 1 day remaining`, and an elapsed deadline SHALL read `Due for deletion`.

#### Scenario: Display remaining time
- **WHEN** a listed record has more than one day remaining
- **THEN** its notice displays the rounded-up number of days remaining

#### Scenario: Deadline is near or passed
- **WHEN** a listed record has less than one day remaining or its deadline has passed before the next cleanup
- **THEN** the page displays the corresponding less-than-one-day or due-for-deletion notice

#### Scenario: History page stays open
- **WHEN** time passes while history is displayed
- **THEN** the notices refresh at least once per minute without requiring a page reload

### Requirement: Read saved dialogue content
`dialogue.html` SHALL retrieve its UUID from the `id` query parameter and show the saved topic, target phrase, and ordered speaker/text lines as text. It SHALL provide `Go back` to `history.html` and `Home` to `index.html`. It SHALL distinguish loading, missing/invalid selection, record not found, and retrieval failure without showing partial content or initiating generation. Navigation SHALL remain available in every state.

#### Scenario: Read and navigate
- **WHEN** a retained record opens
- **THEN** its topic, phrase, and dialogue lines appear in saved order with speaker labels
- **AND** `Go back` opens history and `Home` opens the index page

#### Scenario: Expired link
- **WHEN** a record has been evicted, expired, or removed by an explicit database reset
- **THEN** its page shows a record-not-found message and both navigation buttons

#### Scenario: Pending or failed detail request
- **WHEN** a detail request is pending or fails for a reason other than 404
- **THEN** the page shows a loading or retrieval-error state respectively

#### Scenario: Invalid selection or response
- **WHEN** the URL lacks a valid UUID or the response lacks complete dialogue content
- **THEN** the page shows an invalid-selection or retrieval-error state respectively without displaying partial dialogue

## REMOVED Requirements

### Requirement: Store complete dialogue records in memory
**Reason**: Local storage now uses persistent PostgreSQL instead of volatile H2.
**Migration**: Use the Docker PostgreSQL workflow and the replacement Store complete dialogue records in PostgreSQL requirement; no volatile H2 data is imported.

## ADDED Requirements

### Requirement: Store complete dialogue records in PostgreSQL
The system SHALL store UUID, UTC completion time, topic, target phrase, normalized scenario, and ordered speaker/text lines in PostgreSQL. History SHALL survive application and container restarts with retained storage, subject to retention rules. It SHALL remain unpartitioned with no history authentication requirement. WAV audio and temporary assembly files SHALL remain restricted to the managed audio cache.

#### Scenario: Save complete content
- **WHEN** a valid dialogue is saved for a normalized scenario
- **THEN** its record contains all specified fields and preserves every line and its position

#### Scenario: Restart preserves history
- **GIVEN** saved records exist
- **WHEN** the application shuts down and starts again
- **THEN** retained history and its UUIDs remain retrievable
- **AND** audio-cache startup cleanup continues under its existing rules independently of database persistence

