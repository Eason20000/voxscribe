# Work Log

## Current state

<!-- One short paragraph: active task, next iteration, anything blocked. Read this first when resuming. -->

_None yet._

## Open issues

<!-- Things noticed but out of scope, blockers, questions for future you. -->

- 2026-10-28 — Swallowed mic press: a DOWN queued before `stopRecording`'s posted `stop()` runs hits `RecorderHelper.start()` while still "recording" → the held press records nothing. ~25 ms gap, adb-only so far. Fix = detach synchronously in `stopRecording`. Behaviour change, so out of `R: Survey 1 cleanup` — own `B:` task after P4.

## Decisions

<!--
- YYYY-MM-DD — <decision>. Why: <reason>. Alternatives considered: <if any>.
-->

- _None yet._

## History

<!--
Newest first.

### YYYY-MM-DD — <ID> — <short goal>
- Outcome: done / partial / blocked
- Files changed:
    - `path/to/file`
- Notes: decisions made, issues encountered, things to watch next time.
-->

_None yet._
