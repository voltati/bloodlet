<p align="center">
  <img src="docs/media/icon.png" width="92" alt="">
</p>
<h1 align="center">Bloodlet</h1>
<p align="center"><strong>Hold to speak. Release to type.</strong><br>
Offline dictation for Android, with a floating button that follows your keyboard.</p>
<p align="center">
  <a href="https://github.com/voltati/bloodlet/releases/latest"><strong>Download the APK</strong></a>
  &nbsp;·&nbsp; <a href="#bring-your-own-model">Import a model</a>
  &nbsp;·&nbsp; <a href="#build-from-source">Build from source</a>
  &nbsp;·&nbsp; <a href="docs/italiano.md">Italiano</a>
</p>

<p align="center">
  <img src="docs/media/themes.gif" width="29%" alt="Holding the red drop to record, then swiping through Pixel, Metal, Glass and Ametista">
  &nbsp;
  <img src="docs/media/settings-en.png" width="29%" alt="Settings for dictation, app visibility, insertion and history">
  &nbsp;
  <img src="docs/media/import.gif" width="29%" alt="Selecting a Whisper ZIP from Android Files and seeing the imported model selected">
</p>
<p align="center">
  <a href="docs/media/themes.mp4">Watch the theme demo</a> ·
  <a href="docs/media/import.mp4">Watch a model import</a>
</p>

Bloodlet transcribes speech on your phone. The APK includes two speech models, so the first dictation works in airplane mode. No account, API key or network permission is required.

## Install

1. Download [Bloodlet v1.0.1 for ARM64](https://github.com/voltati/bloodlet/releases/download/v1.0.1/Bloodlet-v1.0.1-arm64.apk) on a device running **Android 9 or later**. This release APK is about **770 MiB** with both models included. Local builds can differ in size. [Checksums](https://github.com/voltati/bloodlet/releases/download/v1.0.1/SHA256SUMS)
2. Open the APK and allow installation from that source if Android asks. Open Bloodlet and grant microphone access.
3. Hold the drop, speak, then release to transcribe. Swipe up until the trash icon appears and release to cancel. A dictation can last up to two minutes.

> **Coming from a Goccia debug build?** Export your custom `.goccia` themes and copy any transcripts you want to keep **before uninstalling**. Bloodlet uses the same package ID with a new release signing key. Android requires removing the debug build first, which erases local app data.

### Dictate in another app

Turn on **In other apps** and enable **Bloodlet · Automatic dictation** in Android Accessibility. Return to Bloodlet, then focus a text field in another app. Hold the floating drop and keep that field focused while Bloodlet transcribes.

- **App visibility** limits the drop to selected apps or excludes specific apps.
- **Direct insertion** writes at the cursor. Turn it off to copy the result instead. Incompatible editors may also send the result to the clipboard. Replacing text in a rich editor can remove formatting.
- **Above the keyboard** follows the keyboard when Android reports its position. Drag the drop to position it manually. Choose 100%, 125%, 150% or 200% in Settings.

Accessibility is optional. It allows Bloodlet to inspect the active editor and change text. Fields marked as passwords are excluded. Android may restrict Accessibility for sideloaded apps. Only grant it to a build you trust. To revoke access, use Android Settings.

## Choose a model

| Model | Best for | Language |
|---|---|---|
| Parakeet TDT 0.6B v3 | Switching languages between dictations | Automatic detection across 25 languages |
| Whisper Tiny | Devices with less available memory | English or Italian, following the app language |

Bloodlet follows Android’s language setting, with English as the fallback. Android 13 and later also offer a per-app language choice. The first transcription can take longer while the model loads. Bloodlet can cache about 641 MiB for Parakeet and 99 MiB for Whisper. If storage is low, it can read the built-in models directly from the APK.

### Bring your own model

Open **Settings → Model → Import model ZIP** or drag one ZIP from a compatible file manager onto the Model screen. Use a trusted **sherpa-onnx offline** export. Bloodlet checks the archive and opens the recognizer in a separate process before selecting it. You can switch back to a built-in model at any time.

| ZIP contents | Required files |
|---|---|
| Whisper | `tiny-encoder.int8.onnx`, `tiny-decoder.int8.onnx`, `tiny-tokens.txt` |
| Parakeet TDT | `encoder.int8.onnx`, `decoder.int8.onnx`, `joiner.int8.onnx`, `tokens.txt` |

Use the ZIP root or one enclosing folder. Whisper also accepts matching `base-`, `small-` or unprefixed filenames. Floating-point `.onnx` files can omit `.int8`. Keep one set of matching weights and tokens. A standalone `.onnx`, `.gguf`, `.bin` or `.tar.bz2` file will not work.

To try the importer with the Whisper files from [the build instructions](#build-from-source):

```sh
zip -j whisper.zip app/src/main/assets/tiny/*
```

Only one imported model is stored at a time. A successful import replaces the previous one. The app keeps its own private copy; removing it leaves your source ZIP intact. Allow space for the ZIP, extracted files and 512 MiB of free space. [Archive rules and tests](native/src/model_import.blood)

Bloodlet uses the original sherpa-onnx library for all speech recognition. The separate [offline recognition experiment](experiments/asr) explores greedy decoding in Blood with ONNX Runtime and is excluded from the app build.

## Themes and privacy

Swipe across the drop to switch between nine themes. Tap **Themes → Edit** to preview and tune the home and floating versions independently. The editor simulates speech without turning on the microphone. Export a theme as a self-contained `.goccia` file or try [Ametista](native/res/raw/ametista.goccia), [Eclissi](native/res/raw/eclissi.goccia) or [Aurora](native/res/raw/aurora.goccia).

To create a theme with a coding assistant, open this repository and ask it to use [the `goccia-theme` skill](.agents/skills/goccia-theme/SKILL.md). It includes a [format guide](.agents/skills/goccia-theme/references/formato.md), three examples and a Blood validator. Try: “Create a `.goccia` theme with petals that open as I speak and a small glass lens above the keyboard.”

Bloodlet processes microphone audio in memory. It does not save recordings. **Save history** keeps the last 50 transcripts in private app storage, excluded from Android backup. Turning it off stops future saves. **Clear history** removes existing entries after confirmation. The Android clipboard and apps receiving your text have their own retention policies.

## Build from source

Linux x86-64, JDK 21, Android SDK 35, NDK `28.2.13676358`, host Clang 16+, [Blood](https://github.com/anomalyco/blood) `0.0.19`, `curl`, GNU `sha256sum`, GNU tar and bzip2. Set `ANDROID_HOME` and `JAVA_HOME`. The build looks for Blood in `~/.blood/toolchains/v0.0.19/blood` or on `PATH`; `BLOOD` and `ANDROID_NDK_HOME` override those paths. `BLOOD_CC` overrides the host compiler for build tools separately from the Android NDK.

```sh
git clone https://github.com/voltati/bloodlet.git
cd bloodlet
~/.blood/toolchains/v0.0.19/blood run --release prepare/prepare.blood
./gradlew :native:assembleDebug
```

[Preparation](prepare/prepare.blood) checks the SHA-256 digest of sherpa-onnx and both model archives. Set `GOCCIA_CACHE` to change the default `build/models` cache. New Parakeet downloads use the encoder published on 24 December 2026. A cached `parakeet.tar.bz2` matching the previous pinned digest keeps the earlier encoder.

The debug APK is `native/build/outputs/apk/debug/native-debug.apk`. `:native:assembleRelease` produces an unsigned ARM64 APK. The release key is kept outside this repository.

```sh
(cd native/build/blood-arm/src && ~/.blood/toolchains/v0.0.19/blood test --engine vm)
(cd native/build/blood-arm/bridge && ~/.blood/toolchains/v0.0.19/blood check)
~/.blood/toolchains/v0.0.19/blood run native/loc/loc.blood
```

The [Blood core](native/src) owns layout, input, rendering commands, theme evaluation, recording state, model selection and archive validation. The [JNI adapter](native/bridge) is also Blood. The [Android bridge](native/platform) binds the core to Android views, services, storage and sherpa-onnx.

[Build tools](audio/tool) compile the libraries for ARM64 by default. For x86-64 emulator tests, run `./gradlew -PbenchX86=true :native:assembleDebug :native:assembleDebugAndroidTest`. This debug build uses [LLVM retargeting](audio/retarget) and [SIMD helpers](audio/vector). The [line counter](native/loc) reports app sources separately from Blood tests and excludes tools and experiments.

## Credits

- [NVIDIA Parakeet TDT 0.6B v3](https://huggingface.co/nvidia/parakeet-tdt-0.6b-v3) · [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/). ONNX export and INT8 quantization by sherpa-onnx.
- [OpenAI Whisper](https://github.com/openai/whisper) · MIT. Tiny ONNX INT8 conversion by sherpa-onnx.
- [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx) · Apache 2.0; [ONNX Runtime](https://github.com/microsoft/onnxruntime) · MIT; [DM Sans](https://github.com/google/fonts/tree/main/ofl/dmsans) · OFL; [Blood](https://github.com/anomalyco/blood) · MIT. [Bundled notices](app/src/main/res/raw)
- The Italian test fixture uses Piper `it_IT-paola-medium` (CC0 dataset), resampled to 16 kHz. It is included in the test package only.
