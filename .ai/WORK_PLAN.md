# WORK_PLAN — Voxscribe

<!-- Closed tasks are removed, not kept: they live in the git history of this file. -->

---

## F: Speech check

Formerly "Speech gate". A voice activity check (Silero VAD, bundled) runs on
every clip, but Whisper always runs: the check misses whispered speech, and a
gate would lose it. The check later decides whether Whisper gets the user
dictionary as a prompt (own task, `.ai/IDEA_USER_DICTIONARY.md`). Until then it
is only logged. No settings switch (y20k, 2026-12-17).

### Phases

| Phase | Name | Description | Depends on |
|-------|------|-------------|------------|
| P1    | Native VAD check | Silero v6.2.0 (MIT) as an app asset; the JNI loads it through the existing fd loader and decides speech yes/no from the segment count; `WhisperBridge` exposes the result. | — |
| P2    | Strip asterisk annotations | `* Musik *` is removed from the transcript like `[Musik]`. | — |
| P3    | Release groundwork | Silero licence notice (README / LICENSE), brief, `scanignore` line for the F-Droid recipe, ready as a merge request before the next release. | P1 |

### Notes and risks

- Check verified on the Mac (whisper.cpp v1.9.6, Silero v6.2.0, `vad-speech-segments`): digital zeros, room silence, fabric noise → 0 segments; 1.5 s clip, English sentence, German sample → ≥ 1. `whisper_vad_detect_speech` reports only success; the verdict is `whisper_vad_segments_n_segments` from the probabilities. Tested in the app with P1.2.
- Minimum speech length is 100 ms, not the default 250 ms, which missed "Ab" (P1.2).
- Emulator has no real audio: recorded clips go through a throwaway build whose `RecorderHelper.stop()` returns a PCM file; timing needs the phone.
- APK grows by 885 KB.
- F-Droid: no explicit policy on model weights; precedent Diktafon (`cz.mod42.diktafon`, 2026-07-23) and Notes Tech (`com.filestech.notes_tech`, 2026-09-14) ship the ggml Silero file with `scanignore`. The recipe MR must land before the release that brings the file.
- Asset loading: Kotlin reads the asset into a byte array, native loads from that buffer (y20k's choice over an `AssetFileDescriptor` with offset/length + `noCompress`, or a copy in app storage). The VAD context lives in `WhisperBridge` beside the Whisper context — loaded and released with it.
- P1 has two iterations: a third would be untestable on its own.

### Iterations

#### Phase P1 — Native VAD check

- [x] **P1.1 — The bundled Silero model loads with the Whisper model and is released with it**
    - Allowed files:
        - `app/src/main/assets/ggml-silero-v6.2.0.bin`
        - `app/src/main/cpp/whisper_jni.cpp`
        - `app/src/main/java/org/y20k/voxscribe/WhisperBridge.kt`
    - Acceptance criteria:
        - The APK contains `assets/ggml-silero-v6.2.0.bin`, byte-identical to the `ggml-org/whisper-vad` file (SHA-256 in the log entry).
        - Emulator: the first transcription logs the VAD load time once; the next one reuses the context without reloading.
        - Emulator: releasing the Whisper model (service ends) or picking another model releases the VAD context too (logged).
        - A failed VAD load is logged and Whisper transcription still runs.

- [x] **P1.2 — Every clip gets a speech check, logged but not yet acted on**
    - Allowed files:
        - `app/src/main/cpp/whisper_jni.cpp`
        - `app/src/main/java/org/y20k/voxscribe/WhisperBridge.kt`
    - Acceptance criteria:
        - Before each transcription the log shows the speech segment count and the check's time; transcription and committed text unchanged.
        - Emulator: a 2 s hold with the silent mic logs 0 segments.
        - (phone) A spoken sentence logs ≥ 1; time logged for a ~5 s and a ~30 s clip.
        - (phone) Single words ("Ja", "OK", "Nein") log their counts — data for the 250 ms minimum.

#### Phase P2 — Strip asterisk annotations

P2.1 (a clip without speech never reaches Whisper) was dropped, see the work log.

- [x] **P2.2 — Asterisk annotations never reach the text field**
    - Allowed files:
        - `app/src/main/java/org/y20k/voxscribe/WhisperBridge.kt`
    - Acceptance criteria:
        - Emulator, recorded clips: fabric noise commits no annotation; a clip with nothing else shows "Nothing recognized".
        - Emulator, recorded clips: the sentences and all 20 single words come out as before.

---

## F: User dictionary

A user-owned text file with names and jargon goes to Whisper as a prompt, so
that it spells them correctly. Design and evidence:
`.ai/IDEA_USER_DICTIONARY.md`, Decisions. The next release ships with it.

### Phases

| Phase | Name | Description | Depends on |
|-------|------|-------------|------------|
| P1    | Dictionary file | Pick and remove a file in settings; Voxscribe checks it and shows the number of entries or the exact fault. Dictation unchanged. | — |
| P2    | Words reach Whisper | The list goes to Whisper as a prompt when the speech check finds speech; file read fresh for each dictation, a faulty one isn't used, of a list that's too long only the entries that fit. | P1 |
| P3    | Warning and editing | The panel briefly warns about a faulty file after each dictation; the word list dialog in settings gets "Edit". | P1, P2 |
| P4    | Measure and document | Phone test with y20k's real words: hit rate, timing, "Zwei" on silent clips. Decide whether Silero stays. Dictionary in the README. | P2, P3 |

### Notes and risks

- The prompt is a nudge, not a guarantee: 4 of 5 target words right in the spike. It can also spoil a word that was right without it (P2.2, P2.3) — watch in P4.
- The settings call it "Custom words" / "Word list file" since P1.2; code and plan keep "dictionary".
- Size limit (measured 2026-12-20, idea file): the finished prompt, separators included, takes at most 500 bytes UTF-8. The 600 characters from P1 overflow Whisper's 223 tokens with every list tried, and whisper.cpp then drops the first entries.
- P2 runs recorded clips through a throwaway build on the emulator (see the Speech check notes), with `ggml-base-q5_1.bin`.
- Which editors write back to the file shows in P3.2; if hardly any do, drop "Edit". Markor 2026.10.0 does, opened by path or from the Files app (tested 2026-12-20).
- P3.1 needs the throwaway build with recorded clips: with the emulator's silent mic only "Nothing recognized" ever shows.
- `F: Speech check` P3 (licence, F-Droid recipe) comes after P4 and only if Silero stays; otherwise the model comes out before the release.
- P2 tests with `dictionary-ct3003.txt` (9 entries, in the speech test files outside the repo) on the German sample, in two parts because of the 30 s cap, and on the English clip. Control words that must stay correct: Home Assistant, Ryzen 9, Apple Silicon, USB-C.
- P4 needs 5 to 10 words y20k really dictates, ideally with a recording.

### Iterations

#### Phase P1 — Dictionary file

`Keys.kt`, `strings.xml` and the icon only get a few lines, hence more than
three files. New strings in English; translations via Weblate. Provisional
limits: 50 characters per line, 600 overall.

- [x] **P1.1 — A dictionary file can be picked and is remembered**
    - Allowed files:
        - `app/src/main/java/org/y20k/voxscribe/SettingsFragment.kt`
        - `app/src/main/java/org/y20k/voxscribe/helpers/PreferencesHelper.kt`
        - `app/src/main/java/org/y20k/voxscribe/Keys.kt`
        - `app/src/main/res/values/strings.xml`
        - `app/src/main/res/drawable/` (one new icon)
    - Acceptance criteria:
        - New category "Dictionary" below "Model" with the row "Dictionary file"; without a file: "No dictionary selected".
        - After a pick the row shows the file name, also after restarting the app and the emulator.
        - Read access is kept, write access too where the provider grants it; the model's access is unaffected.
        - Keeping and releasing file access is one piece of code shared with the model.

- [x] **P1.2 — A faulty file is recognised and the reason shown**
    - Allowed files:
        - `app/src/main/java/org/y20k/voxscribe/helpers/DictionaryHelper.kt` (new)
        - `app/src/main/java/org/y20k/voxscribe/SettingsFragment.kt`
        - `app/src/main/java/org/y20k/voxscribe/Keys.kt`
        - `app/src/main/res/values/strings.xml`
    - Acceptance criteria:
        - A good file shows its name and the number of entries; blank lines and `#` comments don't count, Windows line endings and umlauts work.
        - A picked file that isn't text, is empty, has a line that's too long (with its number) or is larger than 64 KB is rejected with its reason; the previous dictionary stays.
        - A list that's too long overall is accepted; the row says how many entries from the top fit.
        - File changed or deleted later → the row shows the reason on return to settings.
        - A huge file is rejected without being read in full.

- [x] **P1.3 — The dictionary can be removed**
    - Allowed files:
        - `app/src/main/java/org/y20k/voxscribe/SettingsFragment.kt`
        - `app/src/main/java/org/y20k/voxscribe/helpers/PreferencesHelper.kt`
        - `app/src/main/res/values/strings.xml`
    - Acceptance criteria:
        - With a file selected, the row opens a dialog with "Choose another file" and "Remove"; without one it opens the picker.
        - "Remove" → "No word list selected", file access released, the file itself untouched; the model still works.

#### Phase P2 — Words reach Whisper

- [x] **P2.1 — The limit in settings matches what Whisper can take**
    - Allowed files:
        - `app/src/main/java/org/y20k/voxscribe/helpers/DictionaryHelper.kt`
        - `app/src/main/java/org/y20k/voxscribe/Keys.kt`
    - Acceptance criteria:
        - The limit counts the finished prompt, separators included: 500 bytes UTF-8 instead of 600 characters.
        - Emulator: a list of exactly 500 bytes is used completely; one byte more → "Too long. Only the first … entries fit."
        - Umlauts count as two bytes; `dictionary-ct3003.txt` fits completely.

- [x] **P2.2 — Dictation uses the word list**
    - Allowed files:
        - `app/src/main/cpp/whisper_jni.cpp`
        - `app/src/main/java/org/y20k/voxscribe/WhisperBridge.kt`
        - `app/src/main/java/org/y20k/voxscribe/VoiceInputService.kt`
    - Acceptance criteria:
        - Emulator, recorded clips, `dictionary-ct3003.txt`: Zigbee, Zigbee2MQTT, Claude and MacBook come out right, the control words stay right ("c't 3003" not expected, failed in the spike).
        - No list or a faulty one → transcripts as before.
        - A file edited between two dictations counts from the next one.
        - The words don't appear in the log (whisper.cpp's prompt output is compiled out unless `WHISPER_DEBUG` is defined).

- [x] **P2.3 — Clips without speech are transcribed without the list**
    - Allowed files:
        - `app/src/main/java/org/y20k/voxscribe/WhisperBridge.kt`
    - Acceptance criteria:
        - Emulator, recorded clips, list selected: digital zeros, room silence and fabric noise → "Nothing recognized", no invented "Zwei".
        - The sentences and all 20 single words still get the list (logged).
        - Speech check failed or not available → transcription runs without the list.

- [x] **P2.4 — A list that still overflows loses entries from the bottom, never the top**
    - Allowed files:
        - `app/src/main/cpp/whisper_jni.cpp`
        - `app/src/main/java/org/y20k/voxscribe/WhisperBridge.kt`
    - Acceptance criteria:
        - Emulator: a list of codes within 500 bytes but above 223 tokens stays within 223 tokens; the log shows how many entries were used.
        - Full list with the test words at the top → the P2.2 words still come out right. If not: stop and report, order or limit needs a decision.

#### Phase P3 — Warning and editing

- [ ] **P3.1 — The panel says when the word list isn't used**
    - Allowed files:
        - `app/src/main/java/org/y20k/voxscribe/VoiceInputService.kt`
        - `app/src/main/res/values/strings.xml`
    - Acceptance criteria:
        - Emulator, recorded clips, faulty or deleted list: the text is committed as usual, then the panel briefly shows "Word list not used. See settings."
        - Comes back after every dictation while the problem lasts, stops after the repair without restarting the keyboard.
        - No list, a good one or one that is only cut → no hint. Nothing recognized → only "Nothing recognized" (one slot for both).
        - The hint fits its slot with large font.

- [ ] **P3.2 — The word list can be opened in an editor from settings**
    - Allowed files:
        - `app/src/main/java/org/y20k/voxscribe/SettingsFragment.kt`
        - `app/src/main/res/values/strings.xml`
    - Acceptance criteria:
        - Emulator, Markor: "Edit", the first entry of the word list dialog, opens the selected file, also a faulty one; on return the row shows the change, the next dictation uses it.
        - Two or three more editors (e.g. Editor by billthefarmer, Fossify Notes, Material Files): the log records which ones write back.
        - Deleted file or read-only access → a message or a read-only editor, no crash. No suitable app → a short message.
        - (phone) Works with the editor y20k uses.

---

## Archive

_None._
