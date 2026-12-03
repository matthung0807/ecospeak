# Spec Delta

## MODIFIED Requirements

### Requirement: Maintain browser login state
The system SHALL maintain an authenticated browser session across page navigation and refresh until sign-out, session expiration, or application restart. Session establishment SHALL require successful account persistence. Session cookies SHALL be HttpOnly and SameSite protected, and Secure under HTTPS. Provider tokens SHALL NOT be exposed to frontend code or browser storage.

#### Scenario: Navigate and refresh
- **WHEN** an authenticated user navigates between practice, history, and saved-dialogue pages or refreshes
- **THEN** the current account remains displayed while its session is valid

#### Scenario: Persistence failure or session expiration
- **WHEN** account persistence fails during login or the browser session expires
- **THEN** the browser is unauthenticated, learning features are locked, and protected API requests return HTTP 401

### Requirement: Handle authentication failures gracefully
Cancelled or failed sign-in SHALL leave an initially unauthenticated user unauthenticated and create no account. The UI SHALL offer understandable feedback and another sign-in attempt without exposing sensitive errors. Abandoning Google without a callback SHALL not break EcoSpeak.

#### Scenario: Google cancellation callback
- **WHEN** Google returns a cancellation or authorization error
- **THEN** EcoSpeak displays safe feedback, offers sign-in again, and keeps learning features locked

#### Scenario: Abandon provider page
- **WHEN** the user leaves the provider without completing sign-in and returns to EcoSpeak
- **THEN** no account was created and the sign-in shell remains available and learning features stay locked

### Requirement: Preserve existing product behavior
Existing learning features SHALL require an authenticated persisted EcoSpeak account. History, audio access, quotas, and idempotency SHALL be scoped to its internal account ID. Existing successful endpoint payloads SHALL remain compatible; anonymous access SHALL be rejected.

#### Scenario: Anonymous and authenticated regression
- **WHEN** users generate dialogues, browse history, view saved dialogues, and prepare/play audio before and after login or logout
- **THEN** learning functionality is available only while signed in, with independent account quotas and owner-only history/audio; logout restores the locked sign-in shell

### Requirement: Configure authentication without committed secrets
OAuth credentials SHALL be supplied outside version-controlled source. Documentation SHALL explain Google OAuth setup, authorized redirect URIs, local startup, durable storage, and safe verification. Development without credentials SHALL remain runnable as a locked shell with a clear authentication-unavailable indication; enabling authentication with incomplete or volatile configuration SHALL fail clearly.

#### Scenario: Configure local sign-in
- **WHEN** the owner follows documented credential, redirect, database, and startup instructions
- **THEN** local Google sign-in uses persistent accounts without placing secrets in source control

#### Scenario: Credentials absent
- **WHEN** the standard development configuration has no OAuth credentials
- **THEN** the UI identifies Google sign-in as unavailable and protected learning APIs remain inaccessible

### Requirement: Explain registration capacity rejection
When registration capacity is exhausted, the UI SHALL display “Registration is full. EcoSpeak supports a maximum of 10 registered users. Existing users can still sign in.” The browser SHALL remain unauthenticated and offer Google sign-in for existing users. Learning features SHALL remain locked for unauthenticated users and sensitive provider or database errors SHALL NOT be exposed.

#### Scenario: Registration-full callback
- **WHEN** an initially anonymous user returns from Google and registration is rejected at capacity
- **THEN** the registration-full message and Google sign-in option are displayed and learning features remain locked

#### Scenario: Other sign-in failure
- **WHEN** Google sign-in fails for a reason other than exhausted registration capacity
- **THEN** the existing safe generic failure feedback is displayed instead of the registration-full message

## ADDED Requirements

### Requirement: Authorize learning requests using a persisted account
All learning APIs SHALL require a valid session resolving to a persisted EcoSpeak account. Missing, expired, or unresolved identities SHALL receive HTTP 401 with code authentication_required and no-store caching before learning data or provider work. Account identity SHALL come from the server session, never client-supplied user IDs. Identity-storage failures SHALL deny access with HTTP 503.

#### Scenario: Anonymous direct API access
- **WHEN** an anonymous client calls generation, quota, history list/detail, or audio preparation/status/file endpoints
- **THEN** it receives HTTP 401 without dialogue data, cached audio, provider work, or quota changes

#### Scenario: Unknown account
- **WHEN** a valid provider principal has no persisted EcoSpeak account
- **THEN** learning access is denied without creating an account through the learning request

#### Scenario: Identity lookup failure
- **WHEN** account storage cannot resolve the current identity
- **THEN** access fails with HTTP 503 without learning data or provider work

#### Scenario: Forged owner identifier
- **WHEN** A supplies B's user ID in a query, header, or request body
- **THEN** authorization and quota remain scoped to A

### Requirement: Protect authenticated feature mutations from CSRF
Session-authenticated generation and audio-preparation POST requests SHALL require valid CSRF tokens, as sign-out already does. Public static assets, authentication status, CSRF bootstrap, and Google authentication initiation/callback SHALL remain reachable without a learning session.

#### Scenario: Forged mutation
- **WHEN** an authenticated client posts generation or audio preparation without a valid CSRF token
- **THEN** HTTP 403 is returned without provider work or quota changes

#### Scenario: Anonymous bootstrap
- **WHEN** an unauthenticated browser opens a learning page
- **THEN** it can load the sign-in shell and authentication bootstrap without receiving learning data
