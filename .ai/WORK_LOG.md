# Work Log

## Current state

<!-- One short paragraph: active task, next iteration, anything blocked. Read this first when resuming. -->

Task F: Speech check (formerly Speech gate), re-planned 2026-12-19. Phases P1 (`e79a8d1`, `26a046c`) and P2 (`20b9e0f`) done. Its P3 waits for task F: User dictionary (P4 decides whether Silero stays). Active: F: User dictionary, phases P1 (`3dc7261`, `439ec03`, `9d16175`) and P2 (`8e0f1bf`, `4286faf`, `c203c2f`, `401e400`) done. P3 (`e0ff6ba`, `3046b43`) done. Next: plan its P4 — needs 5 to 10 words y20k really dictates, ideally with a recording.

## Open issues

<!-- Things noticed but out of scope, blockers, questions for future you. -->

- Speech check time on the phone not measured (~5 s and ~30 s clips) — for the dictionary task, where the check starts to matter.
- On a 320 dp wide screen at 200 % font size the mic button gets so wide that the space and backspace keys are partly cut off (seen in P3.1, older than it).
- "Edit" not checked on the phone with y20k's editor (P3.2) — together with P4's phone tests.

## Decisions

<!--
- YYYY-MM-DD — <decision>. Why: <reason>. Alternatives considered: <if any>.
-->

- 2026-12-21 — "Edit" uses `ACTION_EDIT` only, without the `ACTION_VIEW` fallback (P3.2, y20k). Why: `VIEW` also reaches apps that only show the file (Chrome, HTML Viewer) or import a copy (Fossify Notes) — the edit is lost without a word; its only gain was Material Files. Alternatives considered: the fallback decided on 2026-12-20; no "Edit" at all; editing inside Voxscribe (idea file, later).
- 2026-12-20 — No panel hint when a word list is only cut, just when it isn't used at all (P3.1, y20k). Why: the list still works, settings explains it, a hint after every dictation would nag. Alternatives considered: warn for both.
- 2026-12-20 — "Edit" goes into the word list dialog, not into a row of its own (P3.2, y20k). Why: the dialog exists since P1.3; no extra row or icon, nothing to show or hide. Alternatives considered: the "Edit word list" row decided on 2026-12-19.
- 2026-12-20 — The editor is opened with `ACTION_EDIT`, with `ACTION_VIEW` as fallback (P3.2, y20k). Why: without an editor Chrome and HTML Viewer answer `VIEW` but can't edit, nothing answers `EDIT`; some apps only take `VIEW`. Alternatives considered: `VIEW` only, as decided on 2026-12-19.
- 2026-12-20 — Word list limit: the finished prompt takes at most 500 bytes UTF-8, checked in settings; dictation counts tokens and drops entries from the bottom (P2, y20k). Why: 600 characters overflow Whisper's 223 tokens with every list measured, and whisper.cpp then drops the first entries, the opposite of what settings says. Alternatives considered: exact count in settings (needs the loaded model or a copy of Whisper's tokenizer); no limit, as FUTO and VoiceInk do.
- 2026-12-20 — If the speech check fails, dictation runs without the word list (P2.3, y20k). Why: the worst case is a misspelled name, not an invented word. Alternatives considered: use the list anyway.
- 2026-12-20 — A word list that is too long overall is used up to the limit, not rejected (y20k). Why: one character too many would switch off the whole list. Alternatives considered: reject it, as decided on 2026-12-19; correct the transcript afterwards, which allows large lists but can change correct words.
- 2026-12-20 — The app says "Custom words" / "Word list file", not "dictionary" (y20k). Why: "dictionary" suggests a huge file, Whisper's prompt holds 224 tokens. Code names stay `Dictionary…`. Alternatives considered: rename the code too.
- 2026-12-19 — The next release ships with the user dictionary (y20k). Why: the bundled VAD model is only of use with it. Alternatives considered: release earlier and take the model out first.
- 2026-12-19 — The speech check does not decide whether Whisper runs, only whether it gets the dictionary prompt (P2.1 dropped). Why: at threshold 0.5 the check rejects whispered speech (peak 0.21) that Whisper still transcribes; a missed clip then costs the prompt, not the text. Alternatives considered: gate with threshold 0.15 (fabric noise peaks at 0.096, the weakest whispered piece at 0.14 — one noise recording only); no check at all (a word list turns some silent clips into "Zwei").
- 2026-12-19 — Speech check: minimum speech length 100 ms instead of whisper's 250 ms (P1.2). Why: 250 ms missed "Ab" in both recordings; 150 ms only just catches it, speechless clips stay at 0 segments even at 50 ms. Alternatives considered: 150 ms, 200 ms.
- 2026-10-29 — `?: return` null guards count as early returns (P4, P5). Why: house rule and survey S3 include guard clauses. Alternatives considered: keep them as idiomatic Kotlin with an exception note.
- 2026-10-29 — Loop `break`s are not early returns (P5: `ModelHelper.readModelState`). Why: they end a loop, not the function. Alternatives considered: rewrite the header read loop with a condition.

## History

<!--
Newest first.

### YYYY-MM-DD — <ID> — <short goal>
- Outcome: done / partial / blocked
- Files changed:
    - `path/to/file`
- Notes: decisions made, issues encountered, things to watch next time.
-->

### 2026-12-21 — Phase P3 (User dictionary) complete
- Outcome: done
- Summary: the panel says when the word list isn't used, and "Edit" in the word list dialog opens the list in a text editor.
- Open issues carried forward: phone and release build not tested, "Edit" with y20k's editor included → P4.

### 2026-12-21 — P3.2 (User dictionary) — The word list can be opened in an editor from settings
- Outcome: done (`3046b43`)
- Files changed:
    - `app/src/main/java/org/y20k/voxscribe/SettingsFragment.kt`
    - `app/src/main/res/values/strings.xml`
- Notes: `editDictionary` reads the file first: gone → its fault message and the row follows, otherwise `ACTION_EDIT` as `text/plain`. Write access is passed on only if Voxscribe holds it, otherwise `startActivity` throws. The final version (`EDIT` only, new message for "no editor") was built but not run again (y20k); everything below was tested with the `VIEW` fallback still in. Emulator, one editor at a time: Markor 2026.10.0 (`EDIT`) → writes back on leaving; Editor 1.98 (`EDIT`) → writes back with Save; Material Files 1.7.5 (`VIEW`) → writes back with Save; Fossify Notes 1.7.0 (`VIEW`) → imports a copy, the list stays unchanged. Markor and Editor ask for storage permission first; without it Editor shows an empty "Untitled.txt". Markor: faulty list opened and repaired, row follows; two words added, recorded clip through a throwaway build → "ZikB2MQTT" becomes "Zigbee2MQTT". Read-only access (throwaway build) → Material Files reports the error on saving, file unchanged. No app at all → message. A file deleted and created again counts as a new one and must be picked again. A short list without "Claude" in it turned "Claude" into "Clawed" → P4. Crash buffer empty. Restored: Gboard default, debug IME disabled, prefs identical, editors, model and clips removed. Not tested: phone, release build.
- Brief: "Edit" hands the word list to a text editor (`ACTION_EDIT`); Voxscribe itself never writes the file.

### 2026-12-21 — P3.1 (User dictionary) — The panel says when the word list isn't used
- Outcome: done (`e0ff6ba`)
- Files changed:
    - `app/src/main/java/org/y20k/voxscribe/VoiceInputService.kt`
    - `app/src/main/java/org/y20k/voxscribe/ui/InputViewLayoutHolder.kt`
    - `app/src/main/res/layout/input_view.xml`
    - `app/src/main/res/values/strings.xml`
- Notes: `showFeedback` serves both hints in one slot; the new one stays 3 s ("Nothing recognized" 1.5 s) and only shows if text was committed. Layout and holder were added to the allowed files (y20k): with automatic language detection the hint ran into the settings and keyboard icons at 200 % font size. It now fills the space between the buttons and shrinks to fit; the minimum size is in dp, in sp it grows with the font and cut off a long text. View renamed `noSpeechText` → `feedbackText`. Emulator, `ggml-base-q5_1.bin`, recorded clips through a throwaway build: line too long (twice), deleted file → text committed, hint, gone after 3 s; repaired without restarting the keyboard, cut list (29 of 49), good list, no list → no hint; silent clip with a faulty list → only "Nothing recognized"; mic pressed after a hinted dictation → countdown only. Layout: English, German and an 81-character French text at 100 % and 200 %, with and without the language switcher; 320 dp at 200 %, landscape → all fit. Real build: dictation with the silent mic, crash buffer empty. Restored: Gboard default, debug IME disabled, prefs identical, model and clips removed. Not tested: phone, release build.
- Brief: a faulty word list is reported in settings and, after each dictation, on the panel.

### 2026-12-20 — Phase P2 (User dictionary) complete
- Outcome: done
- Summary: dictation passes the word list to Whisper as a prompt when the speech check finds speech; the list is read fresh each time, limited to 500 bytes in settings and cut from the end to Whisper's 223 tokens.
- Open issues carried forward: phone and release build not tested; the list can spoil single words (P2.2, P2.3) → P4.

### 2026-12-20 — P2.4 (User dictionary) — A list that still overflows loses entries from the bottom, never the top
- Outcome: done (`401e400`)
- Files changed:
    - `app/src/main/cpp/whisper_jni.cpp`
    - `app/src/main/java/org/y20k/voxscribe/WhisperBridge.kt`
- Notes: `nativeFitsPrompt` tokenizes the prompt with the loaded model and compares it with half the text context less one marker token (223); `fitWords` drops entries from the end until it fits. `whisper_token_count` not used, it logs an error on every call. Emulator, `ggml-base-q5_1.bin`, recorded clips through a throwaway build with `WHISPER_DEBUG`, which prints the prompt really used: test words + codes (44 entries, 496 bytes) untrimmed → 223 tokens, starts mid-code, target words wrong; trimmed → 32 entries, 221 tokens, target words right; codes only → 30 of 45, 222 tokens; test words + ordinary names (48 entries, 498 bytes) → all, 182 tokens, target words right; rare characters → 16 of 30, 220 tokens; `dictionary-ct3003.txt` → 9 of 9, 46 tokens, transcripts as in P2.2; no speech → no prompt. At most 7 ms. Settings doesn't show this trimming (decision 2026-12-20). Real build: dictation with the silent mic only, function exported, no prompt logging. Crash buffer empty. Restored: Gboard default, debug IME disabled, prefs identical, base model and clips removed. Not tested: phone, release build.
- Brief: the prompt is cut to Whisper's token limit in `WhisperBridge`, entries from the top win.

### 2026-12-20 — P2.3 (User dictionary) — Clips without speech are transcribed without the list
- Outcome: done (`c203c2f`)
- Files changed:
    - `app/src/main/java/org/y20k/voxscribe/WhisperBridge.kt`
- Notes: `logSpeechCheck` became `hasSpeech`, also false if the check fails or its model isn't loaded; without speech the prompt stays empty. The log shows how many words went into the prompt, not which. Emulator, `ggml-base-q5_1.bin`, `dictionary-ct3003.txt`, recorded clips through a throwaway build: 10 clips without speech (digital zeros, room silence, fabric noise, pauses) → 0 of 9 words, no text, "Nothing recognized"; 4 sentence clips → 9 of 9, transcripts as in P2.2; 20 single words → 9 of 9 each; check forced to fail (22 clips) and broken speech model (2 clips) → 0 of 9, transcription runs. Single words with and without the list: one of two "Nein" → "9" (the other is "9." without it too), one "acht" → "8", "Yes." → "Yes", "Ab" wrong both ways → P4. Real build: dictation with the silent mic, crash buffer empty. Restored: Gboard default, debug IME disabled, prefs identical. Not tested: phone, release build.
- Brief: the speech check decides whether the word list goes into the prompt; without speech or without a working check it stays out.

### 2026-12-20 — P2.2 (User dictionary) — Dictation uses the word list
- Outcome: done (`4286faf`)
- Files changed:
    - `app/src/main/cpp/whisper_jni.cpp`
    - `app/src/main/java/org/y20k/voxscribe/WhisperBridge.kt`
    - `app/src/main/java/org/y20k/voxscribe/VoiceInputService.kt`
- Notes: `VoiceInputService.transcribe` reads the list for every dictation on the IO dispatcher and hands the entries to `WhisperBridge.transcribe`, which joins them; the JNI takes the prompt as UTF-8 bytes and sets `initial_prompt` (an empty one has no effect). No log filter needed: whisper.cpp's prompt output is compiled out without `WHISPER_DEBUG`; the app's own `Transcript:` line still logs what was dictated. Emulator, `ggml-base-q5_1.bin`, recorded clips through a throwaway build of the old and the new state: no list → 8 transcripts identical to the old state; `dictionary-ct3003.txt` → Zigbee, Zigbee2MQTT, Claude, MacBook right in German and English, control words right, also with auto-detection; list edited between two dictations → counts from the next one; 51-character entry and deleted file → as without a list; 500 bytes (48 entries, test words at the top) → target words right; umlauts, Cyrillic, emoji → no crash; no list word in the log outside the transcript line. The list can spoil words: "MCP-Protokoll" → "MCP-Protokol" with the full list, "Claude" → "Claud" in the English clip with only "Claude" or "Claude", "MacBook" in it (a closing full stop changes nothing, three entries are fine) → P4. Digital zeros with a list → an invented German sentence → P2.3. Real build: dictation with the silent mic, crash buffer empty. Restored: Gboard default, debug IME disabled, prefs identical. Not tested: phone, release build, a list on cloud storage (a slow provider delays the dictation).
- Brief: the word list goes to Whisper as `initial_prompt`, read fresh for every dictation.

### 2026-12-20 — P2.1 (User dictionary) — The limit in settings matches what Whisper can take
- Outcome: done (`8e0f1bf`)
- Files changed:
    - `app/src/main/java/org/y20k/voxscribe/helpers/DictionaryHelper.kt`
    - `app/src/main/java/org/y20k/voxscribe/Keys.kt`
- Notes: `checkEntries` counts UTF-8 bytes plus a separator before every entry but the first. The separator is a constant (`DICTIONARY_ENTRY_SEPARATOR`); P2.2 joins the prompt with it, so that the size counted is the size sent. The 50 characters per entry stay. Emulator: 500 bytes → all 12 entries, 501 → first 11 of 12 (479 without separators); 500 characters with one umlaut = 501 bytes → 11, 498 characters = 500 bytes → all 12; `dictionary-ct3003.txt` (111 bytes) → all 9; 51-character entry still rejected with its line; a list too long picked directly, then removed. Crash buffer empty, prefs identical. Not tested: phone, release build.
- Brief: none.

### 2026-12-20 — Phase P1 (User dictionary) complete
- Outcome: done
- Summary: a word list file can be picked, is checked on pick and on every return to settings, and can be removed; dictation is unchanged.
- Open issues carried forward: size limit provisional (600 characters without separators) → P2 measures it in tokens.

### 2026-12-20 — P1.3 (User dictionary) — The dictionary can be removed
- Outcome: done (`9d16175`)
- Files changed:
    - `app/src/main/java/org/y20k/voxscribe/SettingsFragment.kt`
    - `app/src/main/java/org/y20k/voxscribe/helpers/PreferencesHelper.kt`
    - `app/src/main/res/values/strings.xml`
- Notes: With a list selected, also a faulty one, the row opens a dialog (list of two actions + "Close"), without one the picker. No confirmation step: the file stays and can be picked again. `releaseFileAccess` is split off from `replaceFileAccess` and serves both. Emulator: Close → unchanged; choose another file → new list, old grant released; Remove → "No word list selected", grant released, model grant kept, file checksum unchanged; list whose file was deleted → removable, no grant left; a dictation with the silent mic afterwards transcribed, crash buffer empty. Not tested: phone, release build, rotation with the dialog open.
- Brief: none beyond P1.1 and P1.2.

### 2026-12-20 — P1.2 (User dictionary) — A faulty file is recognised and the reason shown
- Outcome: done (`439ec03`)
- Files changed:
    - `app/src/main/java/org/y20k/voxscribe/helpers/DictionaryHelper.kt`
    - `app/src/main/java/org/y20k/voxscribe/SettingsFragment.kt`
    - `app/src/main/java/org/y20k/voxscribe/Keys.kt`
    - `app/src/main/res/values/strings.xml`
- Notes: `DictionaryHelper.readDictionary` returns state, the entries that fit, the count of all entries and the faulty line's number. Only entries count towards the limits (50 each, 600 together without separators, provisional); at most 64 KB + 1 byte are read. Text = valid UTF-8 without zero bytes, so UTF-16 is rejected. Faulty pick → toast, previous list stays; stored file faulty → reason in the row; list too long → second line in the row, no toast (y20k). Emulator: byte order mark, CRLF, umlauts, comments → right count; 600 characters → all 12 entries, 601 → first 12 of 13; empty, comments only, 51-character line (line 4), Latin-1, UTF-16, 210 MB, Whisper model → rejected with the right reason; stored file extended, broken, emptied, repaired, deleted → row follows on return. Empty file, model file and the edits to a stored file were tested before the rename and the new handling of long lists, not repeated. Crash buffer empty. Not tested: phone, release build, cloud storage providers.
- Brief: `DictionaryHelper` = single source of truth for the word list file; shown as "Custom words" in settings.

### 2026-12-20 — P1.1 (User dictionary) — A dictionary file can be picked and is remembered
- Outcome: done (`3dc7261`)
- Files changed:
    - `app/src/main/java/org/y20k/voxscribe/SettingsFragment.kt`
    - `app/src/main/java/org/y20k/voxscribe/helpers/PreferencesHelper.kt`
    - `app/src/main/java/org/y20k/voxscribe/Keys.kt`
    - `app/src/main/res/values/strings.xml`
    - `app/src/main/res/drawable/ic_dictionary_24.xml`
- Notes: `replaceFileAccess` keeps and releases file access for model and dictionary; only the dictionary asks for write access, with a fallback to read only. Any file is accepted until P1.2: the model file picked as dictionary and then replaced would cost the model its access; not guarded, since P1.2 rejects non-text files. Emulator: no file → "No dictionary selected"; pick and replace → name shown, read + write persisted, the old grant released; picker cancelled → unchanged; app restart and reboot → name and grant kept; model swapped and back → read only persisted, dictionary grant untouched; a dictation with the silent mic transcribed, crash buffer empty. Not tested: the read-only fallback (the Downloads provider grants write), phone, release build.
- Brief: dictionary file as a second SAF file, picked in settings; not used for dictation yet.

### 2026-12-19 — Phase P2 complete
- Outcome: done
- Summary: asterisk annotations are stripped like bracketed ones; Whisper runs on every clip.
- Open issues carried forward: none.

### 2026-12-19 — P2.2 — Asterisk annotations never reach the text field
- Outcome: done (`20b9e0f`)
- Files changed:
    - `app/src/main/java/org/y20k/voxscribe/WhisperBridge.kt`
- Notes: One more `replace` after the bracket filter; asterisks inside words ("f***") and around digits ("2 * 3 * 4") stay. Emulator, `ggml-base-q5_1.bin`, German, 28 recorded clips through a throwaway build with and without the filter: fabric noise `* Stöhnen *`, room silence and digital zeros `* Musik *` → empty, "Nothing recognized" on the panel; the other 25 transcripts identical, all 20 single words among them. A full stop after an annotation would remain (not seen). Crash buffer empty. Restored: Gboard default, debug IME disabled, prefs identical.

### 2026-12-19 — Revision — P2.1 dropped, task F re-planned as "Speech check"
- Outcome: P2.1 implemented and tested, then discarded uncommitted; replaced by P2.2, the dictionary part moves to its own task
- Notes: Gate on the emulator worked as planned (speechless clips skipped Whisper, 20 of 20 words and all sentences passed, broken VAD asset → Whisper runs), but of y20k's whispered clip the second sentence was rejected on its own (VAD peak 0.21; first sentence 0.83; quiet voice 1.00). Comparable apps: Handy Silero at 0.3 with an off switch, VoiceInk 0.5 with an off switch, Transcribro transcribes everything if the VAD found nothing, FUTO filters known inventions from the result.

### 2026-12-19 — Phase P1 complete
- Outcome: done
- Summary: the bundled Silero model loads and is released with the Whisper model; every clip gets a speech check that is logged, not acted on.
- Open issues carried forward: phone timing and the undetected VAD failure (Open issues) → P2.

### 2026-12-19 — P1.2 — Every clip gets a speech check, logged but not yet acted on
- Outcome: done (`26a046c`); phone timing moved to P2
- Files changed:
    - `app/src/main/cpp/whisper_jni.cpp`
    - `app/src/main/java/org/y20k/voxscribe/WhisperBridge.kt`
- Notes: `nativeCountSpeechSegments` returns the segment count, -1 on failure; `logSpeechCheck` runs before Whisper and is skipped without a VAD context. Emulator, silent mic, 2 s hold: 0 segments, ~30–50 ms, Whisper runs as before. Recorded clips through a throwaway build whose `RecorderHelper.stop()` returned a PCM file (P1.2 files identical): digital zeros, room silence, fabric noise, two breath or handling sounds → 0; 1.5 s clip 1, English sentence 2, German sample (28 s) 9 segments, at most 141 ms; 20 single words from y20k's Pixel (Ja, Nein, OK, Gut, Yes, No, Ab, Acht, Stopp, Sechs, twice each) → all ≥ 1 with the 100 ms minimum. A 0.14 s piece cut from a sentence → 0. Crash buffer empty. Failed check (-1): not driven. The emulator's gRPC `injectAudio` delivers only silence to the app. whisper's own "vad time" log line adds up over all clips since the load. Restored: Gboard default, debug IME disabled, prefs identical.
- Brief: speech check in `WhisperBridge` before each transcription (logged only until P2).

### 2026-12-19 — P1.1 — The bundled Silero model loads with the Whisper model and is released with it
- Outcome: done (`e79a8d1`)
- Files changed:
    - `app/src/main/assets/ggml-silero-v6.2.0.bin`
    - `app/src/main/cpp/whisper_jni.cpp`
    - `app/src/main/java/org/y20k/voxscribe/WhisperBridge.kt`
- Notes: Asset from `huggingface.co/ggml-org/whisper-vad`, SHA-256 `2aa269b785eeb53a82983a20501ddf7c1d9c48e33ab63a41391ac6c9f7fb6987` = published hash = file in both debug APKs; adds ~821 KB per APK. Kotlin reads the asset into a byte array, `nativeInitVad` loads it through buffer loader callbacks beside the fd ones and catches C++ exceptions. The VAD loads only after a fresh Whisper load; a failed load is retried at the next fresh load, not per dictation. Emulator (Contacts new-contact field): first dictation "VAD model loaded in 7 ms.", second "Reusing the loaded model." without a VAD load; switch to Gboard → both released; other model picked → VAD released, loaded again. Failed load via re-signed APK copies (asset truncated, random bytes, missing): logged, two dictations each still transcribed, crash buffer empty. Phone, release build, a throwing VAD loader: not tested. Restored: Gboard default, debug IME disabled, prefs identical.
- Brief: bundled VAD model as asset, loaded and released by `WhisperBridge`; "Updating the Silero VAD model" beside "Updating whisper.cpp".

### 2026-10-29 — Task "R: Survey 1 cleanup" closed
- Outcome: done
- Summary: survey candidates S1–S4, S7 done in P1–P5 — warning banner renamed (S7), settings model check on coroutines (S4), `onCreateInputView` split per control group (S1), one `withPanel` guard owns the panel check (S2), no mid-function exits left in the app's main code (S3, 36 exits in 20 functions). Plan section removed per the plan file's rule; detail in this log and git history.
- Residual issues: swallowed mic press (Open issues) → own `B:` task.

### 2026-10-29 — Phase P5 complete
- Outcome: done
- Summary: no mid-function exits left in `WhisperBridge`, `ModelHelper`, `RecorderHelper`, `SettingsFragment`, `PermissionActivity` — 11 exits in 6 functions became `if` / `else` (S3, part 2); only value returns at function end remain.
- Open issues carried forward: swallowed mic press (Open issues) → own `B:` task, due.

### 2026-10-29 — P5.3 — `queryDisplayName` and `PermissionActivity.onCreate` without exits; none left in the P5 files
- Outcome: done (`987ebbb`)
- Files changed:
    - `app/src/main/java/org/y20k/voxscribe/SettingsFragment.kt`
    - `app/src/main/java/org/y20k/voxscribe/PermissionActivity.kt`
- Notes: `queryDisplayName` returns the `?.use { if (moveToFirst()) { if (index >= 0) getString(index) else null } else null }` value; null cursor → null as before. `PermissionActivity.onCreate` runs the check under `if (savedInstanceState == null)`, comment kept. Remaining `return`s in the five P5 files: value returns at function end only. Emulator: APK picked → toast "That file isn't a valid Whisper model.", summary unchanged; stored display name deleted → "No model selected", valid model picked → `ggml-tiny-q5_1b.bin`, prefs identical to backup. Permission revoked (Contacts field), banner tapped → system dialog; rotated to landscape → still one `GrantPermissionsActivity` over one `PermissionActivity`; "While using the app" → both gone, panel enabled, no banner. "Already granted" launch: `PermissionActivity` isn't exported (`am start` → SecurityException) and both callers launch it only without the permission — driven via the stale-banner path (revoke, panel shown, `pm grant`, banner tapped) → `START` logged, closed at once, no dialog. Crash buffer empty. Restored: Gboard default, debug IME disabled, prefs identical, permission granted + flags cleared, auto-rotate on.

### 2026-10-29 — P5.2 — `RecorderHelper.start` without exits
- Outcome: done (`ec4de95`)
- Files changed:
    - `app/src/main/java/org/y20k/voxscribe/helpers/RecorderHelper.kt`
- Notes: `start()` is one `return if (isRecording) true else { … }`; buffer-size and init failure nest as `if`/`else`, `record.release()` stays in the init-failure branch before `false`. Log messages and comments unchanged. Emulator (Contacts new-contact field): hold → 30 → 29 → 28 countdown, release → "Transcribing…" with mic greyed, then "Nothing recognized" (`screenrecord` frames); three holds in a row → three captures, three transcriptions, model reused; afterwards no active recording in `dumpsys audio`, RECORD_AUDIO appop not running, no status-bar mic dot; 34 s hold → released after 30 052 ms, one transcription, nothing on the late release, crash buffer empty. Buffer-size failure, init failure, `start()` while recording: diff only. Restored: Gboard default, debug IME disabled, prefs identical.

### 2026-10-29 — P5.1 — `ensureModelLoaded`, `transcribe` and `openModelFileDescriptor` without exits
- Outcome: done (`6170c54`)
- Files changed:
    - `app/src/main/java/org/y20k/voxscribe/WhisperBridge.kt`
    - `app/src/main/java/org/y20k/voxscribe/helpers/ModelHelper.kt`
- Notes: `ensureModelLoaded` is one `if (empty) … else if (resident) … else { release; open; if (null) false else { init; … } }` chain; `transcribe` nests "no model" and "native failed" as `if`/`else`, the transcript cleanup is the last branch; `openModelFileDescriptor` is `return if (empty) null else try …`. Log messages, comments and the `releaseContext()` → start time → open order unchanged. Emulator (Contacts new-contact field): first dictation "Model loaded in 102 ms.", second "Reusing the loaded model."; `msf:99999`, cold start → `UNREADABLE`, model banner, mic greyed, hold does nothing, no crash; prefs restored → `VALID`, dictation loads and transcribes. Phone (Pixel 7a, debug beside release, `ggml-base-q5_1.bin` via SAF search, Settings search field): silent hold → "Nothing recognized" (`screenrecord` frames); y20k's spoken hold → text in the field, model reused. Empty stored URI, open failure after a valid check, native transcribe failure: diff only. Emulator: Back after a prefs edit closed the Contacts form instead of hiding the panel — relaunch the form instead. Restored: emulator Gboard default, debug IME disabled, prefs identical; phone HeliBoard, debug IME disabled, debug build uninstalled, `stayon` off.

### 2026-10-29 — Phase P4 complete
- Outcome: done
- Summary: `VoiceInputService` has no mid-function exits left — 25 exits in 14 functions became `if` / `else if` (S3, part 1); only value returns at function end and the `onDoubleTap` listener result remain.
- Open issues carried forward: swallowed mic press (Open issues) → own `B:` task, now due.

### 2026-10-29 — P4.4 — Gesture, keyboard-switch and nav-bar functions without exits; none left in the file
- Outcome: done
- Files changed:
    - `app/src/main/java/org/y20k/voxscribe/VoiceInputService.kt`
- Notes: `stepCursorOnSwipe` runs under `if (pointer >= 0)`; the commit test is negated term by term (`!active && abs(travel) >= touchSlop && abs(travel) > abs(dy)` → active), steps run only while active and when `steps != 0`. `insertLineBreak` commits under one three-part condition (null, text class, multi-line). `switchBackToKeyboard` shows the picker under `!previous && !next` — short-circuit keeps the order. `applyNavigationBarAppearance` runs under `if (imeWindow != null)`. File's remaining `return`s: `onDoubleTap`'s `true`, `onCreateInputView`'s view, four `return if …` value returns. Emulator, cursor shown by typing `X` after each gesture: background swipe left in `hello world` → `hello wXorld`; mostly vertical drag and a swipe started on space → cursor stays at the end, no space typed (mic/backspace not swiped — they would record/delete). Double tap: Messages → line break; Settings search → `abc` unchanged. Keyboard button → `mCurId` Gboard. `cmd uimode night no` → light panel, dark nav-bar icons. Crash buffer empty. "Nothing to switch to" picker: diff only. Restored: night mode yes, Gboard default, debug IME disabled, prefs identical, field empty.

### 2026-10-29 — P4.3 — Space popup and backspace functions without exits
- Outcome: done
- Files changed:
    - `app/src/main/java/org/y20k/voxscribe/VoiceInputService.kt`
- Notes: `punctuationKeyAt` computes `x`/`y` first, then one `if`/`else if` chain with the old three conditions in order; `selectPunctuationKey` runs under `if (key !== selectedPunctuationKey)`; `commitPunctuation` reads `currentInputConnection` up front and runs under `if (key != null && inputConnection != null)`; `deletePreviousWord` returns `if (no connection or text) false else { walk; if (deleteLength <= 0) false else { delete; true } }`. Both reorders are side-effect-free reads. Emulator (Messages): space hold → popup; release in place → `hello` unchanged; slide to "?" → `hello? `; release above the band → unchanged; "." after a trailing space → `hello?. ` (swallow path); backspace hold in `one two three` → `one two ` → `one ` → empty, then stops (`screenrecord` at 5 fps — `uiautomator dump` is too slow to catch the steps). Crash buffer empty. Missing input connection: diff only. Restored: Gboard default, debug IME disabled, prefs identical, field empty.

### 2026-10-29 — P4.2 — Recording and transcription functions without exits
- Outcome: done
- Files changed:
    - `app/src/main/java/org/y20k/voxscribe/VoiceInputService.kt`
- Notes: `stopRecording` and `abandonRecording` run their body under `if (RecorderHelper.isRecording)`; `resolveTranscriptionLanguage` is one `return if (auto) null else … ?: …`; `commitTranscript` returns `if (blank) false else { commit; true }` with the input-connection comments in the `else`. Emulator (Messages): hold → countdown; release → "Transcribing…" with mic greyed, then "Nothing recognized", auto-hidden (`screenrecord` frames); 34 s hold → one capture (480 768 samples, 30.09 s), one transcription, nothing on the late release, crash buffer empty; rotate mid-hold → fresh panel without indicator, no active recording in `dumpsys audio`. Rotation logs `captured 0 samples`: ACTION_CANCEL's `stopRecording` launches, `abandonRecording` from the rebuild cancels before the coroutine runs — the existing phantom path, order unchanged. Phone (Pixel 7a, debug installed beside release, model picked via SAF search, Settings search field): DE → German text + trailing space; auto → `auto-detected language: de (p = 0.995)`, German text + trailing space. Restored: emulator rotation/IME/prefs; phone HeliBoard, debug IME disabled, debug build uninstalled, `stayon` off.

### 2026-10-29 — P4.1 — `configureLanguageSwitcher` and `refreshModelState` without exits
- Outcome: done
- Files changed:
    - `app/src/main/java/org/y20k/voxscribe/VoiceInputService.kt`
- Notes: Auto-detect exit in `configureLanguageSwitcher` became an `else` around the relabel-and-check block; `refreshModelState` launches only under `if (hasRecordAudioPermission())`, and the post-check revoke guard wraps the result handling. No `return@` left in the file; comments unchanged. Emulator (Messages), each state cold-started: valid model → no banner, mic enabled; DE tapped → still checked after hide/show; second favourite `fr` → EN | FR, EN checked; auto detection on → switcher hidden; permission revoked → permission banner, mic greyed; `msf:99999` → model banner, mic greyed. Revoke during the off-main check: diff only. Restored: prefs identical to a backup (`diff`), permission granted + flags cleared, Gboard default, debug IME disabled. The `Pixel_7a` AVD reports a hardware keyboard (`hw.keyboard=yes`): with `show_ime_with_hard_keyboard` 0 every IME show fails silently (`onFailed at PHASE_IME_ON_SHOW_SOFT_INPUT_TRUE`) — set to 1 (y20k).

### 2026-10-29 — Phase P3 complete
- Outcome: done
- Summary: One private `withPanel(block)` owns the `layoutHolder` check; the 11 copied guards (9 early returns, 2 inline) are gone and it holds the file's only `isInitialized` check (S2).
- Open issues carried forward: 2 `return@withPanel` exits (`configureLanguageSwitcher`, `refreshModelState`) → P4; swallowed mic press stays under Open issues (`B:` task after P4).

### 2026-10-29 — P3.3 — Banner and mic state under the guard function; no other `isInitialized` check left
- Outcome: done
- Files changed:
    - `app/src/main/java/org/y20k/voxscribe/VoiceInputService.kt`
- Notes: `refreshPermissionState`, `refreshModelState`, `applyRecordButtonState`, `showModelWarning` moved their whole body under `withPanel`; `withPanel` now holds the file's only `isInitialized` check. The permission exit in `refreshModelState` became `return@withPanel` (as in P3.2) — P4's; its `return@launch` unchanged. Emulator (Messages), each state cold-started and rotated to landscape: no permission → permission banner, mic greyed; permission + `msf:99999` → model banner, mic greyed; `msf:21` → no banner, mic enabled. Rotation via `settings put system accelerometer_rotation 0` + `user_rotation 1`. Restored: permission granted + flags cleared, prefs identical to a backup (`diff`), auto-rotate on.

### 2026-10-29 — P3.2 — Punctuation popup and language switcher under the guard function
- Outcome: done
- Files changed:
    - `app/src/main/java/org/y20k/voxscribe/VoiceInputService.kt`
- Notes: `showPunctuationRow` and `configureLanguageSwitcher` moved their whole body under `withPanel`; `hidePunctuationRow` keeps `selectPunctuationKey(null)` outside, only the view line under it. The auto-detect exit in `configureLanguageSwitcher` became `return@withPanel` (a bare `return` doesn't compile in a non-inline lambda; y20k chose it over making `withPanel` `inline`) — still an early return, P4's. Emulator (Messages): space hold → popup, release → hidden, field empty; hold + Back → popup gone on reshow; DE checked across hide/show; second favourite → French: EN | FR, EN checked (DE no longer offered); auto detection on → switcher hidden. Settings restored (auto off, German). The settings language picker opens scrolled to the current choice — find a row by dump, not by position.

### 2026-10-29 — P3.1 — Guard function; recording, busy and no-speech functions use it
- Outcome: done
- Files changed:
    - `app/src/main/java/org/y20k/voxscribe/VoiceInputService.kt`
- Notes: `withPanel(block)` above `showRecordingState` — plain `if`, not `inline` (rare calls). `showRecordingState`, `showBusyState`, `showNoSpeechFeedback` moved their whole body under it unchanged (`transcribing` still skipped without a panel); `hideNoSpeechFeedback` keeps the job cancel outside, only the view line under it. Emulator: cold start → panel in Messages, crash buffer empty; hold → countdown + mic indicator; release → "Transcribing…" with mic greyed (~1.2 s, seen only in `screenrecord`), then "Nothing recognized", hidden after 1.5 s; Contacts form, Company tapped while the hint showed → gone next frame. Silence can come back as "(phone ringing)" from Whisper — retry until the hint shows. The guard's skip path itself (call before the panel exists) is not drivable.

### 2026-10-28 — Phase P2 complete
- Outcome: done
- Summary: `onCreateInputView` split into seven `setup…()` functions (insets, panel buttons, space bar, backspace, language switcher, mic, panel gestures); it now only runs the opening steps and calls them in order (S1).
- Open issues carried forward: none from P2 (swallowed mic press stays under Open issues, `B:` task after P4).

### 2026-10-28 — P2.4 — Panel gestures out; `onCreateInputView` only calls in order
- Outcome: done
- Files changed:
    - `app/src/main/java/org/y20k/voxscribe/VoiceInputService.kt`
- Notes: `setupPanelGestures()` after `setupRecordButton()`; root listener and comments moved unchanged. `onCreateInputView` is now opening steps, banner comment, seven `setup…()` calls, `return`. Emulator (Messages compose, multi-line): swipe left → cursor 2 back; double tap → line break; swipes started on space, backspace and mic → cursor unchanged; gestures off → neither. Double tap via `input motionevent` needs a pause (~80 ms) before the second DOWN — back-to-back calls land under `GestureDetector`'s 40 ms minimum and don't count.

### 2026-10-28 — P2.3 — Push-to-talk mic out of `onCreateInputView`
- Outcome: done
- Files changed:
    - `app/src/main/java/org/y20k/voxscribe/VoiceInputService.kt`
- Notes: `setupRecordButton()` after `setupBackspace()`, called right after `setupLanguageSwitcherListener()`; listener and comments moved unchanged. Plan's "no permission → tap opens grant flow" is unreachable: the mic is disabled without the permission and a disabled view gets no touch-listener calls; the listener's `launchPermissionActivity()` branch only covers a mid-session revoke, which `pm revoke` can't produce (it kills the app). Checked instead (y20k's choice): mic greyed, tap does nothing, banner offers the grant. Emulator: 2 s hold → countdown + system mic indicator, 36 864 samples; release → empty transcript, "Nothing recognized".

### 2026-10-28 — P2.2 — Space bar and backspace out of `onCreateInputView`
- Outcome: done
- Files changed:
    - `app/src/main/java/org/y20k/voxscribe/VoiceInputService.kt`
- Notes: `setupSpaceBar()` (incl. `punctuationKeys`) and `setupBackspace()` after `setupLanguageSwitcherListener()`, called right after `setupPanelButtons()`. `punctuationKeys` now fills after insets and panel buttons — safe, its only reader is `punctuationKeyAt()` during a touch. Emulator (Settings search, `motionevent` for holds): space tap → space; hold → popup; release in place → nothing; slide to "?" → `hello? ` (`commitPunctuation` swallows the space before, adds one after — unchanged); backspace tap → one character; 1.5 s hold → two words, stops on release.

### 2026-10-28 — P2.1 — Insets, panel buttons, language-switcher listener out of `onCreateInputView`
- Outcome: done
- Files changed:
    - `app/src/main/java/org/y20k/voxscribe/VoiceInputService.kt`
- Notes: `setupWindowInsets()`, `setupPanelButtons()`, `setupLanguageSwitcherListener()` after `onDestroy()`, in call order; code and comments moved unchanged. `setupWindowInsets()` stays before `inputViewThemeSignature`, `setupPanelButtons()` right after it — the old positions. Emulator: panel above the nav bar, also after Light theme in settings (rebuilt view); settings button → `MainActivity`; keyboard button → Gboard. Language: tap DE, hide, reshow → DE stays checked, which `configureLanguageSwitcher()` only does when `activeLanguageCode == "de"` — no German dictation (no emulator audio, language not logged). `adb install` with a glob hits both ABI splits — install `app-arm64-v8a-debug.apk` by name.

### 2026-10-28 — Phase P1 complete
- Outcome: done
- Summary: `SettingsFragment` model checks on coroutines, `Handler` / `Looper` gone (S4); panel banner renamed to `warningBanner` / `warningText` (S7).
- Open issues carried forward: none from P1 (swallowed mic press stays under Open issues, `B:` task after P4).

### 2026-10-28 — P1.3 — Panel banner renamed to `warningBanner` / `warningText`
- Outcome: done
- Files changed:
    - `app/src/main/res/layout/input_view.xml`
    - `app/src/main/java/org/y20k/voxscribe/ui/InputViewLayoutHolder.kt`
    - `app/src/main/java/org/y20k/voxscribe/VoiceInputService.kt`
- Notes: ids `warning_banner` / `warning_icon` / `warning_text`; `showModelWarning()` and the layout comments kept — they name the content, not the view. Settings banner keeps `model_warning_*`, so `R.id.model_warning_text` still exists: a missed panel reference would compile — checked by grep. Emulator (debug IME in Settings search): no permission → permission text, tap → grant dialog; granted + valid model → no banner; `msf:99999` → model text, tap → settings. `am force-stop` drops the debug IME back to Gboard — re-`ime set` after a prefs edit.

### 2026-10-28 — P1.2 — `onModelPicked` in a coroutine; `Handler` / `Looper` out
- Outcome: done
- Files changed:
    - `app/src/main/java/org/y20k/voxscribe/SettingsFragment.kt`
- Notes: same pattern as P1.1; `mainHandler` field and `Handler` / `Looper` imports removed, `return@post` early return gone with it. Emulator: APK picked → toast, stored model unchanged (`msf:21`); valid model picked → stored, no banner. Summary update not visible — the re-picked model was the stored one.

### 2026-10-28 — P1.1 — `refreshModelState` in a coroutine
- Outcome: done
- Files changed:
    - `app/src/main/java/org/y20k/voxscribe/SettingsFragment.kt`
- Notes: `viewLifecycleOwner.lifecycleScope` + `withContext(Dispatchers.IO)` (pattern of `VoiceInputService`); cancelled in `onDestroyView` with the banner views, so the `isAdded` check went. `lifecycleScope` comes transitively via `activity-ktx`, no new dependency. `mainHandler` stays until P1.2. Emulator: valid → no banner; unreadable → banner + "missing or invalid" summary; restored → no banner. Plan's rename test doesn't work: the Downloads URI (`msf:<id>`) follows the MediaStore row through rename and move. Used a stored URI with a missing id (`msf:99999`, debug prefs via `run-as`, cold start) instead.
