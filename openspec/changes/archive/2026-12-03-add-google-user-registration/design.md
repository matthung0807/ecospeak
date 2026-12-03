# Design

## Context

See proposal.md for motivation and scope. Observed implementation: Java 21, Spring Boot 4.1.1 MVC, JPA, Flyway V1, PostgreSQL in `prod`, temporary H2 in default `local`, and Vue 3/Vite. `App.vue` serves practice/history/detail pages. Vite currently proxies only `/api`. No security or user model exists. History, audio, generation quotas, and idempotency are shared application state.

The original product proposal describes a smaller MVP without collected personal information; source now includes history/audio/quotas. This change intentionally adds identity beyond that MVP. Existing baseline specs also retain some older behavior (for example unsaved generation responses); resolving those differences is outside this change.

The owner explicitly selected Java 21 during implementation; build settings and
setup instructions use Java 21 instead of the original Java 25 requirement.

## Goals / Non-Goals

**Goals:** Integrate authentication through the existing backend and datasource, maintain anonymous compatibility, and make persistence and owner acceptance verifiable.

**Non-Goals:** No changes to ownership of existing records, quota calculations, feature authorization, persistent/distributed sessions, or deployment infrastructure. No additional Google API access.

## Decisions

### 1. Server-side Google authorization-code OIDC

Add Boot-managed OAuth2 client/security dependencies and security test support. Use the framework Google registration with `openid,email,profile` scopes. Validate signature, issuer, audience, expiry, state, and OIDC nonce through supported framework facilities; never accept a browser-supplied profile as proof. Do not implement JWT verification or custom token storage. No offline access or refresh tokens are needed.

Use `GET /oauth2/authorization/google` and callback `/login/oauth2/code/google`. Wrap the validated OIDC user service to persist the account transactionally before successful authentication is finalized. Failure clears any pending authenticated context and follows the safe failure path. Redirect success to `/index.html`, failure to `/index.html?authError=sign_in_failed`; render a fixed message rather than raw provider errors. Never accept arbitrary return URLs. Cancellation via callback uses this path; closing Google without a callback simply leaves anonymous state.

Alternative: a Google browser SDK plus bearer-token API adds frontend token handling and custom verification without benefit for this same-origin app.

References: [Google OIDC](https://developers.google.com/identity/openid-connect/openid-connect), [Spring local OIDC logout](https://docs.spring.io/spring-security/reference/servlet/oauth2/login/logout.html).

### 2. JPA account table and durable authentication configuration

Add the next unused Flyway version (currently V2) rather than editing V1. Use `app_user` with `id VARCHAR(36)` UUID primary key; `google_subject VARCHAR(255) NOT NULL UNIQUE`; `email TEXT NOT NULL`; `display_name TEXT NOT NULL`; nullable `profile_picture_url TEXT`; and non-null `created_at` / `last_login_at` timestamp-with-time-zone columns. Email is not unique. Use UTC instants and exact, case-sensitive subject matching. Validate required profile claims before writing; missing picture becomes null. A missing name falls back to the returned email for display.

Resolve by subject, insert on first success, otherwise refresh email/name/picture and last-login time without changing ID/creation time. Enforce uniqueness in SQL. On an insert race, roll back the failed transaction and retry lookup/update in a fresh transaction; never query inside the failed transaction. Do not add user foreign keys to existing tables. The account write commits before the login succeeds; later transport failure does not roll back a completed valid login transaction.

Introduce `ecospeak.auth.enabled` (default false), `GOOGLE_CLIENT_ID`, and `GOOGLE_CLIENT_SECRET`. Enabled authentication requires both credentials and a durable PostgreSQL datasource; reject enabled temporary H2 clearly at startup. Add an explicit `local-auth` profile using existing `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` PostgreSQL configuration and Flyway/JPA validation. Leave default temporary H2 unchanged for current development/tests. Reuse PostgreSQL dependencies, not a second datasource or file store. Both `local-auth` and existing `prod` can enable auth; production deployment remains outside scope. Document that local-auth uses a separate initially empty database and retains shared history/quota too; never automatically transfer or reset existing data.

Alternatives: switching default H2 to a file changes current history/quota restart semantics; a separate user database adds unnecessary JPA/transaction complexity. An explicit persistent profile satisfies restart UAT without either change.

### 3. Servlet sessions and narrowly scoped security

Use an in-memory servlet HttpSession and framework session-ID rotation on login. Cookie: HttpOnly, SameSite=Lax, Secure for HTTPS; allow HTTP only for localhost development. Set a documented 30-minute inactivity timeout, no remember-me, and disable session persistence across application restarts. Account persistence and session persistence are separate: restart requires sign-in again.

Expose `GET /api/auth/me`, always JSON 200 with `enabled`, `authenticated`, and nullable `user`; authenticated `user` contains internal `id`, `email`, `displayName`, `pictureUrl`. Read current profile from account storage using the session identity. Set `Cache-Control: no-store`; omit subject/tokens/secrets. Failure to fetch account state shows a retryable account-status error without blocking existing features or falsely claiming successful logout.

Expose `GET /api/auth/csrf` for a session-bound CSRF token and `POST /api/auth/logout` with its CSRF header. Successful logout returns 204, invalidates session/security context, and clears the cookie. No provider logout, revocation, or logout via GET. Fetch a fresh token when needed after login or session expiry. Retrying an already logged-out request with a valid fresh token succeeds harmlessly.

Use a dedicated security chain for `/api/auth/**`, `/oauth2/**`, `/login/oauth2/**` with CSRF enabled and local logout. Permit anonymous account-state/token requests; OAuth validation still controls callbacks. A separate fallback chain preserves public existing pages, assets, APIs, and error handling with no new CSRF requirement on existing generation/audio POSTs. Do not enable form login, HTTP Basic, blanket authenticated access, or a default generated-password experience. OAuth-disabled configuration still serves account-state/token/local logout without provider registration. Verify security headers do not break existing audio or images; allow HTTPS Google profile image URLs and render profile strings via Vue interpolation.

### 4. Shared Vue account controls and local browser origins

Extend the shared header for all three pages, using existing light blue/green styles. Account loading and errors are independent of generation/history/audio state. Render the sign-in link when enabled and anonymous; when disabled, show a small explanatory unavailable message. Signed-in view shows name, optional HTTPS image with no-referrer policy and error fallback, and sign-out. Use keyboard-accessible controls, visible focus, alert/status semantics, and a layout usable at 320px. Do not store identity or tokens in local/session storage. Refresh account state on mount and window focus to reconcile other tabs; successful logout refreshes it immediately.

Canonical manual UAT uses packaged backend at `http://localhost:8080`, callback exactly `http://localhost:8080/login/oauth2/code/google`. For Vite development, proxy `/oauth2`, `/login/oauth2`, and `/api` to 8080 without rewriting the public host, so the browser session remains on the Vite origin. Register its exact callback separately (normally `http://localhost:5173/login/oauth2/code/google`); do not mix localhost with 127.0.0.1 or ports. Verify callback URI generation under the actual proxy. No broad CORS or client-side secret is needed.

### 5. Verification and owner acceptance

Automate service/repository tests for first/repeat/different subjects, changed email, optional picture, timestamps and concurrent first login. Test migration on H2 with authentication disabled and PostgreSQL with existing V1 data, plus PostgreSQL restart reuse. Security integration tests cover successful persistence before session creation, failures/cancellation, invalid state/token claims, cookie/session rotation, anonymous compatibility, no provider tokens, expiry and CSRF-protected logout. Mock provider network interactions; no Google credentials in automated fixtures.

After UI implementation, delegate browser testing to the `playwright-tester` subagent using Playwright MCP, capture screenshots, fix failures, and repeat. Use test-only provider/session fixtures for deterministic browser checks; no production authentication bypass. Verify disabled/anonymous/authenticated/error/missing-image views, navigation/refresh/logout, keyboard/320px layout, and generation/history/audio before/after login under existing shared quotas. Real Google consent and actual Google session behavior are owner-run UAT.

Deliver `docs/google-authentication.md` with Google web-client/consent/testing-user setup, environment variables, exact redirect registration, Java 21 build/start commands, PostgreSQL setup and read-only SQL, and `docs/google-authentication-uat.md` with unchecked UAT-01–07 and owner/date/evidence/sign-off fields. Implementation can finish with UAT pending; Definition of Done requires explicit owner confirmation after all seven pass.

## Risks / Trade-offs

- Security defaults can block existing public APIs → explicit chains plus regression tests for anonymous and authenticated requests.
- Local-auth preserves shared quota/history across restarts → document the profile difference; retain current limits and use a disposable UAT database/configured allowance, never silently reset records.
- Unique-subject races → database constraint and fresh-transaction retry tests on PostgreSQL.
- Provider or database outage → safe feedback, no authenticated session on failed registration, and anonymous features stay independently available where their dependencies work.
- Real Google automation is unreliable → deterministic integration/browser checks plus separate owner UAT; never mark it passed automatically.
- Sessions end on restart → document this deliberate choice; durable account IDs remain stable.

## Migration Plan

1. Apply additive user-table migration through existing Flyway; verify old history/quota records remain unchanged and default H2 tests still work.
2. Configure a local PostgreSQL database and `local-auth`, then supply OAuth values outside git. In Google configure a Web application client, consent screen/testing audience, and exact localhost callback.
3. Build with `./mvnw clean package`, run the jar with the documented environment, and execute automated and delegated browser checks.
4. Hand off manual UAT and SQL verification to the owner; record implementation completion separately from acceptance.
5. Rollback disables authentication or uses the previous application version while retaining the additive user table and database backup. Do not drop users or rewrite migration history; verify old-version Flyway compatibility before using binary rollback.

## Manual UAT Checklist Design

All entries below remain pending for the owner; implementation documentation must reproduce executable steps and expected results.

| ID | Owner actions | Expected result and evidence |
|---|---|---|
| UAT-01 | Open EcoSpeak, click Sign in with Google, complete sign-in with a new account. | Signed in, name/picture shown; exactly one row and internal ID recorded. |
| UAT-02 | Sign out and sign in with the same account. | Same internal ID, one row for subject; creation unchanged and last-login updated. |
| UAT-03 | Sign out and sign in with a different Google account. | Different internal IDs; UI matches current account. |
| UAT-04 | Sign in, sign out, refresh; check Google account in another tab. | No EcoSpeak user shown, sign-in button returns; Google remains signed in. |
| UAT-05 | Start sign-in, cancel consent; also try browser Back/closing provider page. | No new row; anonymous EcoSpeak remains usable, callback errors show safe feedback. |
| UAT-06 | Register, record ID, stop/restart application using the same database, sign in again. | Same ID and creation time; no duplicate. Session itself need not survive restart. |
| UAT-07 | Generate/practice, browse history/detail, prepare/play audio anonymously; repeat signed in. | Existing behavior, shared quotas/history, and audio remain unchanged. |

Read-only SQL for owner documentation (connect to the same local-auth database using psql):

```sql
SELECT id, google_subject, email, display_name, profile_picture_url,
       created_at, last_login_at FROM app_user ORDER BY created_at, id;
SELECT google_subject, COUNT(*) FROM app_user
GROUP BY google_subject HAVING COUNT(*) > 1;
SELECT COUNT(*) AS account_count FROM app_user;
```

Record row counts before cancellation, compare IDs/timestamps before and after re-login/restart, and expect zero duplicate-query rows. Keep personal identifiers out of committed evidence. Match `user.id` from browser `/api/auth/me` to SQL; no admin UI is required.
