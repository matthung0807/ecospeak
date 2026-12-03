# Proposal

## Why

EcoSpeak currently registers every successfully authenticated Google identity without an account-count limit. Restrict new registration to 10 persisted accounts to keep the initial user group small.

## What Changes

- **BREAKING**: Reject first-time Google registration when 10 or more accounts already exist.
- Hard-code the maximum as a Java source constant equal to `10`, without configuration or environment overrides.
- Keep returning users able to sign in, including when an existing database already exceeds the limit.
- Enforce the limit atomically across concurrent registrations and application instances sharing a database.
- Show a clear registration-full message when a new account is rejected, without establishing an authenticated session.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `user-authentication`: Bound new Google account registration to 10 persisted accounts and explain rejection while preserving existing-user sign-in.

## Impact

AccountService and its PostgreSQL transaction logic, the OAuth failure handler in AuthConfiguration, AccountControls.vue, authentication tests, and Google authentication documentation. No new dependency, account deletion, waitlist, invitation system, admin UI, or configurable limit is proposed. Existing anonymous learning features and shared quotas remain available.
