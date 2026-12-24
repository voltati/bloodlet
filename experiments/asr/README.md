# Offline speech recognition in Blood

This Linux experiment runs feature extraction, graph and token validation, greedy decoding and text assembly in Blood. ONNX Runtime executes the neural networks. The Android app still uses sherpa-onnx.

## Reproduce the checks

Use Blood 0.0.19 and host Clang 16+ on Linux x86-64. From the repository root:

```sh
cd experiments/asr
blood test --engine vm
```

All 17 VM tests passed without model files or ONNX Runtime. For native inference, follow the [preparation instructions](../../README.md#build-from-source) to populate `app/src/main/assets/{tiny,parakeet}`. Install the Linux CPU build of ONNX Runtime separately (tested with 1.32.0, C API 17). Set `LD_LIBRARY_PATH` to the directory containing **`libonnxruntime.so`**, using an unversioned symlink if necessary. Set `BLOOD_CC` to override the host compiler. From `experiments/asr`:

```sh
LD_LIBRARY_PATH=/path/to/onnxruntime/lib blood run --dev blood_asr.main -- ../..
```

[smoke.blood](smoke.blood) reads [italiano.pcm](../../app/src/androidTest/assets/italiano.pcm) (16 kHz mono PCM16LE, synthesized with Piper `it_IT-paola-medium`, CC0 dataset). It requires at least seven of ten distinct reference words, reopens each model through neutral file names and checks rejection of an incompatible decoder. Missing inputs or runtime fail the run.

| INT8 export | Original and reopened | Transcript |
|---|---:|---|
| Whisper Tiny multilingual | 9/10 | Ciao, oggi è una bella giornata. Drazzi per il messaggio. |
| NeMo Parakeet TDT 0.6B v3 | 10/10 | Ciao, oggi è una bella giornata. Grazie per il messaggio. |

These scores cover one fixture. Only these two exports were verified. [Graph checks](graphs.blood) require compatible metadata, tensor shapes and token IDs: multilingual Whisper with 80 mel bands and an Italian or English prompt, or NeMo RNN-T/TDT with 80 or 128 bands and per-feature normalization. Input is limited to 26 seconds per call.

## Optional benchmark against sherpa-onnx

[benchmark.blood](benchmark.blood) uses the same local weights and PCM as the smoke test. Only `--benchmark` loads sherpa-onnx. Use the `lib/` directory from the official [sherpa-onnx 2.0.4 Linux x64 shared CPU archive](https://github.com/k2-fsa/sherpa-onnx/releases/download/v2.0.4/sherpa-onnx-v2.0.4-linux-x64-shared-no-tts-lib.tar.bz2) outside the repository. Archive SHA-256: `dcf27991f0c4becbc631087df6bb7459ebd9a87cbf7d92d5fbd4c77a7ba61293`. It supplies `libsherpa-onnx-c-api.so` and `libonnxruntime.so` (1.28.2). The benchmark checks that both implementations resolve the same `OrtGetApiBase` address.

All timing runs used the original `parakeet/encoder.int8.onnx` with SHA-256 `269c3819b33395c9a85b68afa6378d76cb52ccb2f38cb9e657285c23e0a1ebe8`. The updated encoder published on 24 December 2026 (`75746d7d8c3c386eb12e4a853f97bc821c577f2635aba078777ed3466c5dfd2f`) produced the same transcript in the smoke test. Check the local file before comparing timings. From `experiments/asr`:

```sh
sha256sum ../../app/src/main/assets/parakeet/encoder.int8.onnx
LD_LIBRARY_PATH=/path/to/sherpa-onnx/lib taskset -c 4,6 blood run --release blood_asr.main -- ../.. --benchmark
```

Choose two physical cores available on your machine for `taskset`. Append `whisper` or `parakeet` to run a single model. Tests ran on Linux x86-64 with an Intel Core 7 240H, Blood 0.0.19 release, two CPU threads, greedy decoding and the Italian Whisper prompt. Both paths produced identical transcripts for each model.

After a discarded first round, the program alternates the order of the two implementations for six pairs, keeping one recognizer open at a time. It measures creation separately, discards the first decode after each open, then times three PCM-to-text calls (18 warm samples per implementation and model). First run:

| Median milliseconds [Q1–Q3] | Blood + ORT | sherpa-onnx + ORT |
|---|---:|---:|
| Whisper Tiny, open | 450.8 [431.5–457.0] | 403.8 [317.2–477.3] |
| Whisper Tiny, warm | 376.5 [352.6–407.4] | 374.7 [315.4–456.7] |
| Parakeet TDT v3, open | 1566.8 [1349.9–1632.4] | 1448.2 [1441.1–1518.9] |
| Parakeet TDT v3, warm | 688.2 [641.9–728.9] | 685.8 [634.8–726.3] |

Two repeat runs, in milliseconds (Blood / sherpa-onnx):

| Median | Second run | Third run, emulator stopped |
|---|---:|---:|
| Whisper Tiny, open | 478.9 / 467.1 | 421.8 / 419.2 |
| Whisper Tiny, warm | 400.5 / 437.8 | 409.5 / 433.9 |
| Parakeet TDT v3, open | 1609.1 / 1726.5 | 1307.1 / 1312.8 |
| Parakeet TDT v3, warm | 799.6 / 817.6 | 653.7 / 668.3 |

Blood had lower warm medians in both repeats and slightly higher medians in the first run. The interquartile ranges overlapped in each comparison. One 3.36-second clip on a shared host with varying memory pressure and uncontrolled filesystem caching gives limited evidence of a speed difference. Android performance remains unmeasured.

## Android and upstream work

The [JNI entry points](../asr-android/jni.blood), [API helpers](../asr-android/jni_api.blood) and [fallback](../asr-android/jni_fallback.blood) are archived separately, outside this package. They were checked only with separate stubs. The `std.Unsafe` and `Ort` requirements still need to propagate through JNI helpers and entry points. No Android linking or device validation was done for this experiment.

Reference implementations: [sherpa-onnx 2.0.4](https://github.com/k2-fsa/sherpa-onnx) and [kaldi-native-fbank 1.23.3](https://github.com/csukuangfj/kaldi-native-fbank) (Apache-2.0). [ONNX Runtime](../../app/src/main/res/raw/ort_license.txt) and [OpenAI Whisper](../../app/src/main/res/raw/whisper_license.txt) use MIT. [NVIDIA Parakeet](https://huggingface.co/nvidia/parakeet-tdt-0.6b-v3) uses [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/). Both ONNX conversions and INT8 quantization are from sherpa-onnx.
