# Idea — User dictionary (V2 (c))

*Status: discussion notes, not planned. Last updated 2026-12-11.*

Names and jargon Whisper misspells. Collected for a later discussion; a
`JOB_PLAN_TASK` work plan comes after the open questions are settled.

## Mechanism (researched 2026-12-11)

Comparable apps — FUTO Keyboard (Android, whisper.cpp), Handy, Superwhisper —
all use the word list as `whisper_full_params.initial_prompt`.

- Soft bias, not a guarantee. One extra JNI string param in `nativeTranscribe`.
- Cap ~223 tokens (`n_text_ctx/2`); whisper.cpp keeps the **end** of an
  overlong prompt — list order matters.
- Auto-detect picks the language from audio before the prompt applies
  (`whisper.cpp` `whisper_full`); the prompt can still shift spelling/style.
- Prompt format open: FUTO's `(Glossary: a, b)` vs plain list vs short
  sentence. Concern with FUTO's: English "Glossary" before German speech;
  brackets resemble Whisper's sound annotations ("(music)").
- Silent/short clips can read the list back. Guard (Handy
  `echoes_vocabulary`): ≥ 3 list words in list order, little else → discard.
- Optional: exact, case-insensitive find → replace in `TranscriptProcessor`
  for fixed misrecognitions (Superwhisper "replacements"). No fuzzy matching
  (Handy's Soundex fallback is English-only).
- One list for all languages (leaning, 2026-12-11): entries are mostly
  language-neutral names; per-language lists would need an extra detect pass
  in auto-detect mode.

## Design proposal (y20k, 2026-12-11)

1. **External file, like the model.** The dictionary is a user-owned file,
   picked with the SAF file picker (same flow as the model:
   `OpenDocument` + persistable read grant, release the previous grant).
2. **Format check on pick.** A validator accepts conforming files and rejects
   the rest, with a reason.
3. **Edit via another app.** A button hands the file to a text editor.
4. **Check before every use.** The file is outside the app's control and can
   change any time, so the validator runs again before the list goes to
   Whisper.
5. **Graceful fallback (to be discussed).** A faulty or missing dictionary is
   not applied; transcription still runs; the user is warned afterwards.

## Open questions

**Format**
- Plain UTF-8 text, one entry per line? `#` comments? Blank lines allowed?
- Replacements in the same file (`wrong → right` lines) or words only?
- Limits: max entries / token budget (~223 incl. format wrapper), max line
  length, max file size. Token count needs the model's tokenizer — count in
  native code, or approximate in Kotlin?
- File extension / MIME type for the picker filter (`text/plain`)?

**Validation**
- Reject the whole file, or skip bad lines and warn?
- What counts as invalid: binary/non-UTF-8, over budget, empty, too-long
  lines, malformed replacement lines?

**Editing**
- "Share" (`ACTION_SEND`) usually hands over a *copy* — edits wouldn't reach
  the file. `ACTION_EDIT` (or `ACTION_VIEW`) with the URI +
  `FLAG_GRANT_WRITE_URI_PERMISSION` lets an editor write back, but needs a
  write grant and editor support varies. Which editors on F-Droid handle it?
- Or skip the button: user edits the file in their own file manager/editor.

**Re-validation**
- Read + validate on every clip (small file, simple) or cache by
  `lastModified` / size? SAF has no reliable change notification.
- Off the main thread; must not delay transcription start noticeably.

**Fallback + warning**
- Where does the warning show in the IME panel (status line, toast, banner)?
- Once per faulty state or on every clip?
- Separate cases: file gone / grant lost vs. file present but invalid.

**Other**
- On/off switch independent of the file (FUTO has one)?
- Backup: the file lives outside the app, so it is backed up with the
  user's files — a plus over in-app storage.
- Spike first: hard-coded list in a debug build, compare prompt formats with
  the same test words + silent/short clips on the phone. Test words still to
  collect.
