# user-authentication Specification

## Purpose

Provide Google-only registration and browser authentication with durable EcoSpeak identities while keeping existing learning features available to everyone.

## Requirements

### Requirement: Register using a validated Google identity
The system SHALL support Google OAuth 2.0 / OpenID Connect as its only registration and authentication provider. Only a successfully validated Google authentication SHALL create an account, subject to available registration capacity; no separate registration form or password SHALL be required.

#### Scenario: First successful sign-in
- **WHEN** an unregistered Google account completes valid authentication and fewer than 10 accounts exist
- **THEN** exactly one EcoSpeak account is persisted and the browser is signed in

#### Scenario: Invalid authentication
- **WHEN** identity validation, authorization state validation, or token exchange fails
- **THEN** no account is created and no authenticated session is established

### Requirement: Identify accounts by Google subject
Each account SHALL have a unique internal user ID and a unique Google Subject ID (`sub`). Email SHALL NOT be used as the identity key. Repeated or concurrent sign-ins with the same subject SHALL reuse one account and its unchanged internal ID.

#### Scenario: Returning account with changed email
- **WHEN** an existing subject signs in with a different email
- **THEN** the same internal ID is reused, the email is refreshed, and no duplicate is created

#### Scenario: Different subjects
- **WHEN** two different Google subjects sign in, even with matching email values
- **THEN** their EcoSpeak accounts have distinct internal IDs

#### Scenario: Concurrent registration
- **WHEN** two valid first sign-ins for the same subject complete concurrently
- **THEN** both resolve to one persisted account without duplicate rows

### Requirement: Retain user account information
The system SHALL persist internal ID, Google subject, email, display name, optional picture URL, created-at time, and last-login-at time. Creation time SHALL remain unchanged on subsequent sign-ins; last-login time and provider profile information SHALL reflect successful sign-ins. Accounts SHALL survive application restarts in every configuration supporting Google sign-in.

#### Scenario: Update returning user
- **WHEN** an existing account successfully signs in again
- **THEN** its creation time and IDs remain unchanged and its last-login time and available profile information are updated

#### Scenario: Restart application
- **WHEN** the application restarts and the same Google account signs in again
- **THEN** its previously persisted internal ID is reused with no duplicate account

### Requirement: Maintain browser login state
The system SHALL maintain an authenticated browser session across page navigation and refresh until sign-out, session expiration, or application restart. Session establishment SHALL require successful account persistence. Session cookies SHALL be HttpOnly and SameSite protected, and Secure under HTTPS. Provider tokens SHALL NOT be exposed to frontend code or browser storage.

#### Scenario: Navigate and refresh
- **WHEN** an authenticated user navigates between practice, history, and saved-dialogue pages or refreshes
- **THEN** the current account remains displayed while its session is valid

#### Scenario: Persistence failure or session expiration
- **WHEN** account persistence fails during login or the browser session expires
- **THEN** the browser is unauthenticated, learning features are locked, and protected API requests return HTTP 401

### Requirement: Sign out locally
The system SHALL provide CSRF-protected sign-out that invalidates the EcoSpeak session and removes authenticated account information. Sign-out SHALL NOT sign the user out of Google or revoke their Google account access.

#### Scenario: Sign out and refresh
- **WHEN** a signed-in user signs out and refreshes
- **THEN** account information is absent and Google sign-in is offered again
- **AND** the user's Google login remains unaffected

#### Scenario: Reject forged sign-out
- **WHEN** a sign-out POST lacks a valid CSRF token
- **THEN** the sign-out request is rejected without terminating the valid session

### Requirement: Present account controls consistently
When Google authentication is configured, unauthenticated pages SHALL offer “Sign in with Google”. Authenticated pages SHALL show the user's display name, available profile picture, and sign-out option. Controls SHALL follow the existing theme, support keyboard use, and remain usable at 320 CSS pixels. Missing or broken pictures SHALL leave a usable name-based presentation.

#### Scenario: Account controls on every page
- **WHEN** a user opens practice, history, or saved-dialogue pages
- **THEN** controls reflect the current session with readable text and visible keyboard focus

#### Scenario: Picture unavailable
- **WHEN** the account has no picture or the image fails to load
- **THEN** the name and sign-out option remain usable without a broken-image placeholder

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

### Requirement: Separate implementation verification from owner acceptance
Documentation SHALL provide manual UAT-01 through UAT-07, account uniqueness/persistence verification instructions, and an explicit owner sign-off record. Automated checks SHALL supplement manual UAT. Implementation completion SHALL NOT imply acceptance; final acceptance SHALL require explicit owner confirmation after all manual scenarios succeed.

#### Scenario: Ready for manual testing
- **WHEN** implementation and automated/browser checks are complete
- **THEN** the owner receives an unchecked manual checklist and setup/verification instructions
- **AND** acceptance remains pending until the owner confirms successful manual UAT

### Requirement: Limit registered accounts to ten
The system SHALL admit new Google subjects only while fewer than 10 persisted accounts exist in the application database. The limit SHALL be fixed at 10 without runtime configuration. Existing subjects SHALL remain able to sign in at or above capacity. Concurrent registration SHALL NOT increase the account count above 10 from a starting count at or below 10.

#### Scenario: Tenth account
- **WHEN** 9 accounts exist and a new validated Google subject signs in
- **THEN** the new account is created, the account count becomes 10, and sign-in succeeds

#### Scenario: Eleventh account rejected
- **WHEN** 10 accounts exist and a new validated Google subject signs in
- **THEN** no account is created and no authenticated session is established

#### Scenario: Returning user at capacity
- **WHEN** 10 accounts exist and an existing Google subject signs in
- **THEN** sign-in succeeds with the same internal ID and refreshed profile and last-login time, without increasing the account count

#### Scenario: Concurrent competition for final slot
- **WHEN** 9 accounts exist and different new subjects attempt registration concurrently through application instances sharing the database
- **THEN** exactly one new account is admitted and the remaining attempts are rejected without authenticated sessions

#### Scenario: Concurrent sign-in for the same final account
- **WHEN** 9 accounts exist and the same new subject completes concurrent valid sign-ins
- **THEN** all successful persistence operations resolve to one account and both sign-ins can succeed with the same internal ID

#### Scenario: Restart with full database
- **WHEN** the application restarts with 10 persisted accounts
- **THEN** new subjects remain blocked and existing subjects can sign in again

#### Scenario: Existing database above capacity
- **WHEN** a database already contains more than 10 accounts
- **THEN** all existing accounts are preserved and can sign in, and new subjects are rejected

### Requirement: Explain registration capacity rejection
When registration capacity is exhausted, the UI SHALL display “Registration is full. EcoSpeak supports a maximum of 10 registered users. Existing users can still sign in.” The browser SHALL remain unauthenticated and offer Google sign-in for existing users. Learning features SHALL remain locked for unauthenticated users and sensitive provider or database errors SHALL NOT be exposed.

#### Scenario: Registration-full callback
- **WHEN** an initially anonymous user returns from Google and registration is rejected at capacity
- **THEN** the registration-full message and Google sign-in option are displayed and learning features remain locked

#### Scenario: Other sign-in failure
- **WHEN** Google sign-in fails for a reason other than exhausted registration capacity
- **THEN** the existing safe generic failure feedback is displayed instead of the registration-full message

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
