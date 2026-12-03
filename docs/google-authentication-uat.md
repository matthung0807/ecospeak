# Google authentication owner UAT

For registered-user access, see the
[owner UI/Google checklist](registered-user-access.md#owner-run-ui-and-google-uat-checklist)
and [frontend UI approval](registered-user-access.md#frontend-ui-acceptance),
reported by the owner on 2026-12-04.
All UI testing is owner-run. The earlier acceptance record below is historical
and does not accept private history/audio or independent account quotas.


## Registration capacity follow-up — acceptance pending

The historical acceptance below covers the original Google sign-in feature.
The new hard-coded 10-account registration cap has separate acceptance pending.
Use a disposable authentication database for boundary setup; never delete or
reset owner accounts to construct these cases.

- [ ] With 9 accounts, complete a new Google sign-in: count becomes 10 and login succeeds.
- [ ] With 10 accounts, try a new Google subject: count stays 10, no authenticated
  EcoSpeak session is created, and the callback indicates registration_full.
- [ ] At capacity, sign in with an existing account: same ID, refreshed profile
  and last-login time, and unchanged count.
- [ ] Restart using the same disposable database: new registration remains blocked
  and existing-account login still succeeds.
- [ ] Confirm anonymous dialogue generation, history, quota, and audio are blocked
  after capacity rejection.

Owner confirmation/date: **PENDING**. Backend automated tests do not constitute
real Google UAT or owner acceptance. Per the owner's current instruction, no
frontend UI/browser testing is performed for this change.

### Automated implementation evidence — 2026-12-04

- Focused AccountServiceTests, OidcFlowTests (local mock OIDC provider), and
  PostgresqlAccountTests: 17 tests passed. Covered the tenth/eleventh boundary,
  returning/legacy accounts, same-subject concurrency, independent application
  instances competing for the final slot, failed-insert rollback, and restart.
- Full backend regression and Maven package: 133 tests, zero failures/errors,
  2 opt-in tests skipped; executable JAR built successfully. The updated mock
  OIDC capacity test also verifies anonymous history/quota denial and that
  generation/audio requests reach normal validation rather than authentication
  rejection. External AI and real Google services were not used.
- Database tests used isolated, disposable schemas in `ecospeak_test` on port
  55434. Owner database records were not reset or changed.
- Vue production compilation succeeded. No UI/browser tests or screenshots
  were performed; visual feedback, keyboard access, and 320px layout remain
  unverified for this change.

Reproduce backend verification with the separate disposable Compose test service
(explicit test-port override matched to TEST_DB_URL):

```sh
export TEST_DB_PORT=55434
docker compose --profile test up -d --wait postgres-test
TEST_DB_URL=jdbc:postgresql://localhost:55434/ecospeak_test \
TEST_DB_USERNAME=ecospeak_test TEST_DB_PASSWORD=ecospeak-test-only \
./mvnw package -Dskip.npm -Dskip.installnodenpm \
  -DargLine=-Djava.io.tmpdir=/private/tmp
```

This command reuses existing compiled frontend assets; build those separately
when needed for packaging. It does not run frontend UI tests.

**Final acceptance: ACCEPTED — 2026-12-03 (Asia/Taipei).**
The product owner reported successful local testing and explicitly confirmed
that all acceptance testing is complete. UAT-01 through UAT-07 are recorded as
**PASS (owner-reported)**, separately from automated/browser verification.

Owner: Product owner / requesting user in this conversation.
Acceptance date: 2026-12-03 (Asia/Taipei).
Historical environment for the 2026-12-03 acceptance only (not current setup
instructions): Java 21, local-auth, localhost:8080, durable PostgreSQL
`ecospeak-local-auth` on localhost:55433, database `ecospeak`.
Build / commit and browser version: not supplied by the owner.
Evidence: owner messages “我本機測試成功” and “確認全部驗收完成” in this conversation.
Raw SQL results, account identifiers and manual screenshots were not supplied;
no values or artifacts have been invented or copied from synthetic test results.

The steps below remain available for future regression testing. Their checked
status records this owner's acceptance report, not an additional agent-run test.

## Prerequisites

1. Follow [setup](google-authentication.md) with Java 21, the Compose `postgres`
   service on localhost:5432 by default, the local-auth profile, both credentials,
   and the exact 8080 redirect URI. Clear stale connection overrides as documented.
   Keep the persistent postgres-data volume and current owner records intact.
2. Configure **two distinct Google accounts** as test users if the app is Testing.
   Use unregistered subjects when capacity is available for first-registration
   evidence. If disposable boundary data is needed, use an isolated Compose project
   with its own volume and an explicit LOCAL_DB_PORT matched by DB_URL; do not
   reset owner data. Keep automated postgres-test data separate. Do not record
   credentials or personal identifiers in Git.
3. Configure the separate postgres-test service and TEST_DB_* variables from
   [Automated checks](google-authentication.md#automated-checks) before building.
   Build with `./mvnw clean package -DargLine=-Djava.io.tmpdir=/private/tmp`; launch
   `java -jar target/ecospeak-0.0.1-SNAPSHOT.jar` with the documented environment.
   Open `http://localhost:8080/index.html` and use that origin for all steps.
4. Confirm real OpenAI generation and audio are configured. Existing history,
   audio, idempotency and daily/weekly allowance remain **shared**. Check allowance
   before UAT-07; wait for reset if exhausted. Login does not reset or add allowance.
5. Open psql using `docker compose exec postgres psql -U ecospeak -d ecospeak`.
   Verify the database corresponds to DB_URL. Use these **read-only** queries
   before/after relevant actions and retain evidence privately:

```sql
SELECT current_database(), current_user;
SELECT id, google_subject, email, display_name, profile_picture_url,
       created_at, last_login_at FROM app_user ORDER BY created_at, id;
SELECT COUNT(*) AS account_count FROM app_user;
SELECT google_subject, COUNT(*) FROM app_user
GROUP BY google_subject HAVING COUNT(*) > 1;
```

Open `/api/auth/me` in the same browser to compare `user.id` with database `id`.
Record the internal ID, created_at, last_login_at and row count for comparisons.
The duplicate-subject query must always return zero rows. The browser response
must contain no Google subject, provider tokens or secrets.

## Scenarios (owner execution only)

- [x] **UAT-01 — First registration.** Record row count; open EcoSpeak, click
  “Sign in with Google”, complete real sign-in/consent with account A. Expect
  the fixed EcoSpeak home page, correct name and available picture (or usable
  name fallback), and exactly one new row. Compare `/api/auth/me` internal ID
  with SQL. Navigate to history and a saved dialogue; refresh and expect account
  controls to remain signed in. Record ID/creation/login timestamps.
  Result: PASS (owner-reported). Evidence: explicit acceptance above.
  Owner/date: product owner, 2026-12-03 (Asia/Taipei).

- [x] **UAT-02 — Returning account.** Sign out, then sign in again with account A.
  Expect the **same internal ID and created_at**, updated last_login_at, correct
  current profile and unchanged account row count. Run duplicate SQL: zero rows.
  Result: PASS (owner-reported). Evidence: explicit acceptance above.
  Owner/date: product owner, 2026-12-03 (Asia/Taipei).

- [x] **UAT-03 — Different account.** Sign out and select account B on Google
  (use account chooser if necessary). Expect B's name/profile and a different
  internal ID, with A's row unchanged. On first B login, exactly one new row is
  added. Verify both IDs against `/api/auth/me` and SQL, and zero duplicates.
  Result: PASS (owner-reported). Evidence: explicit acceptance above.
  Owner/date: product owner, 2026-12-03 (Asia/Taipei).

- [x] **UAT-04 — Local logout.** While signed in, click Sign out; refresh and
  navigate across practice/history/detail. Expect no account information,
  `authenticated:false`, `user:null`, and the sign-in link. In another tab open
  Google and verify that Google is still signed in. Existing anonymous learning
  features remain available. Refocus another EcoSpeak tab and expect reconciliation.
  Result: PASS (owner-reported). Evidence: explicit acceptance above.
  Owner/date: product owner, 2026-12-03 (Asia/Taipei).

- [x] **UAT-05 — Cancel / abandon.** While anonymous record account count. Start
  real Google sign-in and cancel consent when offered. If prior consent prevents
  a consent screen, use a test account that has not consented to this client;
  do not revoke a production user's access. A returned cancellation/error must
  show a safe fixed message and another sign-in link, with no account row added.
  Separately start login, press browser Back before completing, then retry and
  close the provider tab before completing. Return to EcoSpeak: anonymous state,
  unchanged count, and generation/history still usable. No raw provider error
  or sensitive information appears. Run duplicate SQL: zero rows.
  Result: PASS (owner-reported). Evidence: explicit acceptance above.
  Owner/date: product owner, 2026-12-03 (Asia/Taipei).

- [x] **UAT-06 — Durable account after restart.** Sign in with A and record
  internal ID, created_at, last_login_at and count. Stop **only the application**
  with Ctrl+C. Keep the same PostgreSQL container/volume and DB environment;
  do not run clean/drop/reset SQL. Restart with
  `java -jar target/ecospeak-0.0.1-SNAPSHOT.jar`. Expect the old browser session
  to be anonymous (sessions are memory-only). Sign in with A again. Expect the
  same ID and created_at, a later last_login_at, unchanged count, zero duplicates.
  Shared history/quota must also retain their existing persistence/retention behavior.
  Result: PASS (owner-reported). Evidence: explicit acceptance above.
  Owner/date: product owner, 2026-12-03 (Asia/Taipei).

- [x] **UAT-07 — Existing features before/after login.** Start anonymous. Note
  shared allowance, generate a dialogue with a unique scenario, read target
  phrase/dialogue, open History and the saved detail, prepare/play/pause/replay
  audio and navigate back. Sign in and confirm that same saved history remains
  visible and the allowance was not reset. Generate another dialogue and repeat
  saved-detail/audio checks signed in. Sign out and verify both records remain
  publicly visible within normal retention and the shared allowance still
  reflects both uses. Expect existing response/error/retention behavior and no
  new access restriction or CSRF requirement on generation/audio. Record audio
  playback and allowance evidence separately from authentication evidence.
  Result: PASS (owner-reported). Evidence: explicit acceptance above.
  Owner/date: product owner, 2026-12-03 (Asia/Taipei).

## Defects and retest

Scenario / observed issue / expected result: __________
Fix build / retest date / result / evidence: __________
Keep a scenario unchecked until its affected steps pass. Browser-fixture or
mock-provider evidence does not replace real Google execution.

## Explicit final acceptance

All seven scenarios owner-reported successful: **YES**
Owner: Product owner / requesting user in this conversation.
Date: 2026-12-03 (Asia/Taipei).
Explicit confirmation: **“確認全部驗收完成”**.
Evidence reference: this conversation, following the question explicitly covering
UAT-01–07, different accounts, cancellation, restart persistence, existing
features and final acceptance.

OpenSpec tasks 6.1 and 6.2 are complete on this owner-reported evidence.
Implementation verification and owner acceptance are both complete; the change
is ready for the separate OpenSpec archive workflow. Archiving has not been
performed as part of this documentation update.
