# WORK_PLAN — Voxscribe

<!-- Closed tasks are removed, not kept: they live in the git history of this file. -->

---

## F: Speech gate

Clips without speech never reach Whisper: a voice activity check (Silero VAD,
bundled) runs first; no speech → no transcription, the existing "Nothing
recognized" hint. Today silence and noise commit sound annotations
(`* Musik *`, `[Motor]`). Prerequisite for the user dictionary, whose prompt
turns silence into invented text. Evidence: `.ai/IDEA_USER_DICTIONARY.md`,
Spike results. No settings switch (y20k, 2026-12-17).

### Phases

| Phase | Name | Description | Depends on |
|-------|------|-------------|------------|
| P1    | Native VAD check | Silero v6.2.0 (MIT) as an app asset; the JNI loads it through the existing fd loader and decides speech yes/no from the segment count; `WhisperBridge` exposes the result. | — |
| P2    | Gate in the transcription flow | `VoiceInputService` asks the check before Whisper; no speech → no Whisper, existing "Nothing recognized" hint. Settle when the VAD model loads and is released. | P1 |
| P3    | Release groundwork | Silero licence notice (README / LICENSE), brief, `scanignore` line for the F-Droid recipe, ready as a merge request before the next release. | P1 |

### Notes and risks

- Gate path verified on the Mac (whisper.cpp v1.9.6, Silero v6.2.0, `vad-speech-segments`): digital zeros, room silence, fabric noise → 0 segments; 1.5 s clip, English sentence, German sample → ≥ 1. `whisper_vad_detect_speech` reports only success; the verdict is `whisper_vad_segments_n_segments` from the probabilities. Untested in the app.
- One-word clips may fall under `min_speech_duration_ms` (default 250 ms) and be dropped — phone checks with single words; the parameter can be tuned.
- Emulator has no real audio: core acceptance criteria are phone checks.
- APK grows by 885 KB.
- F-Droid: no explicit policy on model weights; precedent Diktafon (`cz.mod42.diktafon`, 2026-07-23) and Notes Tech (`com.filestech.notes_tech`, 2026-09-14) ship the ggml Silero file with `scanignore`. The recipe MR must land before the release that brings the file.

---

## Archive

_None._
