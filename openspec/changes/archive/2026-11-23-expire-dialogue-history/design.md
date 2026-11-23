# Design

## Context

History uses in-memory H2 with a ten-record cap. `HistoryService` coordinates writes and audio publication with a lifecycle lock and notifies audio eviction listeners after commit. The Vue history list already receives `createdTime`; cached WAV and temporary files are managed by `AudioCache`.

## Goals / Non-Goals

**Goals:** Reuse the existing lifecycle coordination and communicate the age deadline accurately enough for users to plan.

**Non-Goals:** Persistent history, guaranteed seven-day retention, user accounts, and manual deletion are outside this change.

## Decisions

- Run a Spring scheduled cleanup hourly, using an injectable UTC clock and one cutoff per run. Seven days means 168 elapsed hours, independent of local calendar changes. A daily job was considered but leaves expired data longer.
- Under the existing lifecycle lock, delete matching records in a transaction and obtain their UUIDs; notify existing audio eviction listeners only after successful commit. This preserves the audio publication race protection and rollback semantics. A standalone filesystem sweep alone cannot establish whether a history transaction committed.
- Reconcile managed orphan files on later scheduled runs as well as startup, including when no records were newly deleted. Log failures safely and retry; never traverse outside the managed cache. Do not hold the lifecycle lock during provider calls.
- Use the existing summary `createdTime` for the deadline and browser time for display, refreshing at least every minute. Validate timestamps before rendering, handle clock skew without negative counts, and clean up the timer on page teardown. A new API field is unnecessary for a fixed policy; client clock differences can affect the displayed estimate.
- The deadline is eligibility for the next cleanup, not an exact deletion instant. Keep the existing ten-record and shutdown notice alongside it.

## Risks / Trade-offs

- [Browser clock differs from server] → Describe the countdown as an estimate; server time determines cleanup.
- [File deletion fails after database commit] → Deny access through record checks and retry managed-file reconciliation on later runs.
- [Cleanup races with save or audio work] → Share the existing lifecycle lock and transaction boundary; test pending audio and rollback.

## Migration Plan

No data migration is needed for in-memory history. Deploy with scheduling enabled; rollback removes the scheduler and notice but cannot restore records already deleted.
