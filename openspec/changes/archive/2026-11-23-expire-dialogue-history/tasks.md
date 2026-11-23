# Tasks

## 1. Scheduled history and audio cleanup

- [x] 1.1 Add transactional cutoff-based history deletion coordinated with saves and after-commit eviction; verify boundary, newer records, rollback, and concurrent saves with deterministic clock tests.
- [x] 1.2 Enable hourly scheduling and retry after failures; verify scheduling and subsequent successful cleanup with controlled time.
- [ ] 1.3 Reuse audio eviction and periodic managed-cache reconciliation; verify pending generation, rollback, inaccessible expired audio, failed deletion retry, and cache confinement.

## 2. History page notice

- [ ] 2.1 Render accessible per-record estimated remaining time from validated creation timestamps, refresh it each minute, and explain earlier eviction; verify rounding, deadline, clock skew, and existing history states.

The user manually confirmed that the deletion notice exists. Playwright MCP browser testing is not required for this change. The remaining notice behavior in task 2.1 has not yet been verified.
