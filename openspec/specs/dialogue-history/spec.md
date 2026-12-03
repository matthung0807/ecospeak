# dialogue-history Specification

## Purpose

Allow the localhost user to revisit the ten newest saved practice dialogues during the current application lifetime without regenerating content.

## Requirements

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

### Requirement: Browse history topics
`history.html` SHALL load the history list and display clickable topics in returned order without pagination. Each item SHALL open `dialogue.html?id=<uuid>`. A `Go back` button SHALL navigate to `index.html`. The page SHALL distinguish loading, empty history, and retrieval failure, render topics as text, and keep navigation available in every state.

#### Scenario: Select a topic
- **WHEN** the history list loads and the user selects a topic
- **THEN** the page opens the selected record UUID even if other topics match

#### Scenario: History states and navigation
- **WHEN** the list is pending, returns empty, or fails
- **THEN** the page displays the corresponding loading, empty, or error state
- **AND** `Go back` navigates to `index.html`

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

### Requirement: Play saved dialogue audio
After valid detail content loads, `dialogue.html` SHALL show Play above dialogue lines with `AI-generated voices` and check audio status without starting preparation or playback. Ready status SHALL enable Play. Pending status SHALL show `Generating audio…` and disabled grayed-out Play. Failed or missing audio SHALL keep Play disabled and offer separate Retry audio.

#### Scenario: Ready or pending audio
- **WHEN** a retained detail page reports ready or generating audio
- **THEN** it enables Play or displays the disabled preparation state respectively
- **AND** pending preparation is polled without starting duplicate work or autoplay

#### Scenario: Missing or failed audio
- **WHEN** a retained detail page reports not_generated or failed audio
- **THEN** it offers Retry audio while keeping Play disabled
- **AND** selecting Retry audio prepares the existing UUID without regenerating dialogue text

#### Scenario: Playback controls
- **WHEN** the user selects enabled Play
- **THEN** existing audio plays with Pause, resume, and replay available without preparation requests
- **AND** leaving the page stops playback and polling

#### Scenario: Detail or audio failure
- **WHEN** detail content is unavailable or invalid
- **THEN** no active playback controls or audio preparation requests are provided
- **AND** existing navigation and detail-error behavior remain available

#### Scenario: Record expires after loading
- **WHEN** audio status or retrieval reports a missing record
- **THEN** the page disables Play, stops polling, and explains that audio is unavailable
- **AND** navigation and any already displayed dialogue text remain available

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

### Requirement: Keep legacy unowned history inaccessible
Previously saved history without a known owner SHALL remain unassigned and inaccessible through account-facing lists, detail, or audio endpoints. It SHALL NOT count toward any account's ten-record limit. Migration SHALL preserve accounts and existing unowned rows without assigning them to the first person who signs in; normal age cleanup SHALL continue.

#### Scenario: Existing shared database
- **WHEN** a registered user signs in after migration
- **THEN** no legacy unowned dialogue appears in their history or resolves by its UUID and their retention capacity is independent of legacy rows
