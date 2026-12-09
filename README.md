README
======

# Voxscribe - Offline Voice Input Keyboard
<img src="https://codeberg.org/y20k/voxscribe/raw/branch/main/metadata/en-US/images/icon.png" width="192" />

**Version 1.0 ("Boing Boom Tschak")**

Voxscribe is an offline voice-input keyboard (input method) for Android. Hold the mic button to record; your speech is transcribed entirely on-device with [whisper.cpp](https://github.com/ggerganov/whisper.cpp) using a Whisper model file you supply yourself, and the result is written into the focused text field.

Voxscribe is free software. It is published under the [MIT open source license](https://opensource.org/licenses/MIT). Want to help? Please check out the notes in [CONTRIBUTE.md](https://codeberg.org/y20k/voxscribe/src/branch/main/CONTRIBUTE.md) first.

## Install Voxscribe
You can install Voxscribe via F-Droid.

[<img src="https://fdroid.gitlab.io/artwork/badge/get-it-on.png" alt="Get it on F-Droid" height="80">](https://f-droid.org/packages/org.y20k.voxscribe/)

## Setup
Voxscribe does not ship a speech model. You download one yourself and point the app at it.

1. Download a Whisper model file in GGML format from the Hugging Face repository [ggerganov/whisper.cpp](https://huggingface.co/ggerganov/whisper.cpp/tree/main):
   - `ggml-base-q5_1.bin` (~60 MB), the recommended default
   - `ggml-small-q5_1.bin` (~190 MB), better quality but slower
   - `ggml-tiny-q5_1.bin` (~32 MB), for older or weak devices

   Use a multilingual model only. The `.en` (English-only) variants break both language modes.
2. Open Voxscribe, tap **Model file**, and pick the file you downloaded.
3. Under **Setup**, tap **Enable Voxscribe keyboard** and turn Voxscribe on in the system keyboard settings.
4. Under **Setup**, tap **Microphone permission** and allow recording. You can also grant it the first time you hold the mic button.
5. In any text field, switch to Voxscribe with the keyboard's mic button or the system input-method switcher, then hold the mic button to record and release to insert the transcript.

## Features
- Offline, on-device transcription, so nothing leaves your phone
- Push-to-talk: hold to record, release to transcribe
- Editing keys on the panel: backspace (tap for one character, hold to delete word by word) and space
- Hold the space key to insert a comma, period, question mark or exclamation mark
- Swipe sideways across the empty part of the panel to move the cursor, like sliding along a space bar
- Double-tap the empty part of the panel to break the line, in fields that take more than one line
- Two favourite languages to switch between on the panel, or automatic language detection
- Light and dark themes, plus Material You dynamic colors

## A word on privacy
Voxscribe works entirely on your device. Your speech is recorded while you hold the mic button, transcribed locally by whisper.cpp. There is no web service behind Voxscribe. The Whisper model stays wherever you saved it. The only permission Voxscribe requests is microphone access, needed to record your voice. Voxscribe does not hold the `INTERNET` permission. It cannot transmit data.

## Build from source
Voxscribe bundles whisper.cpp as a git submodule, so clone with submodules included:

```
git clone --recurse-submodules https://codeberg.org/y20k/voxscribe.git
```

If you already cloned without them, run `git submodule update --init` once inside the project. A plain source archive (ZIP) does not include the submodule, and the native build then fails with a missing `external/whisper.cpp/CMakeLists.txt`. Building also needs the Android NDK and CMake, which Android Studio installs on first sync.

## Verify APK
APKs published on Codeberg Releases are signed with the following certificate.

```
SHA-256: 61:05:14:5F:84:E5:CB:D6:97:F0:F6:E1:2C:97:77:04:2E:9B:2D:B6:67:A7:FF:0D:A4:12:F6:74:35:31:6D:D8
```

## Screenshots
[<img src="https://codeberg.org/y20k/voxscribe/raw/branch/main/metadata/en-US/images/phoneScreenshots/01.png" width="240">](https://codeberg.org/y20k/voxscribe/raw/branch/main/metadata/en-US/images/phoneScreenshots/01.png) [<img src="https://codeberg.org/y20k/voxscribe/raw/branch/main/metadata/en-US/images/phoneScreenshots/02.png" width="240">](https://codeberg.org/y20k/voxscribe/raw/branch/main/metadata/en-US/images/phoneScreenshots/02.png) [<img src="https://codeberg.org/y20k/voxscribe/raw/branch/main/metadata/en-US/images/phoneScreenshots/03.png" width="240">](https://codeberg.org/y20k/voxscribe/raw/branch/main/metadata/en-US/images/phoneScreenshots/03.png)
