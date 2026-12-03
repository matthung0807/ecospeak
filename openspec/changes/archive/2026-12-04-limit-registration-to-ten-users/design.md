# Design

## Context

See proposal.md for motivation. AccountService currently looks up a Google subject and inserts or refreshes its account in a REQUIRES_NEW transaction, with a uniqueness-conflict retry. AuthConfiguration wraps persistence failures in a generic OAuth error and redirects to a generic failure query parameter. AccountControls.vue treats any authError parameter as a generic failure. PostgreSQL is required whenever authentication is enabled.

The product proposal originally excludes accounts from its MVP, but the implemented source and user-authentication baseline already support them. This change extends that implemented behavior; it does not update the baseline until a later sync/archive.

## Goals / Non-Goals

**Goals:** Make the database count and insert one serialized admission decision, preserve existing identity semantics, and propagate an explicit safe capacity failure to the browser.

**Non-Goals:** Account management, reserved slots, changing anonymous access, concurrent-session limits, and replacing Google audience controls.

## Decisions

### Hard-coded backend limit

Define `private static final int MAX_REGISTERED_USERS = 10` in AccountService. Count persisted app_user rows, including existing test/owner accounts in that database. There is no environment/property override. The limit applies per shared application database, rather than across independent installations. A source change and rebuild are required to change it. A configurable property was rejected because the user explicitly requested a source constant.

### Serialize admission in PostgreSQL

Acquire a dedicated, documented transaction-scoped PostgreSQL advisory lock inside the existing transaction before subject lookup, count, and insertion. All registrations use the same lock key, including retries. After acquiring the lock, look up the subject first; refresh an existing account regardless of count. For a new subject, count rows and reject at `>= MAX_REGISTERED_USERS`, otherwise insert and commit before releasing the lock. Retain the unique subject constraint and any necessary conflict recovery.

Use the normal READ_COMMITTED isolation so the post-lock lookup/count sees the prior transaction's commit. Acquire the lock on the same connection/transaction as repository operations. PostgreSQL advisory locking needs no migration and works even when the account table is empty. A count-only check races; a JVM lock does not cover multiple processes; locking existing account rows cannot protect the empty-table case. Given only 10 accounts, serializing these short database operations is acceptable. Do not hold the lock during Google network calls.

### Distinct safe capacity failure

Introduce a dedicated capacity exception and map it before the generic RuntimeException handler to an OAuth error code such as `registration_full`. The failure handler continues clearing local authentication and redirects to `/index.html?authError=registration_full` for this condition, retaining the existing generic redirect for all other errors. Match the error code explicitly; do not expose exception messages. Update AccountControls.vue to render the specification's exact capacity message for this value and preserve generic feedback for other values. Keep sign-in available for returning users.

### Preserve existing data

Treat an already oversized database as full, with no deletions or startup failure. The proposal limits new admission, rather than removing existing access. Account counts survive restart because the existing PostgreSQL table is authoritative.

## Risks / Trade-offs

- Advisory locks depend on all account-creation paths cooperating → centralize admission in AccountService; direct administrative SQL is outside the application guarantee.
- Serializing returning-user refreshes adds contention → keep transactions short and perform no external calls while locked.
- Existing tests accumulate accounts → isolate disposable database fixtures and counts so capacity assertions are deterministic; never reset owner data.
- UI error parameters can be manually entered → treat them only as display hints; authentication remains determined by the server session.

## Migration Plan

No schema or data migration is required. Deploy backend and frontend together, then verify counts and returning-user login without modifying owner records. Avoid mixed application versions during rollout because old instances do not acquire the admission lock. Rollback to the prior version restores unrestricted registration and leaves persisted accounts intact.
