# Spec Delta

## ADDED Requirements

### Requirement: Expire old history on a schedule
The system SHALL run cleanup at least hourly while running, deleting records whose UTC generation-completion time is at least seven elapsed 24-hour days before the cleanup time. Cleanup SHALL preserve newer records and the existing ten-record and shutdown policies.

#### Scenario: Cleanup at the age boundary
- **WHEN** cleanup runs at a given instant
- **THEN** it deletes records created at or before seven days before that instant and retains newer records
- **AND** deleted records no longer appear in history or resolve by UUID

#### Scenario: Cleanup failure
- **WHEN** the deletion transaction fails
- **THEN** it leaves the affected history unchanged and a subsequent scheduled run retries cleanup

### Requirement: Explain remaining history lifetime
The history page SHALL show a remaining-time notice for each listed dialogue based on its creation instant plus seven elapsed days. It SHALL state that shutdown or the ten-record limit can remove dialogues earlier. Remaining whole days SHALL round up; under one day SHALL read `Less than 1 day remaining`, and an elapsed deadline SHALL read `Due for deletion`.

#### Scenario: Display remaining time
- **WHEN** a listed record has more than one day remaining
- **THEN** its notice displays the rounded-up number of days remaining

#### Scenario: Deadline is near or passed
- **WHEN** a listed record has less than one day remaining or its deadline has passed before the next cleanup
- **THEN** the page displays the corresponding less-than-one-day or due-for-deletion notice

#### Scenario: History page stays open
- **WHEN** time passes while history is displayed
- **THEN** the notices refresh at least once per minute without requiring a page reload
