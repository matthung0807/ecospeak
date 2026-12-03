# Spec Delta

## MODIFIED Requirements

### Requirement: Save valid generation with additive status metadata
Each valid new generation SHALL save its authenticated owner's internal ID, normalized scenario, and generation-completion time and finalize that owner's reserved usage in one transaction before responding. HTTP 200 SHALL preserve top-level `topic`, `targetPhrase`, and `dialogue`, adding `historySaved: true` and the saved `historyId`. Serialization, database, retention, or commit failures SHALL return non-success without newly generated content and release the reservation. Generation failures SHALL NOT create records or committed usage.

#### Scenario: Generation and save succeed
- **WHEN** a valid dialogue and its owner's usage commit atomically
- **THEN** HTTP 200 contains the dialogue fields, `historySaved: true`, and its `historyId`, and only its owner can retrieve the saved record

#### Scenario: Saving fails after generation
- **WHEN** generation succeeds but serialization, saving, retention, or commit fails
- **THEN** a non-success response is returned without newly generated content and the reservation is released
- **AND** previous history and audio remain unchanged for all accounts

#### Scenario: Generation fails
- **WHEN** the provider request fails or has no parsed output
- **THEN** generation failure propagates without a history save or committed usage and the reservation is released

#### Scenario: Finalizing usage fails
- **WHEN** insertion succeeds within the transaction but account usage finalization fails
- **THEN** the entire transaction rolls back and the reservation is released

#### Scenario: Session changes during generation
- **WHEN** a request admitted for A completes after its browser signs out or signs in as B
- **THEN** any successful commit remains owned and charged exclusively to A
- **AND** the browser SHALL NOT display A's late result in B's session
