# Spec Delta

## ADDED Requirements

### Requirement: Remove audio for age-expired history
Age-based deletion SHALL make associated audio inaccessible after the history deletion commits and trigger cleanup of its managed audio files. Failed file cleanup SHALL be reported safely and retried by reconciliation.

#### Scenario: Expiry during audio generation
- **WHEN** scheduled cleanup deletes a dialogue while audio generation is pending
- **THEN** the audio endpoints return 404 and the pending result is not published

#### Scenario: History deletion rolls back
- **WHEN** scheduled history deletion rolls back
- **THEN** its retained audio remains available and its files are not removed by that attempt

#### Scenario: Audio deletion fails
- **WHEN** cleanup cannot remove an expired dialogue's managed audio file
- **THEN** the file is not served and a later reconciliation retries its removal
