# Idea — User dictionary (V2 (c))

*Status: discussion notes, not planned. Last updated 2026-12-17.*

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
  brackets resemble Whisper's sound annotations ("(music)"). Spike: FUTO's
  breaks words; list and sentence equal.
- Silent/short clips can read the list back. Guard (Handy
  `echoes_vocabulary`): ≥ 3 list words in list order, little else → discard.
  Spike: silence produced free German text instead, which this guard misses.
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

## Test sample (2026-12-17)

Text from a German speech-to-text test video (c't 3003), read aloud by y20k.
Model `ggml-base-q5_1.bin`, language set to German, no prompt.

> Für mein Smart Home nutze ich Home Assistant auf einem Proxmox-Server mit
> Ryzen 9. Die Zigbee-Geräte binde ich über Zigbee2MQTT an, das in einem
> Docker-Container läuft. Ein Raspberry Pi 5 dient als Backup. Auf dem MacBook
> mit Apple Silicon läuft Whisper lokal und über das MCP-Protokoll greift
> Claude per API auf Home Assistant zu. Angeschlossen ist alles per USB-C. Der
> Server braucht im Leerlauf 23,5 Watt, also rund vier Euro im Monat. Mehr dazu
> gibt's im nächsten Video von c't 3003.

Output:

> Für mein Smart Home nutze ich Home Assistant auf einem Proxmox Server mit
> Ryzen 9. Die SIG-Bigerete binde ich über SIG-B2MQTT an, das in einem Docker
> Container läuft. Ein Raspberry Pi 5 dient als Backup. Auf dem Macbook mit
> Apple Silicon läuft Whisper Local und über das MCP Protokoll greift "Clawed"
> "Pair API" auf "Home Assistant" zu. Angeschlossen ist alles per USB-C. Der
> Server braucht im Lärlauf 23,3 Watt, also rund 4 Euro im Monat. Mehr dazu
> gibt es im nächsten Video von CT-3003.

Errors by kind:

1. **Names/jargon (dictionary target):** Zigbee-Geräte → SIG-Bigerete,
   Zigbee2MQTT → SIG-B2MQTT, Claude → "Clawed", MacBook → Macbook,
   c't 3003 → CT-3003. A misheard name can take the next word with it
   (Geräte).
   Control words (correct without prompt; must stay correct): Home Assistant,
   Proxmox, Ryzen 9, Docker, Raspberry Pi 5, Apple Silicon, Whisper, MCP,
   USB-C.
2. **English drift:** lokal → Local, per → Pair, quotes around "Clawed",
   "Pair API", "Home Assistant". Occurs despite fixed German, inside the run
   of English terms. An English prompt wrapper (FUTO's `Glossary`) may
   worsen it.
3. **Style:** hyphens dropped (Proxmox Server, Docker Container, MCP
   Protokoll), vier → 4, gibt's → gibt es. Whisper imitates prompt style; a
   German sentence with hyphenated compounds may restore hyphens, a bare list
   won't.
4. **Acoustic (not dictionary):** Leerlauf → Lärlauf, 23,5 → 23,3 (silent
   number error). Likely the small base model.

Consequences:
- Prompt is the main tool. Garbled forms like "SIG-B2MQTT" are unlikely to be
  stable, so replacements would chase variants — leave them out of a first
  version. Exception: stable garbles (see spike results, "CT-3003").
- Entries are exact written forms (case, apostrophe, digits: `c't 3003`,
  `MacBook`, `Zigbee2MQTT`); the validator must allow them.
- Five entries are far below the token budget.

## Spike results (2026-12-17)

whisper-cli from the vendored whisper.cpp (v1.9.3), Mac CPU (no Metal/BLAS),
`ggml-base-q5_1.bin`, `-l de -nt -bs 1` (greedy, like the app; fallback and
`no_context` at defaults on both sides). Audio: y20k reading the test sample
on the Pixel (42.8 s, 16 kHz mono). One take, one run per variant.

Prompts:
- (1) list: `Zigbee, Zigbee2MQTT, Claude, MacBook, c't 3003`
- (2) FUTO: `(Glossary: Zigbee, Zigbee2MQTT, Claude, MacBook, c't 3003)`
- (3) sentence: `Im Text kommen vor: Zigbee, Zigbee2MQTT, Claude, MacBook und c't 3003.`

| | (0) none | (1) list | (2) FUTO | (3) sentence |
|---|---|---|---|---|
| Zigbee-Geräte | SIG-BIG-Geräte | ✓ | Zigbee Geräte | ✓ |
| Zigbee2MQTT | SIG-B2MQTT | ✓ | ✓ | ✓ |
| Claude | ✓ | ✓ | Claud/API | ✓ |
| MacBook | Macbook | ✓ | ✓ | ✓ |
| c't 3003 | CT-3003 | CT-3003 | CT-3003 | CT-3003 |
| hyphens (Docker-Container, MCP-Protokoll) | ✓ | ✓ | lost | ✓ |
| gibt's | gibt es | ✓ | ✓ | ✓ |
| 5 s silence | `* Musik *` | "und ein paar Leute, die sind ja nicht so gut." | `(Glossary)` | "Ich bin ein bisschen mehr als ich." |
| 1.5 s clip ("Für mein") | ✓ | "für mein" | ✓ | ✓ |

- (1) and (3) gave identical sample output: 4 of 5 targets fixed, no control
  word changed. (2) breaks words and hyphens — drop it.
- "CT-3003" is stable (phone and Mac, all variants) → a find → replace case.
- Unchanged in all variants (not prompt-fixable): Local, 23,3, Proxmox
  Server, Pi 5 → Pi, dropped "Der".
- Any prompt turns silence into plausible German, not a list echo — Handy's
  guard would miss it. The app already commits `* Musik *` today
  (`TranscriptProcessor` passes through, `commitTranscript` rejects only
  blank). → The dictionary needs a silence guard before Whisper (sample
  energy threshold, or whisper's `no_speech` probability); untested.
- Mac baseline (0) differs from the phone output above (Claude, Leerlauf
  correct here); whether the phone output was the same take is unknown.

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
- Spike done on the Mac (see Spike results). Format: list or German
  sentence? Silence guard: energy or `no_speech`? Still open: confirm the
  chosen format on the phone; optional reference run on a larger model.
