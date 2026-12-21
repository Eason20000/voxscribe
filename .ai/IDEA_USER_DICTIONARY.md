# Idea — User dictionary (V2 (c))

*Status: design decided (see Decisions), not yet planned. Last updated 2026-12-19.*

Names and jargon Whisper misspells. Sections above "Decisions" are the research
behind them; where they differ, the decisions count.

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
  (`WhisperBridge.transcribe` strips only `[…]` annotations,
  `commitTranscript` rejects only blank). → The dictionary needs a silence guard before Whisper (sample
  energy threshold, or whisper's `no_speech` probability); untested.
- Mac baseline (0) differs from the phone output above (Claude, Leerlauf
  correct here): different takes, so phone vs. Mac is not comparable.

### Round 2: English speech, real silence, guards

Same setup. New Pixel clips: English sentence "I use Zigbee2MQTT and ask
Claude on my MacBook" (7.2 s), room silence (6.2 s, mean −67 dB), fabric
rubbing (6.7 s, mean −35 dB). VAD: whisper.cpp `--vad` with
`ggml-silero-v5.1.2.bin` (885 KB).

| Clip | none | `-nth 0.2` | VAD |
|---|---|---|---|
| English, `-l en` / auto | ZikB2MQTT; list and sentence both ✓ | — | — |
| room silence | `* Musik *` / `[Tonkopf]` / `[Motor]` | same | empty |
| fabric noise | `* Stöhnen *` / `[Wirkliche Musik]` / `[Motor]` | same | empty |
| digital zeros | free text (round 1) | — | empty |
| 1.5 s "Für mein" | ✓ | ✓ | ✓ |
| full sample | ✓ | — | worse |

(Clip rows: no prompt / list / sentence.)

- Format: the German sentence wrapper does not hurt English; list and
  sentence tie again. → **List** (file = what Whisper sees, no wrapper
  language, simpler).
- Energy threshold ruled out: fabric noise (−35 dB) ≈ speech (−31 to −33 dB).
- `no_speech_thold` has no effect, even at 0.2.
- VAD blocks every speechless clip with or without prompt and keeps short
  speech. As a segmenter it degrades the full sample (Epicylicon, Learlauf,
  "also und", "Mehr dazu gibt's" lost). → **VAD as yes/no gate only**:
  `whisper_vad_detect_speech` (`whisper.h`), then transcribe the uncut
  audio. Gate mode untested.
- Real silence/noise gives sound annotations; only digital zeros gave free
  text (mic privacy toggle may deliver zeros — unchecked).
- The gate helps without a dictionary too: `[…]` annotations are stripped
  already, but asterisk ones like `* Musik *` are committed today. Now its
  own task, `F: Speech check` (`.ai/WORK_PLAN.md`).
- VAD model would ship in the APK. Silero licence: MIT (checked
  2026-12-17); F-Droid precedent in the work plan.
- Rounds 1–2 ran on whisper.cpp v1.9.3. Re-run of list prompt on v1.9.6:
  English and no-prompt outputs identical; German sample keeps the target
  words but loses the hyphens again — the prompt's hyphen effect is fragile.

### Round 3: the prompt on silence, whispering (2026-12-19)

whisper.cpp v1.9.6, otherwise the same setup. 10 speechless clips (room
silence, fabric noise, breath, pauses; partly cut from the same recordings):

- No prompt: only annotations (`[…]` or `*…*`), no invented words.
- List: "Zwei" in 3 of 10, otherwise annotations. Sentence: free text in 1 of 10.
- Whispered clips: similar or better with a prompt.
- → **The speech check picks the prompt, not whether Whisper runs:** speech →
  with the list, no speech → without. A missed whisper then loses only the
  list's help. Replaces the gate from round 2; the check is in
  `WhisperBridge`, logged only (`F: Speech check`).

### Comparable apps: name and size (2026-12-20)

- Superwhisper ("Vocabulary"): keep it short, too many words can confuse the
  model — superwhisper.com/docs/get-started/interface-vocabulary
- Spokenly (Whisper prompt): under 900 characters —
  spokenly.app/docs/whisper-prompting
- VoiceInk ("Vocabulary"): all words in the prompt, plus phonetic correction of
  the transcript — github.com/Beingpax/VoiceInk
- Handy ("Custom Words"): in the prompt; fuzzy correction (A–Z and digits only)
  just for models without one — github.com/cjpais/Handy
- Wispr Flow ("Dictionary"): bulk import of up to 1,000 entries, mechanism not
  documented — docs.wisprflow.ai/articles/8955301725
- Whisper reads only the last 224 prompt tokens —
  developers.openai.com/cookbook/examples/whisper_prompting_guide
- → Large lists would need correction after transcription; not planned.

### Token limit (2026-12-20)

whisper.cpp takes 223 prompt tokens and keeps the **end** of a longer prompt, so
the first entries are lost without notice. Counted with Whisper's vocabulary
(the same for all multilingual models), entries joined with ", ":

| List (repeated until full) | characters per token | entries that fit | at 600 characters | at 500 bytes |
|---|---|---|---|---|
| ct3003 test list | 2.5 | 43 | 56 | 39 |
| jargon DE/EN | 2.8 | 54 | 61 | 43 |
| names, international | 2.2 | 32 | 45 | 30 |
| Russian | 2.1 | 39 | 60 | 23 |
| codes ("XR-7731-B") | 1.7 | 40 | 84 | 54 (too many) |

How others handle it (source code read 2026-12-20):

- FUTO Keyboard: the whole personal dictionary as `(Glossary: …)`, no limit, no
  notice — github.com/futo-org/android-keyboard, `MultiModelRunner.kt`
- VoiceInk: no limit, relies on whisper.cpp — `LibWhisper.swift`
- Handy: its engine counts tokens and drops words from the end of the list, "Whisper
  natively keeps the LAST tokens, which would drop the highest-priority terms";
  only a log line — github.com/handy-computer/transcribe.cpp,
  `src/arch/whisper/model.cpp`
- OpenWhispr: warns in the UI from 550 characters, measured 2.3–2.9 characters per
  token, doesn't trim the user's own words — github.com/OpenWhispr/openwhispr,
  `src/utils/dictionaryPromptCap.js`
- faster-whisper: `hotwords` keeps the start, `initial_prompt` the end —
  github.com/SYSTRAN/faster-whisper, `transcribe.py`
- → 500 bytes in settings (close to OpenWhispr's value, a bit more cautious since
  we state how many fit), exact count at dictation as in Handy.

Whispering (github.com/EpicenterHQ/epicenter, `dictionary.rs`) uses the same file
format, one word per line, plus `heard -> written` for replacements — a candidate
syntax if replacements come.

## Decisions (y20k, 2026-12-19)

- **File:** plain UTF-8 text, one entry per line. Blank lines are ignored, lines
  starting with `#` are comments. One list for all languages.
- **Words only** in the first version. Replacements (`CT-3003 → c't 3003`) can
  follow later without breaking existing files.
- **Faulty file:** not used at all, dictation still goes through, the user is
  warned. Faulty = not text, empty, a line too long, file
  over 64 KB. Too much text overall is not a fault (y20k, 2026-12-20): the
  entries from the top that fit are used, the settings row says how many.
- **Name in the app** (y20k, 2026-12-20): "Custom words" / "Word list file" —
  "dictionary" suggests a huge file.
- **Warning:** briefly in the panel, in the slot of "Nothing recognized", after
  every dictation while the problem lasts. The exact reason is in settings
  ("line 12 is too long", "file not found"). No permanent banner.
- **Reading:** fresh for every dictation, off the main thread. No cache.
- **Switch:** none. Picking a file turns the dictionary on, removing it off.
- **Edit** (y20k, 2026-12-21): first entry of the word list dialog in settings.
  `ACTION_EDIT` only, with the file's URI and read + write grant; message if no
  app handles it. Not `ACTION_VIEW`: it also reaches apps that only show the file
  (Chrome, HTML Viewer) or import a copy (Fossify Notes). Not `ACTION_SEND`: that
  hands over a copy. The pick therefore asks for write access too; Voxscribe never
  writes itself. Markor and billthefarmer's Editor take `EDIT` and write back,
  Material Files writes back but only takes `VIEW`, Quillpad takes neither.
- **Prompt:** comma-separated list; the speech check picks it (round 3).

## To measure

- On the phone: "Edit" with y20k's editor.
- "Zwei" on silent clips again with y20k's real list → does the Silero model stay?
- On the phone: recognition with the list, the speech check's time.

## Later: edit the list inside Voxscribe (2026-12-21, not planned)

A text field with the whole list and "Save", the same for every user; it could
also create a new list, which today takes a text file made elsewhere. Reverses
"Voxscribe never writes itself": a failed save must not damage the file, a file
changed elsewhere in the meantime must not be overwritten unseen, and a list with
read-only access can't be edited.
