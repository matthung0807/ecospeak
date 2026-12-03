# Tasks

## 1. Atomic registration admission

- [x] 1.1 Add the hard-coded Java constant `MAX_REGISTERED_USERS = 10`, transaction-scoped PostgreSQL admission lock, existing-subject-first lookup, and capacity exception in AccountService; verify no configuration override exists and service tests cover counts 0, 9, 10, and above 10 while returning users retain IDs and refresh profiles.
- [x] 1.2 Isolate account fixtures in disposable PostgreSQL tests and cover distinct-subject contention for the final slot, concurrent same-subject admission, rollback releasing capacity, and independent service instances sharing the database; verify the count never exceeds 10 and existing identity tests still pass.
- [x] 1.3 Document database scope, counting existing accounts, lock cooperation, rollout without mixed versions, and oversized-database preservation in docs/google-authentication.md; verify instructions require no owner-data reset or schema migration.

## 2. OAuth rejection and user feedback

- [x] 2.1 Map capacity failure separately in AuthConfiguration and preserve generic error handling; extend OidcFlowTests to verify the capacity redirect, no new account or authenticated session, returning-user login at capacity, and unchanged cancellation/error behavior.
- [x] 2.2 Update AccountControls.vue to recognize registration_full and show the specified message with sign-in still available; verify the frontend build succeeds and generic failures retain their current feedback.
- [x] 2.3 Add a pending manual capacity UAT checklist covering the tenth user, rejected eleventh user, existing-user login, restart, and anonymous feature access to the authentication documentation; verify historical acceptance is retained and new acceptance remains explicitly pending.
- [x] 2.4 Per owner instruction, perform backend tests only with a mock identity provider and disposable PostgreSQL; verify capacity rejection, returning-user success, session state, and anonymous API availability. Do not perform frontend UI/browser testing; report that visual feedback, keyboard access, and 320px layout remain unverified.

## 3. Integration verification

- [x] 3.1 Run the relevant authentication and PostgreSQL regression suites and the project package build against an explicitly disposable test database; verify all checks pass and record results without touching owner accounts.
- [ ] 3.2 Present implementation evidence and the new manual checklist for owner testing; record explicit owner confirmation only after the new capacity scenarios pass, keeping automated results distinct from owner acceptance.
