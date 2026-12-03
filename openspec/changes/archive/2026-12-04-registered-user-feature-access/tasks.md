# Tasks

Agent verification for this change is backend-only, with mock registered users and external providers; frontend compilation is allowed. The owner performs all UI/browser tests. This explicit instruction supersedes the default AGENTS.md browser-testing delegation for this change. UI implementation requirements remain in scope.

## 1. Persist account ownership

- [x] 1.1 Add a new Flyway migration with nullable legacy owner foreign keys, account-prefixed indexes, and account-scoped idempotency uniqueness; verify migration tests from empty and populated V2 PostgreSQL databases preserve accounts/unowned rows and allow identical keys across owners.
- [x] 1.2 Update JPA entities and repository interfaces for ownership and account-row locking; verify mapping tests and constraints reject invalid owner references, and new application writes require owners.
- [x] 1.3 Document legacy unowned data handling, fresh attributable allowance, coordinated deployment, backup, and safe rollback; verify the runbook matches migration tests and never serves owned data through an anonymous version.

## 2. Require registered sessions

- [x] 2.1 Add the persisted-account resolver and protect all learning APIs while retaining public auth/bootstrap/static routes; verify anonymous/expired/unresolved identities return JSON 401 authentication_required with no-store and no provider calls, lookup failures return 503, and supplied user IDs cannot override identity.
- [x] 2.2 Enable CSRF for authenticated generation and audio POSTs, preserving logout protection; extend AuthApiTests/AuthConfigurationTests/OidcFlowTests to verify anonymous POSTs return 401, authenticated forged POSTs return 403, valid tokens work, and disabled-auth mode remains locked.
- [x] 2.3 Update setup and authentication UAT documentation for required Google sign-in; verify backend configuration/API tests deny learning access without authentication and after registration cancellation/full-capacity rejection; leave shell display checks to the owner.

## 3. Isolate quota and generation transactions

- [x] 3.1 Pass immutable account IDs through quota admission, snapshots, attempt cleanup, release/finalization, and generation saving; verify service/controller tests preserve reservation-time periods, rollback, provider-failure release, and safe HTTP 503 behavior.
- [x] 3.2 Scope counts and idempotency lookup/updates by owner and serialize using account locks with consistent maintenance lock ordering; extend PostgreSQL quota tests for concurrent final slots, independent A/B exhaustion, same-key cross-account requests, same-account conflicts/replay, retention-independent usage, and restart persistence.
- [x] 3.3 Document per-account defaults (2/day, 10/week, Asia/Taipei), configuration, shared sessions, and recovery behavior; verify calendar-boundary tests and owner-specific HTTP 429/Retry-After snapshots match the documentation.

## 4. Protect history and audio

- [x] 4.1 Scope history insert/list/detail/trim by owner and retain ten records per account; extend history integration tests for cross-owner 404, empty own list, tied timestamps, independent retention, seven-day expiry, concurrent save/cleanup, and rollback preserving every account's previous history/audio.
- [x] 4.2 Require owner-scoped history authorization before audio cache/job access and carry owner identity into background publication; extend AudioServiceTests and endpoint tests for foreign/unowned ready and pending UUIDs, logout during preparation, direct file access, expired history, and owner access after quota exhaustion without extra usage.
- [x] 4.3 Update history/audio behavior documentation and UAT steps; verify two-account backend integration tests confirm private history/audio, ten-record retention per account, and unchanged lifetime/resource limits; leave the UI walkthrough to the owner.

## 5. Gate the UI and isolate browser state

- [x] 5.1 Share authentication and CSRF state across App, AccountControls, and AudioPlayer; render sign-in/unavailable/error shells before learning initialization and send CSRF tokens on mutations; verify the frontend build succeeds and provide the owner a manual check for no anonymous learning fetches.
- [x] 5.2 Namespace pending retries by account, discard legacy unscoped state, clear private content/playback on session changes, and ignore stale responses; verify the frontend build succeeds and document owner-run checks that account switching, expiry, foreground return, cross-tab logout, and late responses cannot expose the prior account's data; do not execute UI tests.
- [x] 5.3 Add or reuse backend test fixtures with at least two AccountService-persisted accounts, fake Google subjects, mock OIDC principals/sessions, and deterministic mocked dialogue/speech providers; verify MockMvc requests exercise real security filters, CSRF, account resolution, and PostgreSQL persistence without a production bypass or real Google credentials, and document the backend test command.
- [x] 5.4 Deliver an unchecked owner-run UI checklist covering anonymous entry/deep links, real Google login/logout, independent quotas, recovery, owner-only history/audio, late responses, cross-tab changes, playback, 320-pixel layout, keyboard focus, and themes; verify the checklist covers these cases without performing UI/browser testing, Playwright delegation, or screenshot capture.

## 6. Verify integrated behavior

- [x] 6.1 Run the full appropriate Maven/PostgreSQL integration checks and frontend build with the updated fixtures; verify authentication, quota, history, and audio regressions pass together, including retained-storage restart and unchanged ten-account registration admission.
- [x] 6.2 Deliver an updated unchecked manual Google UAT checklist and evidence from backend checks; verify it assigns all UI and real-Google testing to the owner and covers two real accounts, owner isolation, separate quotas, and registration-cap behavior while leaving owner acceptance explicitly pending until confirmed.

## Workflow follow-up

- Before archive, reconcile the completed single-user-dialogue-generation-limits delta with the new account-scoped quota capability and atomic-save requirements so later synchronization cannot restore global quotas or anonymous access.
- Archive only after the project's review and explicit manual owner-acceptance requirements are satisfied.
