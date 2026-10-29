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
| P3    | One owner for the panel guard | S2: the `if (!::layoutHolder.isInitialized) return` copied into 11 functions of `VoiceInputService` (9 early returns, 2 inline) gets exactly one place. | P2 |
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

#### Phase P2 — Split `onCreateInputView`

Each iteration moves one group of control wiring out of `onCreateInputView` into its own `setup…()` function (naming as Transistor's `setupController` / `setupPlaybackControls`). Code and comments move unchanged; calls keep today's order. The opening steps (`abandonRecording`, `resetCursorSwipe`, `layoutHolder`, `inputViewThemeSignature`) and the banner comment ("tap action set per state") stay in `onCreateInputView`.

| ID | Goal | Allowed files | Acceptance criteria (short) |
|----|------|---------------|-----------------------------|
| P2.1 | Insets, panel buttons, language-switcher listener out | `VoiceInputService.kt` | Bars padding, settings/keyboard buttons, language switch unchanged |
| P2.2 | Space bar (incl. punctuation popup) and backspace out | `VoiceInputService.kt` | Space tap/hold/popup, backspace tap/hold unchanged |
| P2.3 | Push-to-talk mic out | `VoiceInputService.kt` | Mic hold/release, no-permission tap unchanged |
| P2.4 | Panel gestures out; `onCreateInputView` only calls in order | `VoiceInputService.kt` | Swipe, double tap, gestures-off unchanged; no listener left in `onCreateInputView` |

- [x] **P2.1 — Insets, panel buttons and the language-switcher listener get their own functions**
    - Allowed files:
        - `app/src/main/java/org/y20k/voxscribe/VoiceInputService.kt`
    - Acceptance criteria:
        - `setupWindowInsets()` (insets listener + attach listener), `setupPanelButtons()` (settings, keyboard), `setupLanguageSwitcherListener()` (button-checked listener) — called from `onCreateInputView` at the old position.
        - Emulator: panel content sits above the navigation bar, also after a theme change in settings (rebuilt panel).
        - Emulator: settings button opens settings; keyboard button switches back to the previous keyboard.
        - Emulator: favourite-languages mode — tap DE, dictate → the active language follows the tap.

- [x] **P2.2 — Space bar and backspace get their own functions**
    - Allowed files:
        - `app/src/main/java/org/y20k/voxscribe/VoiceInputService.kt`
    - Acceptance criteria:
        - `setupSpaceBar()` (`punctuationKeys` list + click, long-click, touch listeners), `setupBackspace()` (click, long-click, touch listeners).
        - Emulator: space tap → space; hold → popup, slide to "?" and release → "?"; release without a selection → nothing typed.
        - Emulator: backspace tap → one character deleted; hold → word by word until release.

- [x] **P2.3 — The push-to-talk mic gets its own function**
    - Allowed files:
        - `app/src/main/java/org/y20k/voxscribe/VoiceInputService.kt`
    - Acceptance criteria:
        - `setupRecordButton()` holds the mic's touch listener.
        - Emulator: hold → recording state; release → transcription or no-speech feedback.
        - Emulator: without the permission, a tap opens the grant flow.

- [x] **P2.4 — Panel gestures get their own function; `onCreateInputView` only calls in order**
    - Allowed files:
        - `app/src/main/java/org/y20k/voxscribe/VoiceInputService.kt`
    - Acceptance criteria:
        - `setupPanelGestures()` holds the root touch listener; `onCreateInputView` keeps only the opening steps, the banner comment, the `setup…()` calls in today's order and the `return`.
        - Emulator: horizontal swipe on the panel background moves the cursor; double tap inserts a line break; gestures off in settings → neither.
        - Emulator: a swipe started on a control (mic, space, backspace) does not move the cursor.

#### Phase P3 — One owner for the panel guard

One small private function owns the `layoutHolder` check and runs a block only once the panel exists. The 9 early-return functions move their whole body under it unchanged; `hideNoSpeechFeedback` and `hidePunctuationRow` move only their view line — their cleanup keeps running without a panel. Everything the guard skips today stays skipped (incl. `transcribing` in `showBusyState`, favourites and `activeLanguageCode` in `configureLanguageSwitcher`, the model check in `refreshModelState`). Early returns left inside `configureLanguageSwitcher` and `refreshModelState` are P4's.

| ID | Goal | Allowed files | Acceptance criteria (short) |
|----|------|---------------|-----------------------------|
| P3.1 | Guard function exists; recording, busy and no-speech functions use it | `VoiceInputService.kt` | Hold/release, busy state, "Nothing recognized" unchanged; cold start unchanged |
| P3.2 | Punctuation popup and language switcher use it | `VoiceInputService.kt` | Popup show/hide, language labels and choice across show/hide unchanged |
| P3.3 | Banner and mic state use it; no `isInitialized` check left outside it | `VoiceInputService.kt` | Permission banner, model banner, mic enabled state unchanged; rotation mid-panel unchanged |

- [x] **P3.1 — The guard function exists; recording, busy and no-speech functions use it**
    - Allowed files:
        - `app/src/main/java/org/y20k/voxscribe/VoiceInputService.kt`
    - Acceptance criteria:
        - `showRecordingState`, `showBusyState`, `showNoSpeechFeedback` and the view line of `hideNoSpeechFeedback` run under the guard function; no own `isInitialized` check left in them.
        - Emulator: cold start (force-stop the app, open a field) → panel shows, no crash.
        - Emulator: hold the mic → recording state; release → busy state, then "Nothing recognized", which auto-hides.
        - Emulator: switch fields while "Nothing recognized" shows → the hint is gone in the new field.

- [x] **P3.2 — Punctuation popup and language switcher use the guard function**
    - Allowed files:
        - `app/src/main/java/org/y20k/voxscribe/VoiceInputService.kt`
    - Acceptance criteria:
        - `showPunctuationRow`, the view line of `hidePunctuationRow` and `configureLanguageSwitcher` run under the guard function.
        - Emulator: hold space → popup; release → hidden; leave the field while holding → hidden.
        - Emulator: favourite-languages mode → labels follow settings, DE stays checked across hide/show; auto mode → switcher hidden.

- [x] **P3.3 — Banner and mic state use the guard function; no other `isInitialized` check left**
    - Allowed files:
        - `app/src/main/java/org/y20k/voxscribe/VoiceInputService.kt`
    - Acceptance criteria:
        - `refreshPermissionState`, `refreshModelState`, `applyRecordButtonState` and `showModelWarning` run under the guard function; the guard function holds the file's only `isInitialized` check.
        - Emulator: no permission → permission banner, mic disabled; permission + unusable model (`msf:99999` in the debug prefs) → model banner, mic disabled; valid model → no banner, mic enabled.
        - Emulator: rotate with the panel shown → rebuilt panel with the right banner and mic state.

#### Phase P4 — `VoiceInputService` without early returns

25 mid-function exits in 14 functions become `if` / `else if`: 18 `if (…) return`, 5 `?: return` null guards (they count — y20k), and P3's leftover `return@withPanel` ×2 and `return@launch`. Value returns at function end and listener `true` / `false` results stay. Grouped by panel feature, one emulator pass each. Not drivable — the diff alone shows them unchanged: a permission revoke during the off-main model check, a missing input connection in `commitPunctuation` / `deletePreviousWord`, "nothing to switch to" in `switchBackToKeyboard`.

| ID | Goal | Allowed files | Acceptance criteria (short) |
|----|------|---------------|-----------------------------|
| P4.1 | Language switcher and model check without exits | `VoiceInputService.kt` | Switcher modes, permission/model banner, mic state unchanged |
| P4.2 | Recording and transcription functions without exits | `VoiceInputService.kt` | Hold/release, cap, rotation mid-hold, dictation unchanged |
| P4.3 | Space popup and backspace functions without exits | `VoiceInputService.kt` | Popup select/cancel, word delete unchanged |
| P4.4 | Gesture, keyboard-switch and nav-bar functions without exits; none left in the file | `VoiceInputService.kt` | Swipe, double tap, keyboard button, nav-bar tint unchanged |

- [x] **P4.1 — `configureLanguageSwitcher` and `refreshModelState` without exits**
    - Allowed files:
        - `app/src/main/java/org/y20k/voxscribe/VoiceInputService.kt`
    - Acceptance criteria:
        - No `return@withPanel` or `return@launch` left; nothing the guard skips today starts running.
        - Emulator: auto mode → switcher hidden; favourite mode → labels follow settings, DE stays checked across hide/show.
        - Emulator: no permission → permission banner, mic greyed; permission + `msf:99999` → model banner, mic greyed; valid model → no banner, mic enabled.

- [x] **P4.2 — Recording and transcription functions without exits**
    - Allowed files:
        - `app/src/main/java/org/y20k/voxscribe/VoiceInputService.kt`
    - Acceptance criteria:
        - No mid-function `return` left in `stopRecording`, `abandonRecording`, `resolveTranscriptionLanguage`, `commitTranscript`.
        - Emulator: hold → recording state; release → busy state, then "Nothing recognized".
        - Emulator: hold past the 30 s cap, release afterwards → one transcription, no second stop, no crash; rotate mid-hold → fresh panel without recording indicator, system mic indicator off.
        - (phone) DE mode → German text plus trailing space; auto mode → language detected.

- [x] **P4.3 — Space popup and backspace functions without exits**
    - Allowed files:
        - `app/src/main/java/org/y20k/voxscribe/VoiceInputService.kt`
    - Acceptance criteria:
        - No mid-function `return` left in `punctuationKeyAt`, `selectPunctuationKey`, `commitPunctuation`, `deletePreviousWord`.
        - Emulator: hold space, slide to "?" → `hello? `; release in place or above the popup band → nothing typed.
        - Emulator: hold backspace in `one two three` → word by word to an empty field, no stray space, then stops.

- [x] **P4.4 — Gesture, keyboard-switch and nav-bar functions without exits; none left in the file**
    - Allowed files:
        - `app/src/main/java/org/y20k/voxscribe/VoiceInputService.kt`
    - Acceptance criteria:
        - No mid-function `return` left in `stepCursorOnSwipe`, `insertLineBreak`, `switchBackToKeyboard`, `applyNavigationBarAppearance` — nor anywhere in the file (value returns at function end and listener results only).
        - Emulator: horizontal swipe → cursor moves; mostly vertical drag or a swipe started on a control → no move.
        - Emulator: double tap in Messages (multi-line) → line break; in Settings search (single-line) → nothing.
        - Emulator: keyboard button → back to Gboard; light theme → dark nav-bar icons.

#### Phase P5 — Remaining files without early returns

11 mid-function exits in 6 functions become `if` / `else`: `WhisperBridge` 5 (`return@withContext`), `RecorderHelper.start` 3, one each in `ModelHelper.openModelFileDescriptor`, `SettingsFragment.queryDisplayName` (non-local `return` out of `use`) and `PermissionActivity.onCreate`. `onModelPicked`'s exit went in P1. Value returns at function end stay; so does the loop `break` in `ModelHelper.readModelState` — it ends a loop, not the function (y20k). Not drivable — the diff alone shows them unchanged: empty stored URI in `ensureModelLoaded`, native transcribe failure, `AudioRecord` buffer-size / init failure, `start()` while already recording.

| ID | Goal | Allowed files | Acceptance criteria (short) |
|----|------|---------------|-----------------------------|
| P5.1 | Model load and transcription without exits | `WhisperBridge.kt`, `ModelHelper.kt` | Load, reuse, unreadable model, dictation unchanged |
| P5.2 | Recorder start without exits | `RecorderHelper.kt` | Hold/release, repeated recordings unchanged |
| P5.3 | Settings name lookup and permission launch without exits; none left in the P5 files | `SettingsFragment.kt`, `PermissionActivity.kt` | Model summary, grant flow, rotation unchanged |

- [x] **P5.1 — `ensureModelLoaded`, `transcribe` and `openModelFileDescriptor` without exits**
    - Allowed files:
        - `app/src/main/java/org/y20k/voxscribe/WhisperBridge.kt`
        - `app/src/main/java/org/y20k/voxscribe/helpers/ModelHelper.kt`
    - Acceptance criteria:
        - No `return@withContext` left in `WhisperBridge`, no mid-function `return` in `openModelFileDescriptor`; log messages and `releaseContext()` order unchanged.
        - Emulator: first dictation logs a model load, the second "Reusing the loaded model."
        - Emulator: stored model `msf:99999` → model banner, mic greyed, no crash; valid model restored → dictation works.
        - (phone) Dictation returns text; a silent clip → "Nothing recognized".

- [x] **P5.2 — `RecorderHelper.start` without exits**
    - Allowed files:
        - `app/src/main/java/org/y20k/voxscribe/helpers/RecorderHelper.kt`
    - Acceptance criteria:
        - No mid-function `return` left in `start()`; it returns `true` / `false` in the same cases, and `record.release()` still runs on init failure.
        - Emulator: hold → recording state, release → busy → result; three holds in a row → three transcriptions, system mic indicator off afterwards.
        - Emulator: hold past the 30 s cap → one transcription, no crash.

- [ ] **P5.3 — `queryDisplayName` and `PermissionActivity.onCreate` without exits; none left in the P5 files**
    - Allowed files:
        - `app/src/main/java/org/y20k/voxscribe/SettingsFragment.kt`
        - `app/src/main/java/org/y20k/voxscribe/PermissionActivity.kt`
    - Acceptance criteria:
        - No mid-function `return` left in either function — nor anywhere in the five P5 files (value returns at function end only).
        - Emulator: pick a non-model file (APK) → toast; pick the valid model → summary shows its file name.
        - Emulator: permission revoked, banner tapped → system dialog; rotate while it is open → still one dialog; grant → panel enabled.
        - Emulator: permission already granted, `PermissionActivity` launched → closes at once.

---

## Archive

_None._
