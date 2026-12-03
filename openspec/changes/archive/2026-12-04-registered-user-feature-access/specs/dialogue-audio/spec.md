# Spec Delta

## ADDED Requirements

### Requirement: Authorize every dialogue audio operation
Audio preparation, retry, status, playback, and download SHALL require the authenticated owner of the retained dialogue. Other-account and unowned UUIDs SHALL return HTTP 404, just like absent records, before provider work or exposure of status, URLs, files, or cache metadata. Cache hits and shared pending jobs SHALL NOT bypass ownership checks. Anonymous requests SHALL return HTTP 401.

#### Scenario: Cross-account direct access
- **WHEN** B requests preparation, status, or file retrieval using A's retained UUID
- **THEN** each endpoint returns HTTP 404 without exposing audio state or invoking the provider

#### Scenario: Cached or pending audio
- **WHEN** B requests A's UUID while A's audio is ready or generating
- **THEN** the cached file and pending job remain inaccessible to B

#### Scenario: Owner access after quota exhaustion
- **WHEN** A exhausts generation allowance and requests audio for A's retained dialogue
- **THEN** existing preparation, status, playback, retry, and download behavior remains available without dialogue usage

#### Scenario: Background preparation and logout
- **WHEN** A starts audio preparation and then signs out
- **THEN** the job remains bound to A's dialogue and subsequent unauthenticated status/file requests return HTTP 401
- **AND** another account cannot read its result
