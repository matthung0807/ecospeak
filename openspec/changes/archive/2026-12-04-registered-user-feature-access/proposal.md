# Proposal

## Why

EcoSpeak currently exposes learning features anonymously and shares history and generation allowance across everyone. Registered users need exclusive access to learning features, private saved dialogues and audio, and independent generation allowances so another user's activity cannot consume their quota.

## What Changes

- **BREAKING**: Require an authenticated, persisted EcoSpeak account for generation, quota reads, history, and audio preparation/status/playback/download. Public pages become a sign-in shell until authentication succeeds.
- Apply the existing configurable allowance (defaults: 2 dialogues/day, 10/week, Asia/Taipei calendar) separately to each internal user ID. Scope reservations, retries, and idempotency keys to that account.
- **BREAKING**: Make history and audio private to their owner and retain the newest ten dialogues per account, preserving seven-day expiration.
- Coordinate frontend authentication, quota, pending requests, and playback so logout, session expiry, and account switching clear prior account content.
- Preserve Google-only registration and the existing ten-account registration cap. Authentication-disabled configurations must never enable anonymous learning access.
- Preserve legacy unowned rows without exposing or assigning them to any account; exclude their generation usage from new account allowances.

## Capabilities

### New Capabilities

- `dialogue-generation-quota`: Account-scoped calendar allowance, reservations, idempotency, and quota reporting. This capability consolidates the implemented quota behavior currently documented only in the completed `single-user-dialogue-generation-limits` change.

### Modified Capabilities

- `user-authentication`: Require registered sessions for learning APIs and UI; replace promises of anonymous feature access.
- `dialogue-generation`: Associate generation and atomic history/usage persistence with the current account.
- `dialogue-history`: Enforce owner-only access and per-account retention.
- `dialogue-audio`: Authorize all audio operations against the owning dialogue.
- `dialogue-practice-page`: Gate learning controls and isolate account-specific client state across session changes.

## Impact

Changes affect Spring Security filter chains, account resolution, generation/quota/history repositories and transactions, audio authorization, Flyway schema migrations, Vue account/application/audio state, backend test fixtures, tests, and setup/UAT documentation. Existing endpoint URLs and successful payload shapes remain; unauthenticated learning requests become HTTP 401. No new identity provider, paid tier, custom per-user quota plan, registration-cap change, or implementation is included in this proposal.


## Verification Responsibility

Agent verification is limited to backend unit/API/PostgreSQL tests using mock Google identities and persisted test accounts, plus a frontend compilation check. The owner performs all UI/browser and real Google sign-in testing. No Playwright delegation, browser automation, UI testing, or screenshots are required from the agent for this change. Product UI requirements remain in scope.
