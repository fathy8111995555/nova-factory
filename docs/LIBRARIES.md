# Libraries for Nova

Source of the vetting: docs/engineers/scout.md (shallow clone, LICENSE read, pattern scan for telemetry; nothing built or run). Rules: free and open source only, license kept when bundled, pinned to the commit below, no telemetry, main stays green. Models are downloaded inside the app from their official release pages, not committed to git (GitHub file limit is 100 MB per file).

| Library | License | Pinned commit | Purpose | Status on main |
|---|---|---|---|---|
| Tesseract4Android | Apache-2.0 | 15c534717b1c | Offline OCR, Arabic with ara.traineddata (tessdata_fast, Apache-2.0) | On branch integrator/ocr (integrator owns it). Not duplicated here. Needs android.useAndroidX=true. |
| llama.cpp | MIT | 616c931e4b6e | On-device GGUF model | Not added. Needs an NDK/CMake build and a model download flow. Use only the core library, never its curl-pipe-sh installer. Until then Ollama is the local model. |
| whisper.cpp | MIT | b028db2ee0a4 | Offline speech to text, Arabic | Not added. Same native build need. Model download in-app. |
| sherpa-onnx | Apache-2.0 | 073310f639f5 | Offline speech, VAD, keyword spotting, TTS | Not added. Check each model's license (especially Arabic) first. |
| vosk-api | Apache-2.0 | 784245015dcb | Light offline speech to text | Not added. Arabic model licenses are not all confirmed and accuracy for Egyptian Arabic is weak. Whisper or sherpa-onnx come first. |

Not approved: droidrun (telemetry code), MediaPipe LLM (no vetted Android sample).

Each native library will be added on its own branch with a green CI run and an emulator check before it is merged. Nothing here has been tested on a phone.

## Update 2026-12-02 (scout): license verdicts since the table above

Source: docs/engineers/scout.md. Metadata and pattern review only. Nothing built or run, nothing tested on a phone.
- Silero VAD: MIT, READY. Use whisper.cpp's built-in VAD at commit b028db2ee0a4.
- Whisper ggml (ggerganov/whisper.cpp on Hugging Face, MIT): pin by repo sha 5359861c739e955e79d9a303bcbc70fb988958b1 and verify the sha256 values listed in scout.md. Multilingual files only (no .en) for Arabic.
- Clean-license Arabic STT: no model found that is clean AND Egyptian AND small. Clean choices are stock Whisper or Common Voice fine-tunes (CC0 data, MSA-leaning).
- NOT CLEAN (data terms unresolved or GPL data): MAdel121 and IbrahimAmin Egyptian fine-tunes, oddadmix whisper-small-arabic-dialectal-v2 and its sherpa conversion pantinor/sherpa-whisper-small-arabic-dialectal-v2 (training set lahgtna-v3-small has no license or sources listed).
- Piper Arabic TTS: NOT CLEAN (espeak-ng GPL, dataset unlicensed). The offline JS voice pack (Nabra + onnxruntime-web) bundles espeak-ng WASM, which is GPL-3.0-or-later per the nabra-tts README.
- Tesseract4Android: cz.adaptech.tesseract4android:tesseract4android:4.9.0 from JitPack (Apache-2.0), not Maven Central. Needs separate tessdata files.
- onnxruntime source scan: unverifiable from the scout environment. Verify the Maven AAR checksum and scan it before use.
