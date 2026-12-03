# Implementation verification and acceptance handoff

Date: 2026-12-03. Change: `add-google-user-registration` (spec-driven).
Implementation and automated/browser verification are complete. **Final product
owner acceptance: ACCEPTED on 2026-12-03 (Asia/Taipei).** The product owner
reported successful local testing and explicitly confirmed “確認全部驗收完成”
after being asked whether UAT-01–07 all passed and final acceptance was approved.
Tasks 6.1 and 6.2 are complete based on that attributable owner report.

## Delivered behavior

- Additive V2 `app_user` migration, UUID identity, unique case-sensitive Google
  subject, non-unique email, profile refresh, UTC timestamps, and fresh-transaction
  recovery from concurrent insertion conflicts.
- Optional Google OIDC via Boot-managed Spring Security, durable `local-auth`
  PostgreSQL configuration, startup validation, fixed redirects, server sessions,
  no-store current-user/CSRF endpoints and local CSRF-protected logout.
- Independent shared-header account controls with accessible focus/error/status,
  safe HTTPS images and fallback, focus reconciliation and 320px layout.
- Existing anonymous/shared generation, history, quota and audio behavior retained.
- Java **21**, explicitly selected by the owner in this session; no JDK upgrade.

## Automated evidence

Final verification command (only the disposable database):

```sh
DB_URL=jdbc:postgresql://localhost:55432/ecospeak \
DB_USERNAME=ecospeak DB_PASSWORD=ecospeak-test-only RUN_POSTGRES_TESTS=true \
./mvnw clean package -DargLine=-Djava.io.tmpdir=/private/tmp
```

Result: **126 tests, 0 failures, 0 errors, 2 skipped**; 124 executed tests passed.
Frontend npm-ci/Vite production build and executable JAR packaging passed.
The 2 skips are existing opt-in live OpenAI audio and long-running PostgreSQL
idle-pool tests; neither a real provider key nor RUN_POSTGRES_IDLE_TEST was used.

21 new account/authentication tests cover H2/PostgreSQL V1 upgrade with retained
history/quota, subject uniqueness/case distinction, profile/identity behavior,
concurrency on both databases, durable restart, enabled/disabled configuration,
mocked provider token exchange and signed JWT validation failures (signature,
issuer, audience, expiry, state, nonce), cancellation/exchange/database failure,
no invalid-auth writes or authenticated sessions, session ID rotation, account
response shape, no-store, forged-logout rejection, invalidation/cookie clearing,
anonymous retry, stale cookies and actual HTTP cookie flags. Thirty-minute
inactivity and no-restart-session settings are explicit. Existing history/quota/
audio/controller regression tests passed.

The macOS audio tests reject symbolic-link directory ancestors. Passing the
physical temporary path through the **forked JVM argLine** avoids the `/var` or
`/tmp` aliases without weakening application safety checks. A clean build also
removes stale Java 25 output left in target while changing the build to Java 21.

The packaged JAR was inspected to confirm it contains V2 and excludes
`BrowserAuthFixtures` / `BrowserTestApplication`; synthetic login/provider beans
exist only in test source and the explicitly launched test application.

## Delegated browser evidence

The `playwright-tester` subagent used **Playwright MCP** and reported PASS with
no implementation defects. Fifteen screenshots and two reports are stored locally
under `test-evidence/google-auth/` (this existing evidence directory is ignored by
Git):

- [UI report](../../../../test-evidence/google-auth/ui-fixture-report.md): fixed
  request fixtures verified disabled/anonymous/authenticated/error states,
  cancellation feedback, retry, safe/missing/broken images, all three pages,
  refresh, keyboard focus, 320px layout, literal profile interpolation, no browser
  identity/token storage, logout failure and CSRF success.
- [Backend E2E report](../../../../test-evidence/google-auth/backend-e2e-report.md):
  real HTTP/JPA/PostgreSQL/session/CSRF/history/quota/audio with **test-only**
  synthetic identity/dialogue/PCM fixtures. Anonymous and signed-in generation
  both returned 200, saved history, consumed one shared allowance each, and
  played actual WAV responses to completion. Real logout returned 204; both
  records remained public and shared allowance remained consumed.
- Actual Google authorization redirects were inspected without following Google:
  exact callback origins `localhost:8080` and Vite `localhost:5173`, scopes
  `openid email profile`, state and nonce, HttpOnly/SameSite=Lax cookie continuity,
  and safe same-origin cancellation redirects all passed. Success redirects were
  verified by mocked-provider integration tests.

Headless Chromium did not emit a native tab-focus transition consistently;
real shared-session reconciliation was checked using controlled window focus
events. Real Google consent/session retention was covered by the later owner-reported
UAT acceptance; it was not exercised by these synthetic browser checks. Restarting
Vite with `--force` resolved a development optimizer cache invalidated by the
concurrent Maven npm-ci; no code change was needed. Temporary browser/static/test
backend servers were stopped after verification. PostgreSQL test container
`ecospeak-auth-test` remains available on loopback 55432; its `ecospeak_browser`
database is separate from the disposable automated-test database.

## Owner acceptance — complete

- [Setup, daily local startup, redirects and read-only SQL](../../../../docs/google-authentication.md)
- [Completed owner-reported UAT and explicit sign-off](../../../../docs/google-authentication-uat.md)

Owner: product owner / requesting user in this conversation.
Date: 2026-12-03 (Asia/Taipei).
Environment: local-auth, Java 21, localhost:8080, durable PostgreSQL container
`ecospeak-local-auth` / database `ecospeak` on 55433, separate from automated and
synthetic browser databases on 55432.

The owner first reported “我本機測試成功”, then explicitly confirmed
“確認全部驗收完成” in response to a question covering all seven UAT scenarios
and formal acceptance. UAT-01–07 are therefore marked PASS (owner-reported).
Task 6.1 records those successful results; task 6.2 records explicit acceptance.
No defects were reported with the acceptance confirmation.

No raw SQL values, manual screenshots, personal identifiers, browser version or
build hash were supplied; none have been fabricated. The earlier automated and
browser evidence remains separate from this owner report. The initially
unchecked checklist and pending handoff have now been superseded by this dated
acceptance record.

All 21 tasks are complete. The change is ready for the separate archive workflow.
No archiving or credential storage was performed during this documentation update.
