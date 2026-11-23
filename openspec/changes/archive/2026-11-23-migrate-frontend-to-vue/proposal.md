# Proposal

## Why

EcoSpeak's existing interface spreads state and presentation across static HTML and JavaScript. A Vue frontend can make the existing practice experience easier to maintain while giving the application a cohesive light blue and light green identity.

## What Changes

- Rebuild the practice, history, and saved-dialogue interfaces with Vue, preserving their existing behavior, API contracts, and public URLs.
- Apply a consistent light blue and light green theme across the application, with readable text, visible controls, and accessible interaction states.
- Add a reproducible frontend build and integrate its output with Spring Boot's static serving and application packaging.
- Preserve generation, quota and recovery, history, and audio playback flows; no new learning features or backend API changes are proposed.

## Capabilities

### New Capabilities

- `application-theme`: Consistent light blue and light green presentation and accessible controls across EcoSpeak pages.

### Modified Capabilities

None. Existing functional requirements remain in force.

## Impact

The static frontend, build configuration, development documentation, and browser verification will change. Vue and frontend build dependencies will be introduced; the Spring Boot API and existing URL and query-parameter contracts remain unchanged. Existing baseline specifications and the completed, unarchived quota change must both inform acceptance; the older practice specification and README include save-failure behavior superseded by the quota change's implementation.
