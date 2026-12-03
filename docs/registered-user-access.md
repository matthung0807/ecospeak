# Registered-user access and independent allowances

Every learning API requires a valid session backed by an existing EcoSpeak account.
Register by signing in with Google; no password or separate registration form is needed.
The existing maximum of ten registered accounts remains unchanged. All sessions for
one Google subject use its stable internal account ID, including after an email change.

Without credentials, development can start but only the sign-in-unavailable shell is
usable. Set `ECOSPEAK_AUTH_ENABLED=true` and configure Google as described in
[Google setup](google-authentication.md) to use learning features. Anonymous, expired,
and unknown-account sessions receive HTTP 401 `authentication_required`. Account
storage failures return 503. These failures never call dialogue or speech providers.

Generation, quota, history, and audio URLs are unchanged. Session-authenticated
POSTs for generation, audio preparation/retry, and logout require the token from
`GET /api/auth/csrf` in its returned `headerName`. Learning responses use no-store and identify their account in `X-EcoSpeak-Account`,
which the frontend checks before accepting a response during session changes.
Other users' history/audio UUIDs return 404, including cached and pending audio;
malformed UUIDs return 400 only after authentication. Audio files have no public
static URL. Client-supplied user IDs cannot select an owner.

## Quota, history, and audio

Each account has 2 new dialogues per calendar day and 10 per calendar week by
default. Configure shared limit values with `ecospeak.quota.daily-limit`,
`ecospeak.quota.weekly-limit`, and `ecospeak.quota.timezone` (default `Asia/Taipei`).
Days start at local midnight; weeks start Monday at local midnight. Limits apply
independently per account, not per browser or session. Reservations reduce available
allowance before provider work. Failed generation or history/usage commit releases
the reservation; successful usage counts against periods captured at admission.

`GET /api/dialogs/quota` reports only the current account's counts and reset times.
Exhausted generation returns 429 `dialogue_quota_exceeded`, the quota snapshot,
and `Retry-After` seconds to the latest blocking reset. Storage failure returns
503 without fabricated allowance. Restart/logout/history deletion does not refund
usage. Persisted reservations do not automatically expire after an application crash.

Idempotency keys are scoped to the internal account ID. Reusing a completed key
with its original normalized scenario replays that owner's result without provider
work or extra usage, even after history eviction. A pending retry returns 409
`generation_in_progress`; a different scenario under the same account/key returns
409 `idempotency_conflict`. Two accounts can use identical keys independently.

Each account retains its newest ten dialogues, ordered by completion time and
canonical UUID descending, with hourly cleanup of dialogues at least seven elapsed
days old. One account's saves cannot evict another account's history. Usage and retry
records survive history cleanup. Audio follows its owning dialogue's lifetime;
preparation, retries, status, playback, and download remain available to its owner
after generation exhaustion and never consume more dialogue allowance. Existing
application-wide audio capacity limits still apply.

## Upgrade and rollback

1. Back up PostgreSQL, stop all old application instances, and allow in-flight
   requests to finish before upgrading. Do not run old/new versions together.
2. Deploy backend and frontend together. Flyway applies V3; never edit V1/V2 or
   reset owner data. Existing history and quota rows receive null owners because
   their original owners are unknown. They remain stored but cannot be listed,
   retrieved, or replayed by any account. They do not count toward anyone's quota
   or ten-record history limit. Normal age cleanup still removes expired history.
   Existing accounts keep their IDs; no account is assigned legacy content.
3. Run backend checks in the dedicated test database and have the owner perform
   the manual checklist below. Never seed mock accounts in the owner database.
4. Roll back only to a build that still enforces account authorization and owner
   isolation. If unavailable, take learning endpoints offline while repairing the
   deployment. An anonymous older build would expose owned data. Preserve the
   backup and do not automatically undo the ownership migration.

## Backend verification

The agent runs backend tests with fake Google subjects and persisted accounts;
MockMvc sessions exercise the real Spring Security filters, CSRF, account resolver,
repositories, and transactions. OIDC flow tests use a local mock provider. Dialogue
and speech providers are mocked. No production auth bypass or real Google credentials
are needed. Migration and restart tests use uniquely allocated schemas in the
Compose `postgres-test` database, never development/production data.

```sh
TEST_DB_PORT=55434 docker compose --profile test up -d --wait postgres-test
export TEST_DB_URL=jdbc:postgresql://localhost:55434/ecospeak_test
export TEST_DB_USERNAME=ecospeak_test
export TEST_DB_PASSWORD=ecospeak-test-only
./mvnw test -Dskip.npm -Dskip.installnodenpm -DargLine=-Djava.io.tmpdir=/private/tmp
```

A frontend compilation check is also performed. All UI/browser testing belongs to
the owner: no Playwright, browser automation, screenshots, or agent UI testing is
part of this change. Backend success does not establish UI or real-Google acceptance.

## Implementation verification record

Backend package verification completed on 2026-12-04:

- `./mvnw -o package -Dskip.npm -Dskip.installnodenpm -DargLine=-Djava.io.tmpdir=/private/tmp`
  against the isolated PostgreSQL test database: BUILD SUCCESS, 145 tests reported,
  143 passed, zero failures/errors, two skipped. The skipped checks are the opt-in
  paid live-audio test and PostgreSQL idle-pool soak test.
- `node/node node_modules/vite/bin/vite.js build` from `frontend`: passed.
- `openspec validate registered-user-feature-access --strict`: passed.
- Backend coverage includes mock OIDC registration/admission, CSRF, session logout,
  owner resolution failures, quota concurrency and calendar boundaries, per-owner
  retry replay, private history/audio, migration, transactional rollback, and restart.

The implementation agent did not perform UI/browser checks, screenshots, real
Google UAT, or live paid audio calls. Frontend UI testing was subsequently completed
and approved by the owner on 2026-12-04; see the acceptance record below.

## Owner-run UI and Google UAT checklist

Use two Google accounts A/B with room under the ten-account cap in a disposable UAT
database. Preserve original owner data. The checklist below remains a reference;
individual scenario results were not supplied with the owner's overall frontend approval.

- [ ] UAT-01: Open practice, history, and a saved-dialogue deep link anonymously.
  See a sign-in invitation, no private content, and no learning fetches in the browser
  network panel. With authentication disabled, see an unavailable indication.
- [ ] UAT-02: Sign in with A through real Google. Verify profile, scenario generation,
  target phrase, audio preparation/playback/speed/retry, history, navigation, and refresh.
  Sign out and back in; A retains its internal ID, allowance, and history.
- [ ] UAT-03: Exhaust A's daily allowance; sign out and sign in as B. B has independent
  allowance and sees only B's history. Open A's saved-dialogue/audio links as B:
  no private content. B can generate while A is exhausted. A can still play retained
  audio after exhausting generation. Confirm weekly reset/count behavior as applicable.
- [ ] UAT-04: Lose a generation response and recover its pending result, including after
  reload or exhaustion. No extra usage. Switch accounts while generation or audio is
  pending: no stale content, recovery action, audio URL, or playback from the prior user.
- [ ] UAT-05: Sign out in another tab, let the session expire, and return from background.
  Private content clears, playback/polling stop, and sign-in is offered. Google stays
  signed in after local logout. Confirm no old content appears after account switching.
- [ ] UAT-06: Cancel/abandon Google sign-in and test registration at 9/10 accounts in a
  disposable database. Cancellation creates no account; the tenth succeeds; a new
  eleventh subject is rejected with the registration-full message; existing accounts
  can still sign in. Unauthenticated learning remains locked in every failure case.
- [ ] UAT-07: Verify account/history/quota persistence after restart, seven-day expiry,
  and ten-record retention per account (use UAT-only configured quota limits if needed).
  Confirm keyboard focus, 320 CSS pixel layout, themes, and understandable auth/quota errors.

## Frontend UI acceptance

Status: **PASS — owner-tested and approved**.

Owner: product owner. Date: 2026-12-04 (Asia/Taipei).

Evidence: the owner explicitly confirmed in this conversation, “no I mean user
tested and approved,” clarifying the request to mark frontend UI testing as passed.
This records owner-reported frontend approval; it does not claim agent-run browser
checks or individual Google/provider test results. No application changes were
needed for this acceptance update.
