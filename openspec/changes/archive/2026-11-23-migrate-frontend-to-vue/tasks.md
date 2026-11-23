# Tasks

## 1. Build and delivery

- [x] 1.1 Add Vue 3 and Vite multi-page entries with a lockfile and verify a clean frontend build produces all three existing HTML paths.
- [x] 1.2 Integrate generated assets into Maven packaging without stale static duplicates and verify a clean packaged JAR serves `/`, `/index.html`, `/history.html`, and `/dialogue.html?id=<uuid>`.
- [x] 1.3 Document prerequisites, clean build, development proxy, and run commands; verify the documented commands work.

## 2. Practice and quota

- [x] 2.1 Implement scenario entry, response validation, safe text rendering, generation states, and retained results; review the implementation against the existing requirements.
- [x] 2.2 Implement quota loading, refresh, exhaustion, and idempotent recovery including reload; review the implementation against the completed quota change's scenarios.

## 3. History and audio

- [x] 3.1 Implement history list and saved-dialogue views with existing links, query handling, loading, empty, invalid, expired, and error states; review the implementation against the existing requirements.
- [x] 3.2 Implement shared audio controls, speed selection, preparation/status/retry behavior, and cleanup; review the implementation against the existing audio requirements.

## 4. Theme and integration

- [x] 4.1 Apply shared light blue and light green tokens and responsive styles across all pages; review the styles against the theme specification.
- [x] 4.2 Run backend tests and frontend build checks; verify the clean packaged artifact contains the expected assets.
- [x] 4.3 Prepare a manual frontend integration test checklist and run instructions for the user, covering generation, quota and recovery, history, audio, direct URLs, errors, accessibility, and the theme on narrow screens.
- [x] 4.4 User performs frontend integration and browser testing using the checklist and reports any failures; address reported issues and provide an updated build for retesting.
