# Design

## Context

See proposal.md for motivation and scope. AuthConfiguration currently limits its account filter chain to auth/OAuth paths; its second chain permits everything and disables CSRF. AuthController resolves OIDC subjects to durable AppUser rows, but learning controllers do not use that identity. QuotaTransaction counts all generation requests, uses a global unique idempotency key and singleton quota lock, and HistoryRepository retains ten rows globally. AudioService already checks retained history before serving UUID-keyed cache entries, but history lookup is unscoped. AccountControls and App independently load authentication and learning state.

The product proposal describes the original anonymous MVP; implemented accounts, history, audio, and quotas have already exceeded that scope. Baseline user-authentication explicitly promises anonymous access and unpartitioned data; this change intentionally replaces those requirements. The completed, unarchived single-user-dialogue-generation-limits change contains the implemented quota/atomic-save behavior missing from baseline specs. This proposal defines the replacement account-scoped quota capability without editing that completed change or baseline specs.

## Goals / Non-Goals

**Goals:** Resolve identity once at the request boundary, carry immutable account IDs into transactions and background jobs, and enforce owner constraints in repository queries. Keep quota/history finalization atomic and preserve calendar/idempotency behavior.

**Non-Goals:** Distributed audio job scheduling, custom quota plans, account deletion, legacy ownership inference, or replacing Google authentication. Audio capacity and seven-day cleanup remain application-wide operational controls; generation allowance and ten-record retention become per account.

## Decisions

### 1. Enforce identity at server and UI boundaries

Replace the permit-all learning path with a protected API chain. Resolve the validated OIDC subject to an existing AppUser using a shared current-account resolver; require both session authentication and a persisted account. Return JSON 401 authentication_required for missing/expired/unresolved sessions; return safe 503 on account-store failure. Check this before learning input processing, CSRF failures for anonymous learning requests, and provider work. Reject client-supplied owner overrides. Keep static pages and auth/OAuth bootstrap public so login never loops. An authentication-disabled application serves only a locked shell, never a feature bypass.

Use CSRF on authenticated generation/audio POSTs and preserve protected logout. Share frontend auth/CSRF state between AccountControls, App, and AudioPlayer. This avoids inconsistent independent auth checks. A UI-only gate was rejected because direct API calls would bypass it. Requiring credentials for all startup was rejected to retain a useful locked development shell.

### 2. Add ownership with a forward-only Flyway migration

Add nullable owner_user_id foreign keys to dialogue_history and dialogue_generation_request, referencing the immutable app_user ID. Nullable ownership exists only for preserved legacy records; every new application write requires an owner. Add owner-prefixed history ordering and quota period/state indexes. Replace global idempotency uniqueness with (owner_user_id, idempotency_key) uniqueness for owned records. Null keys remain independent requests. Unowned retry records are never queried by account-facing code.

Retain unowned rows without backfill or reassignment; exclude them from account lists, lookups, quota, and per-account retention. Existing scheduled age cleanup may remove legacy history normally. This avoids both destructive migration and inventing ownership based on email or first sign-in. Accounts and registration capacity remain unchanged.

### 3. Serialize account admission and retention with an existing account row

Lock the owning app_user row pessimistically for admission, quota snapshots requiring cleanup, history save/trim, and finalization/release. Account existence makes a durable lock row available without creating a second per-user lifecycle. All instances use the same lock ordering, with no provider calls while holding the transaction lock. Keep the existing global lock only for legacy/global maintenance paths where needed; global cleanup must not acquire account locks in the reverse order.

Thread account ID through QuotaService attempts, pending cleanup, repository counts, retry lookup, history saving, and finalize/release conditions. Match owner, request ID, token, and state for updates. History save/trim and quota finalization join the same transaction and same account lock. Retain the current reservation-time calendar periods and definitive-failure cleanup behavior. A retained singleton lock would be correct for counts but unnecessarily serialize every user's activity; in-memory locks alone would fail across instances.

### 4. Scope history and authorize audio before cache inspection

History list, detail, and trim query by owner. Retain ten rows per owner ordered by created_time then canonical UUID descending; preserve hourly seven-day expiration and post-commit audio eviction. Requests for another owner's well-formed UUID return the same 404 as missing records.

Audio preparation/status/file entry points require owner-scoped retained-history lookup before cache/job inspection. UUIDs stay globally unique, so files and jobs can retain existing UUID keys. Background work captures the verified owner and dialogue identity; publication rechecks retained ownership without relying on a request-thread security context. Maintenance/reconciliation uses explicitly internal lookups rather than an anonymous user context. Direct static access to managed audio remains prohibited. Duplicating ownership in a new audio table is unnecessary because history already defines its lifetime and owner.

### 5. Reset client state on account transitions

Initialize learning views only after shared auth state resolves. Namespace pending retries by internal account ID; discard legacy unscoped pending state. Keep an auth-generation counter, abort obsolete fetches where possible, and ignore all completions whose counter/account differs from current state. On logout, observed expiry, or account switch, stop playback/polling and clear results, history, quota, pending state, and audio object URLs. Broadcast session changes across tabs and recheck identity on foreground return before refreshing learning data. Handle learning HTTP 401 centrally. Refresh CSRF assumptions on session changes; retries keep the logical generation key.

Continuing a server operation admitted for A after A logs out is allowed: any successful result remains exclusively A's, while the browser discards stale output. Attempt cancellation on logout was rejected because it cannot reliably stop external provider work or undo a committed result.

## Risks / Trade-offs

- [Legacy content has no reliable owner] → Preserve it unassigned, deny account-facing access, and document that accounts start with fresh attributable allowance/history.
- [Returning to an old anonymous application version would expose private data] → Stop old instances before deployment; rollback only to a version retaining authentication/ownership enforcement, or take learning endpoints offline.
- [Mixed old and new instances can write unowned data or use global quota] → Use a coordinated maintenance deployment rather than a rolling mixed-version release.
- [Lock changes can deadlock with global cleanup] → Define lock ordering before implementation and verify concurrent save/expiry/failure scenarios in PostgreSQL.
- [Browser memory can retain another account's results] → Central state reset, cross-tab notification, foreground revalidation, and owner-run manual stale-response checks; no-store remains on learning responses.
- [Completed quota change and baseline specs diverge] → During later archive, preserve its atomic-save/error behavior and reconcile the older global-quota delta so it cannot overwrite this account-scoped contract.

## Migration Plan

1. Back up PostgreSQL and have the owner verify real Google sign-in setup; document legacy data behavior and current limits. Prepare migration tests from both empty and populated schemas.
2. Stop application instances and in-flight learning work, apply the new Flyway migration, then deploy the ownership-enforcing backend and frontend together. Do not amend V1 or V2.
3. Confirm authentication-disabled mode stays locked, anonymous endpoints return 401, and two persisted accounts have isolated history, audio, quota, and retries. Verify persistence and ten-account registration behavior after restart.
4. Roll back application code only to a compatible ownership-enforcing build. If unavailable, keep learning endpoints offline while restoring a safe build; preserve database backups and never restore anonymous serving over owned data.


## Verification Strategy

Per the owner's instruction for this change, the agent performs backend testing only; a frontend compilation check is allowed, but no UI testing, browser automation, Playwright subagent, or screenshot capture is performed. The owner handles all UI and real-provider UAT, including session transitions, stale rendering, cross-tab logout, playback, accessibility, responsive layout, and themes. Deliver these as an unchecked manual checklist and do not claim UI verification from backend results.

Reuse the existing MockMvc/Spring Security and mock OIDC flow patterns in AuthApiTests and OidcFlowTests. Persist distinct test accounts through AccountService using fake Google subjects in an isolated test PostgreSQL database. Authenticate test requests with matching mock OIDC principals/sessions while exercising real security filters, CSRF checks, account resolution, repositories, and transactions. Mock dialogue/speech providers for deterministic responses and provider-call assertions. Keep all mock identity/provider setup test-only; no production bypass or real Google credentials are needed.

Cover registration persistence/uniqueness and the ten-account cap, anonymous and missing-account denial, independent quota exhaustion and resets, concurrent final-slot admission, account-scoped retries, owner-only history/audio, rollback, legacy data migration, and retained-storage restart behavior. Backend session tests verify denial after logout/expiry and owner attribution of admitted work; they cannot establish that the browser clears displayed content correctly.
