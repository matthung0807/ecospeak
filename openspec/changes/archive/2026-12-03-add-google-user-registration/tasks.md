# Tasks

## 1. Durable account persistence

- [x] 1.1 Add the next Flyway migration for `app_user` and its unique Google subject constraint, plus JPA entity/repository; verify H2 migrations and PostgreSQL upgrade from V1 preserve existing history/quota data.
- [x] 1.2 Implement transactional registration/profile refresh by validated subject with UUID identity, UTC timestamps, and fresh-transaction recovery from concurrent insert conflicts; verify first/repeat/different subject, changed email, same email with different subjects, optional picture/name fallback, timestamp stability, and concurrent registration tests.
- [x] 1.3 Add the persistent `local-auth` PostgreSQL profile and authentication enabled/configuration validation while retaining existing auth-disabled H2 behavior; verify missing credentials/volatile enabled configuration fail clearly and disabled startup remains functional.
- [x] 1.4 Document durable local database creation, DB environment variables, profile selection, and read-only identity/count/duplicate SQL in `docs/google-authentication.md`; verify commands use the same datasource and explain that shared quota/history also persist in this profile.
- [x] 1.5 Add PostgreSQL restart coverage reusing one database; verify account ID/creation time survive application-context restart and re-login updates last-login time without duplication.

## 2. Google OIDC and session lifecycle

- [x] 2.1 Add Boot-managed OAuth2/security dependencies and test support, environment-only Google registration and minimal scopes; verify dependency resolution and auth-disabled application tests without real credentials.
- [x] 2.2 Integrate validated OIDC user loading with account persistence before authentication success and fixed success/failure redirects; verify mocked provider token exchange, signature/issuer/audience/expiry/state/nonce rejection, cancellation, database failure, and absence of account writes on invalid authentication.
- [x] 2.3 Implement dedicated auth/OAuth security and fallback public-feature chains, session-ID rotation, cookie settings, 30-minute inactivity timeout and no restart-persistent sessions; verify anonymous and authenticated generation/audio POSTs retain their existing contracts without requiring new CSRF headers.
- [x] 2.4 Implement no-store `/api/auth/me` and CSRF-token endpoint plus CSRF-protected local POST logout; verify response shape and internal ID, no provider token disclosure, refresh/navigation, expiration, stale-cookie handling, rejection of forged logout, session invalidation and cookie clearing, and no Google logout/revocation calls.
- [x] 2.5 Complete Google Web client/consent/test-user setup documentation, credential environment names, exact localhost redirect URIs, Java 21 build/start commands, session semantics and common safe failure troubleshooting; verify documented values match implementation and no secrets enter tracked files.

## 3. Account user interface

- [x] 3.1 Add shared Vue header account state, Google sign-in, display name/optional picture with fallback, local sign-out and independent loading/error/retry behavior; verify Vue build and deterministic states on practice/history/detail pages without disrupting existing feature state.
- [x] 3.2 Apply existing theme and accessible focus/status/error semantics to account controls, refresh account state on mount/focus and after logout; verify keyboard navigation, cross-tab reconciliation, missing/broken images, logout failure feedback, and 320px layout.
- [x] 3.3 Extend Vite proxying for OAuth initiation/callback and document its distinct callback origin alongside canonical backend-only UAT startup; verify actual authorization redirect URI, cookie continuity and fixed return redirects in both modes without broad CORS.
- [x] 3.4 Delegate browser testing to the `playwright-tester` subagent using Playwright MCP with test-only fixtures; verify disabled, anonymous, authenticated, cancelled/failed, missing-image, refresh/navigation, logout and narrow-screen flows, capture screenshots and report results; fix failures and repeat until required checks pass.

## 4. Manual acceptance preparation

- [x] 4.1 Deliver `docs/google-authentication-uat.md` with executable, unchecked UAT-01 through UAT-07, prerequisites for two Google accounts, SQL evidence collection, restart instructions, cancellation checks, shared quota considerations and owner/date/sign-off fields; verify every requested acceptance scenario and expected result is represented without marking any passed.
- [x] 4.2 Link setup and UAT instructions from README and verify the owner can compare browser `/api/auth/me` ID with database rows for creation, uniqueness and persistence without an administrative interface or exposed credentials.

## 5. Integration and implementation handoff

- [x] 5.1 Run the full relevant Maven suite, frontend/package build and disposable PostgreSQL integration suite; verify new account/security coverage and existing dialogue/history/quota/audio regressions pass, reporting any environment-dependent checks explicitly.
- [x] 5.2 Have the Playwright MCP tester verify end-to-end existing feature behavior anonymously and signed in, including generation, shared allowance/history, saved detail and audio; capture screenshots, fix failures and repeat until all required checks pass.
- [x] 5.3 Record implementation completion and automated/browser evidence separately from owner acceptance; verify handoff includes setup, database queries and all seven unchecked UAT scenarios, and explicitly states final acceptance is pending.

## 6. Product-owner acceptance milestone

- [x] 6.1 Product owner manually executes UAT-01 through UAT-07 against real Google accounts and the durable local database; record owner-reported results/evidence, fix reported defects and rerun affected checks, and keep this task incomplete until the owner reports all seven successful.
- [x] 6.2 Record explicit product-owner confirmation of final acceptance after successful manual UAT; verify the confirmation is attributable and only then consider the full Definition of Done satisfied. Never infer acceptance from automated tests or implementation completion.
