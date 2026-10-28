# WORK_PLAN — Voxscribe

<!-- Closed tasks are removed, not kept: they live in the git history of this file. -->

---

## R: Survey 1 cleanup

Accepted candidates S1–S4, S7 from `.ai/REFACTOR_SURVEY.md` (surveyed through `3226949`).

### Phases

| Phase | Name | Description | Depends on |
|-------|------|-------------|------------|
| P1    | Small cleanups | S4: `SettingsFragment.refreshModelState` / `onModelPicked` from `Thread` + `Handler` to coroutines. S7: rename the `modelWarning*` banner, which also carries the permission warning (`InputViewLayoutHolder`, `input_view.xml`, call sites). | — |
| P2    | Split `onCreateInputView` | S1: one function per control group; `onCreateInputView` only calls them in order. | P1 |
| P3    | One owner for the panel guard | S2: the `if (!::layoutHolder.isInitialized) return` copied into 9 functions of `VoiceInputService` gets exactly one place. | P2 |
| P4    | `VoiceInputService` without early returns | S3, part 1: remaining mid-function `return`s in `VoiceInputService` become `if` / `else if`. | P3 |
| P5    | Remaining files without early returns | S3, part 2: `WhisperBridge`, `SettingsFragment`, `PermissionActivity`, `ModelHelper`, `RecorderHelper`. | P1, P4 |

### Notes and risks

- Order shrinks each next phase: S7 renames before S1 moves code; S1 creates the functions S2 cleans; S2 removes 9 early returns before S3; S4 replaces `onModelPicked` before S3 touches it.
- S3 is split in two: `VoiceInputService` alone would not fit 5 iterations together with the other files.
- Each iteration takes its candidate's Verify column from the survey as emulator checklist; behaviour stays identical (panel, settings, model pick, permission flow).
- Touch-listener `true`/`false` results are return values, not early returns — only mid-function exits change.
- Out of scope: swallowed mic press (behaviour change) — work log, Open issues; `B:` task after P4.

### Iterations

#### Phase P1 — Small cleanups

- [x] **P1.1 — `refreshModelState` checks the model in a coroutine instead of `Thread` + `Handler`**
    - Allowed files:
        - `app/src/main/java/org/y20k/voxscribe/SettingsFragment.kt`
    - Acceptance criteria:
        - `refreshModelState` uses neither `Thread` nor `mainHandler`; the check runs off the main thread, the result applies only while the fragment is attached.
        - Emulator: valid model → no banner, summary names the file.
        - Emulator: model file renamed in Downloads (renamed back afterwards) → on return, "unreadable" banner and "invalid" summary.

- [x] **P1.2 — `onModelPicked` validates in a coroutine; `Handler` / `Looper` leave the fragment**
    - Allowed files:
        - `app/src/main/java/org/y20k/voxscribe/SettingsFragment.kt`
    - Acceptance criteria:
        - `onModelPicked` uses neither `Thread` nor `mainHandler`; `mainHandler` and the `Handler` / `Looper` imports are gone.
        - Emulator: picking a non-model file (e.g. an APK in Downloads) → toast, previous model stays selected.
        - Emulator: picking the valid model → summary updates, no banner.

- [x] **P1.3 — The panel banner gets a neutral name: `warningBanner` / `warningText`, ids `warning_banner`, `warning_icon`, `warning_text`**
    - Allowed files:
        - `app/src/main/java/org/y20k/voxscribe/ui/InputViewLayoutHolder.kt`
        - `app/src/main/res/layout/input_view.xml`
        - `app/src/main/java/org/y20k/voxscribe/VoiceInputService.kt`
    - Acceptance criteria:
        - No `modelWarningView` / `modelWarningText` and no `model_warning_*` id left in the panel; the settings banner (`activity_main.xml`) and the string `input_view_model_warning` stay — both are about the model.
        - Emulator: no mic permission → banner shows the permission text, tap opens the grant flow.
        - Emulator: permission but no usable model → model text, tap opens settings; valid model → no banner.

---

## Archive

_None._
