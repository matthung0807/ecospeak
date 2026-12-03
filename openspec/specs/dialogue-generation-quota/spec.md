# dialogue-generation-quota Specification

## Purpose

Give each registered EcoSpeak account an independent, durable calendar allowance for dialogue generation, including safe concurrent reservations and retries.

## Requirements

### Requirement: Apply independent account calendar quotas
The system SHALL apply configurable daily and weekly limits separately to each internal account ID, defaulting to 2 per day, 10 per week, and Asia/Taipei. Days SHALL start at local midnight and weeks on Monday at local midnight. Both allowances MUST remain for new generation. All sessions and instances for one account SHALL share its allowance; other accounts SHALL NOT consume it.

#### Scenario: Independent exhaustion
- **WHEN** user A exhausts either allowance and user B has allowance remaining
- **THEN** A's new generation is rejected before provider work and B can generate

#### Scenario: Multiple sessions and returning user
- **WHEN** the same account signs in from another browser, signs out and back in, or changes Google profile email
- **THEN** it retains its usage and reservations under its unchanged internal account ID

#### Scenario: Calendar reset
- **WHEN** local midnight starts a new day
- **THEN** daily allowance resets subject to weekly usage, and weekly allowance resets only on Monday

### Requirement: Reserve and finalize account allowance atomically
Admission SHALL reserve one daily and weekly allowance for the authenticated account before provider work. Active reservations SHALL reduce its remaining allowance. History persistence and successful usage SHALL commit atomically. Failed provider work, validation, serialization, retention, or commit SHALL release the reservation without successful usage. Completion SHALL charge periods captured at admission.

#### Scenario: Concurrent final slot
- **WHEN** concurrent requests for one account compete for its final daily or weekly allowance across application instances
- **THEN** at most one reserves the slot and invokes the provider

#### Scenario: Failed attempt
- **WHEN** generation or history/usage commit fails
- **THEN** no new committed history or successful usage remains and its reservation is released without affecting another account

#### Scenario: Completion crosses a period boundary
- **WHEN** an admitted generation completes after midnight or the start of a new week
- **THEN** usage counts against its owner's periods captured at admission

### Requirement: Scope idempotency to the account
An optional Idempotency-Key SHALL bind to the normalized scenario within one account for the database lifetime. A completed retry SHALL replay only that account's response without provider work or extra usage, including after quota exhaustion or history eviction. Missing keys SHALL identify independent requests. Failed attempts SHALL permit retry subject to allowance without overlapping the prior attempt.

#### Scenario: Identical keys across accounts
- **WHEN** A and B submit the same key, with identical or different scenarios
- **THEN** each request is evaluated independently and neither receives the other's response or conflict

#### Scenario: Pending duplicate
- **WHEN** one account repeats its pending key and scenario
- **THEN** it receives HTTP 409 with code generation_in_progress and Retry-After without duplicate provider work

#### Scenario: Conflicting scenario
- **WHEN** one account reuses its key with a different normalized scenario
- **THEN** it receives HTTP 409 with code idempotency_conflict without provider work or changed usage

#### Scenario: Completed replay after eviction
- **WHEN** an account retries its completed key and original scenario after history eviction or exhaustion
- **THEN** its original response is returned without additional usage or recreating history/audio

### Requirement: Report only the current account's quota
GET /api/dialogs/quota SHALL return the current account's daily/weekly limits, used, reserved, remaining, reset timestamps, timezone, exhaustedPeriods, and nextAvailableAt with no-store caching. Exhausted generation SHALL return HTTP 429 with code dialogue_quota_exceeded, that quota, and Retry-After rounded up in seconds. nextAvailableAt SHALL be null if both allowances remain, otherwise the latest blocking reset.

#### Scenario: Account snapshot
- **WHEN** A requests quota after B generates
- **THEN** A's counts remain unchanged and no provider request occurs

#### Scenario: Both periods exhausted
- **WHEN** both periods block generation
- **THEN** HTTP 429 identifies both periods and Retry-After reaches the later reset

#### Scenario: Quota storage unavailable
- **WHEN** quota cannot be read or reserved
- **THEN** generation returns HTTP 503 without provider work and quota reads fail without fabricated allowance

### Requirement: Persist account usage independently of history
Successful usage, reservations, account identity, and idempotency records SHALL survive restarts against retained PostgreSQL storage. Removing history SHALL NOT restore allowance. Legacy unowned usage and retry records SHALL NOT be attributed to registered accounts or be replayable through their account-scoped requests.

#### Scenario: Restart and retention
- **WHEN** history is evicted or expires and the application restarts with retained storage
- **THEN** its owner's usage and retry records remain effective

#### Scenario: Legacy data
- **WHEN** an existing global quota database is migrated
- **THEN** registered accounts start with no usage attributed from unowned rows and cannot replay their response snapshots

### Requirement: Preserve audio access after quota exhaustion
Audio preparation, retries, status, playback, and downloading for the current account's retained dialogues SHALL remain available without dialogue allowance or extra usage. Failed or unused audio SHALL NOT refund successful dialogue generation. Existing audio capacity and lifetime constraints SHALL remain effective.

#### Scenario: Owner has exhausted generation
- **WHEN** the owner requests audio operations for a retained dialogue
- **THEN** audio remains available without changing dialogue usage
