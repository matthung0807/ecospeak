# Spec Delta

## MODIFIED Requirements

### Requirement: Register using a validated Google identity
The system SHALL support Google OAuth 2.0 / OpenID Connect as its only registration and authentication provider. Only a successfully validated Google authentication SHALL create an account, subject to available registration capacity; no separate registration form or password SHALL be required.

#### Scenario: First successful sign-in
- **WHEN** an unregistered Google account completes valid authentication and fewer than 10 accounts exist
- **THEN** exactly one EcoSpeak account is persisted and the browser is signed in

#### Scenario: Invalid authentication
- **WHEN** identity validation, authorization state validation, or token exchange fails
- **THEN** no account is created and no authenticated session is established

## ADDED Requirements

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
When registration capacity is exhausted, the UI SHALL display “Registration is full. EcoSpeak supports a maximum of 10 registered users. Existing users can still sign in.” The browser SHALL remain unauthenticated and offer Google sign-in for existing users. Anonymous learning features SHALL remain available and sensitive provider or database errors SHALL NOT be exposed.

#### Scenario: Registration-full callback
- **WHEN** an initially anonymous user returns from Google and registration is rejected at capacity
- **THEN** the registration-full message and Google sign-in option are displayed and anonymous learning features remain usable

#### Scenario: Other sign-in failure
- **WHEN** Google sign-in fails for a reason other than exhausted registration capacity
- **THEN** the existing safe generic failure feedback is displayed instead of the registration-full message
