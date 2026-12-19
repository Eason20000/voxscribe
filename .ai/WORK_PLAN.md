# WORK_PLAN — Voxscribe

<!-- Closed tasks are removed, not kept: they live in the git history of this file. -->

---

## F: Speech gate

Clips without speech never reach Whisper: a voice activity check (Silero VAD,
bundled) runs first; no speech → no transcription, the existing "Nothing
recognized" hint. `WhisperBridge.transcribe` already strips `[…]` annotations;
what gets through today: asterisk annotations (`* Musik *`) and invented text
on digital zeros. Prerequisite for the user dictionary, whose prompt turns
silence into invented text. Evidence: `.ai/IDEA_USER_DICTIONARY.md`, Spike
results. No settings switch; VAD failure fails open — Whisper runs as today
(y20k, 2026-12-17).

### Phases

| Phase | Name | Description | Depends on |
|-------|------|-------------|------------|
| P1    | Native VAD check | Silero v6.2.0 (MIT) as an app asset; the JNI loads it through the existing fd loader and decides speech yes/no from the segment count; `WhisperBridge` exposes the result. | — |
| P2    | Gate in the transcription flow | `WhisperBridge` skips Whisper when the check finds no speech; the empty transcript brings up the existing "Nothing recognized" hint. | P1 |
| P3    | Release groundwork | Silero licence notice (README / LICENSE), brief, `scanignore` line for the F-Droid recipe, ready as a merge request before the next release. | P1 |

### Notes and risks

- Gate path verified on the Mac (whisper.cpp v1.9.6, Silero v6.2.0, `vad-speech-segments`): digital zeros, room silence, fabric noise → 0 segments; 1.5 s clip, English sentence, German sample → ≥ 1. `whisper_vad_detect_speech` reports only success; the verdict is `whisper_vad_segments_n_segments` from the probabilities. Untested in the app.
- One-word clips may fall under `min_speech_duration_ms` (default 250 ms) and be dropped — phone checks with single words; the parameter can be tuned.
- Emulator has no real audio: core acceptance criteria are phone checks.
- APK grows by 885 KB.
- F-Droid: no explicit policy on model weights; precedent Diktafon (`cz.mod42.diktafon`, 2026-07-23) and Notes Tech (`com.filestech.notes_tech`, 2026-09-14) ship the ggml Silero file with `scanignore`. The recipe MR must land before the release that brings the file.
- Asset loading: Kotlin reads the asset into a byte array, native loads from that buffer (y20k's choice over an `AssetFileDescriptor` with offset/length + `noCompress`, or a copy in app storage). The VAD context lives in `WhisperBridge` beside the Whisper context — loaded and released with it — so P2 only adds the decision.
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

#### Phase P2 — Gate in the transcription flow

One iteration: smaller parts would not be testable on their own.

- [ ] **P2.1 — A clip without speech never reaches Whisper**
    - Allowed files:
        - `app/src/main/java/org/y20k/voxscribe/WhisperBridge.kt`
    - Acceptance criteria:
        - Emulator, silent mic: the log shows 0 segments and no transcription; "Nothing recognized" appears, the field stays unchanged.
        - Emulator, recorded clips: room silence and fabric noise commit nothing; the sentences and all 20 single words still reach Whisper.
        - Emulator, broken VAD asset: Whisper runs as before.
        - (phone) A normal, a quiet and a whispered sentence all come through; check time logged for a ~5 s and a ~30 s clip — over 0.5 s for the ~30 s clip: stop and decide.

---

## Archive

_None._
