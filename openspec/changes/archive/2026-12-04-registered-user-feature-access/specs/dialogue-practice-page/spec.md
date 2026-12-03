# Spec Delta

## MODIFIED Requirements

### Requirement: Open the practice page
The system SHALL forward requests for `/` to `/index.html`. After confirming an authenticated registered session, the page SHALL display the EcoSpeak heading, `Practice natural English in 3 minutes.` subtitle, a labeled editable scenario input with an example such as `Ordering coffee`, and a `Generate Dialogue` button. Loading, error, and result sections SHALL initially be hidden. The page SHALL provide no target phrase input control.

#### Scenario: Initial page
- **WHEN** an authenticated registered user opens `/`
- **THEN** the practice page displays its heading, subtitle, empty scenario input, example, and generation button
- **AND** no generated dialogue, loading indicator, or error is initially visible

## ADDED Requirements

### Requirement: Gate all learning pages on authentication
Practice, history, and saved-dialogue pages SHALL resolve authentication before fetching learning data or showing learning controls. Anonymous visitors SHALL see a clear Google sign-in invitation; disabled authentication SHALL show an unavailable indication. Failed authentication checks SHALL show a retryable error while learning remains locked. The shell SHALL preserve theme controls, keyboard accessibility, and usability at 320 CSS pixels.

#### Scenario: Anonymous entry and deep link
- **WHEN** an anonymous user opens index.html, history.html, or dialogue.html?id=<uuid>
- **THEN** the sign-in shell appears without learning requests, dialogue content, quota, or active audio controls

#### Scenario: Successful sign-in
- **WHEN** Google sign-in completes and the persisted account is confirmed
- **THEN** learning controls become available and all loaded content and allowance belong to that account

#### Scenario: Authentication unavailable
- **WHEN** authentication is disabled or its status cannot be loaded
- **THEN** learning remains locked with an unavailable indication or retryable status error respectively

### Requirement: Clear account-specific client state on session changes
Logout, observed session expiry, or an account change SHALL clear prior dialogue, history, quota, pending retry state, and audio URLs; stop playback and polling; and ignore stale responses. Client pending-generation state SHALL be namespaced by internal account ID. Pages SHALL recheck identity on foreground return and coordinate logout/account changes across tabs. HTTP 401 from a learning API SHALL restore the locked sign-in shell.

#### Scenario: Account switch with pending generation
- **WHEN** A signs out and B signs in while A's generation or audio work is pending
- **THEN** B sees only B's content and allowance, with no recovery action or late response from A

#### Scenario: Another tab signs out
- **WHEN** logout is observed from another same-origin tab
- **THEN** displayed learning content is cleared and playback/polling stop in the current tab

#### Scenario: Session expires
- **WHEN** a learning request returns HTTP 401 or a foreground identity check finds the session expired
- **THEN** the page clears account-specific content and offers sign-in without automatically retrying generation

### Requirement: Present the current account's generation allowance
After authentication, the practice page SHALL load its owner's quota on entry, after generation outcomes, on foreground return, and at next availability. It SHALL show daily and weekly used/limit counts and reservations, disable new generation while quota is unknown or exhausted, and show reset timing in the configured timezone. Recovering that account's pending result SHALL remain possible when new generation is quota-blocked.

#### Scenario: Available or exhausted allowance
- **WHEN** the account's current quota is loaded
- **THEN** displayed counts and generation availability reflect only that account's allowance and any blocking reset

#### Scenario: Lost response recovery
- **WHEN** an authenticated account retries an unresolved logical generation after reload
- **THEN** its same key and normalized scenario are reused without new successful usage for a completed retry

#### Scenario: Quota unavailable
- **WHEN** quota retrieval fails
- **THEN** new generation stays disabled with an allowance retry control while authenticated history and playback remain available

### Requirement: Send CSRF tokens for authenticated mutations
The frontend SHALL obtain and send a valid CSRF token on generation and audio-preparation POST requests as well as sign-out. Sign-in or session changes SHALL invalidate cached token assumptions. A rejected mutation SHALL NOT trigger an automatic new generation with a different idempotency key.

#### Scenario: Authenticated mutation
- **WHEN** a signed-in user starts generation or audio preparation
- **THEN** the request carries the current CSRF token and uses only the current account's state
