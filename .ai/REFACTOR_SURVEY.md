# Refactor survey — Voxscribe
- Surveyed through: 3226949
- Current:

## Packages

| Package | Status |
|---------|--------|

## Candidates

| ID | Location | Smell | Cause | Risk | Verify | Status |
|----|----------|-------|-------|------|--------|--------|
| S1 | `VoiceInputService.onCreateInputView` | Overlong function (~140 lines): wires every control inline | Each new key/gesture added its listener inline (`46f7dc0` backspace, `c8d733b` space popup, `6adb32d` swipe, `5f3b34e` double tap) | Medium | Every panel control: mic hold, space tap + hold popup, backspace tap + hold, swipe, double tap, settings/keyboard buttons, language switch | planned (R: Survey 1 cleanup) |
| S2 | `VoiceInputService` — 10 functions | Plumbing at call sites: `if (!::layoutHolder.isInitialized) return` repeated | Guard copied into each new UI function since `4066add` instead of one owner | Medium | Force-stop app, open a field (IME cold start); switch fields; rotate mid-panel | planned (R: Survey 1 cleanup) |
| S3 | `VoiceInputService`, `WhisperBridge`, `SettingsFragment` (`onModelPicked`, `queryDisplayName`), `PermissionActivity.onCreate`, `ModelHelper.openModelFileDescriptor`, `RecorderHelper.start` | Convention drift: early `return`, guard clauses included (~45; overlaps S2) | Code predates the house rule | Medium | Full panel pass as S1, plus model load, transcribe, model pick (valid + invalid), permission request | planned (R: Survey 1 cleanup) |
| S4 | `SettingsFragment.refreshModelState`, `onModelPicked` | Same job solved differently: raw `Thread` + `Handler` where the app uses coroutines (`VoiceInputService.refreshModelState` runs the same check) | Written in P3 (`306f522`, `c640a6b`) before coroutines arrived in P6.2 (`e5d995b`) | Low | Settings: valid model → no banner; deleted model → banner; pick non-model → toast, old model kept; pick valid → summary updates | planned (R: Survey 1 cleanup) |
| S7 | `InputViewLayoutHolder.modelWarningView` / `modelWarningText` (+ ids in `input_view.xml`) | Naming: the banner carries the permission warning too, but is named for the model | Named for the model in P4 (`6f1d49c`); `36e71df` reused it for the permission state | Low | Panel without mic permission → banner text + tap opens grant; with permission, no model → model banner + tap opens settings | planned (R: Survey 1 cleanup) |

## Rejected

- `SettingsFragment` microphone row, `PermissionActivity.openAppSettings` — Duplication: same App-info intent built twice; rejected: two short copies, not worth a shared home (2026-10-28)
- `MainActivity.onCreate`, `VoiceInputService.onCreateInputView` — Duplication: identical system-bar insets listener; rejected: two short copies, not worth a shared home (2026-10-28)

## Notes
