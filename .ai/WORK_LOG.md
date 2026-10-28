# Work Log

## Current state

<!-- One short paragraph: active task, next iteration, anything blocked. Read this first when resuming. -->

Task `R: Survey 1 cleanup` active. P1.1 done; next P1.2 (`onModelPicked` in a coroutine, `Handler`/`Looper` out).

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

### 2026-10-28 — P1.1 — `refreshModelState` in a coroutine
- Outcome: done
- Files changed:
    - `app/src/main/java/org/y20k/voxscribe/SettingsFragment.kt`
- Notes: `viewLifecycleOwner.lifecycleScope` + `withContext(Dispatchers.IO)` (pattern of `VoiceInputService`); cancelled in `onDestroyView` with the banner views, so the `isAdded` check went. `lifecycleScope` comes transitively via `activity-ktx`, no new dependency. `mainHandler` stays until P1.2. Emulator: valid → no banner; unreadable → banner + "missing or invalid" summary; restored → no banner. Plan's rename test doesn't work: the Downloads URI (`msf:<id>`) follows the MediaStore row through rename and move. Used a stored URI with a missing id (`msf:99999`, debug prefs via `run-as`, cold start) instead.
