# Proposal

## Why

History has no age-based cleanup, and users cannot see when a saved dialogue is due to be removed. Automatic expiry and a clear countdown make the retention policy visible and limit stale data.

## What Changes

- Schedule cleanup of dialogues at least seven elapsed days old and their associated cached audio.
- Show the remaining time for each dialogue on the history page, with a clear notice that restart or the ten-record limit can remove it earlier.
- Preserve in-memory history, the existing ten-record cap, and audio lifecycle safeguards. Seven days is an upper age limit, not a guaranteed retention period.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `dialogue-history`: Add scheduled age-based expiry and per-record retention notices.
- `dialogue-audio`: Ensure age-based expiry removes associated audio safely.

## Impact

History transactions and scheduling, audio cache lifecycle, history list UI, and their tests are affected. The existing history summary timestamp can support the notice; no persistent database or new service is proposed.
