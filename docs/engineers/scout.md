# Scout log (code scout)

Vetting method: shallow git clone of public repo, LICENSE read, pattern scan for telemetry/analytics/firebase/sentry and curl-pipe-sh or base64-exec. Pattern scan only, not a full audit. Nothing built or run on emulator.
Date: 2026-11-30. Rule: keep each license file and notice when bundling. Pin to the commit listed.

## Vetted
| Item | URL | Commit | License | Use in Nova |
|---|---|---|---|---|
| llama.cpp | https://github.com/ggml-org/llama.cpp | 616c931e4b6ea7dc8d3f59e2e056d056ffcbd8af | MIT | On-device GGUF LLM, see docs/android.md in that repo |
| whisper.cpp | https://github.com/ggml-org/whisper.cpp | b028db2ee0a4cba654c1699b0f5400d515227365 | MIT | Offline speech-to-text, multilingual (Arabic). Use small/base models on phone |
| vosk-api | https://github.com/alphacep/vosk-api | 784245015dcbffe7a1b77be6fe779ed89191d33a | Apache-2.0 (COPYING, check header) | Light offline streaming ASR, android/ dir. Each model has its own license: check Arabic model before use |
| Tesseract4Android | https://github.com/adaptech-cz/Tesseract4Android | 15c534717b1cb58261b58d4e4c1200c7f81f668c | Apache-2.0 | Offline OCR, Arabic via traineddata. Only dep: androidx.annotation |

Cautions:
- llama.cpp: new app/ dir and README use a curl-pipe-sh installer (llama.app/install.sh). Do NOT use or copy it. Use only the core library.
- Download models only from their official release pages, record license per model.

## Not vetted yet (leads)
goehou/Juyu-phone-agent, joungminsung/OpenPhoneUse, Phyllon-Tech/android_agent, GiggleWang/MobileAgent-Android, imoonkey/closepaw, Google MediaPipe LLM Inference (check Google telemetry/Play services deps).

## Next
MediaPipe vetting, an accessibility-automation reference, Arabic model licenses.

## Batch 2 (2026-11-30, same method, pattern scan only, nothing built or run)
| Item | URL | Commit | License | Idea |
|---|---|---|---|---|
| sherpa-onnx | https://github.com/k2-fsa/sherpa-onnx | 073310f639f5d368678de54bd83275d3247bd367 | Apache-2.0 | Offline ASR + VAD + keyword spotting + TTS on Android (android/SherpaOnnxTts, SherpaOnnxVadAsr, SherpaOnnxKws, SherpaOnnxAar). Check each model license, esp. Arabic, before bundling |
| Open-AutoGLM | https://github.com/zai-org/Open-AutoGLM | 86f55382982fb054e8fc98ca80609dff8a2cdc3c | Apache-2.0 | Design reference for screenshot-to-action loop and prompts. Host-side adb tool, do not embed. Its model weights have a separate license, unchecked |
| android_world | https://github.com/google-research/android_world | 55ddaf5edc6f6c25673aed343907d5b9dca66f84 | Apache-2.0 | Borrow task definitions for emulator regression tests (host side only) |
| tessdata_fast | https://github.com/tesseract-ocr/tessdata_fast | main | Apache-2.0 | ara.traineddata for Tesseract4Android Arabic OCR |

Flagged / not approved:
- droidrun/droidrun e34004270a9d7b68824b94a3a5ba6698cefea69d (MIT) has telemetry code (mobilerun/telemetry/phoenix.py, arize-phoenix dependency). Read-only idea reference, do not depend on it.
- MediaPipe google-ai-edge/mediapipe 7f293880ced0c1098d6d883a05f014179b6c6149 and mediapipe-samples b74eeb6d4952d97f244e03fefe4513637e59210f (both Apache-2.0): no Android LLM sample exists now, so Android LLM path is unvetted. Prefer llama.cpp.

## Skills search (2026-11-30, one search, requested by Fa via main)
Method: web search for SKILL.md style agent skills, shallow clone, LICENSE read, read SKILL.md and every script, grep for network calls, exec, install steps, secrets, telemetry and prompt-injection phrases. Pattern scan plus reading the small ones. This is NOT proof of safety: no skill was run, and instructions in a skill steer the model, so Nova must still ask in-app before payments, sending as Fa or destructive actions whatever a skill says. Nova should load skills as inert text, never run bundled scripts, pin the commit.

| Skill | URL | Commit | License | Verdict |
|---|---|---|---|---|
| arabic-writing (MSA + Egyptian/Levantine/Gulf/Maghrebi dialects) | https://github.com/ahmeddabak/claude-arabic-writing | 7001831e49a510f499a22368966fd14fc271b493 | MIT | CLEAN for pattern scan. 15 files, markdown only (plus an evals.json), no scripts, no URLs, no injection phrases. Has references/dialects/egyptian.md. Best fit for Fa: use as Arabic writing/translation guidance |
| fasih (Arabic copy/UX writing) | https://github.com/maherelgamil/fasih-skill | 8b9ba42c0f150db4a8da57d6f7092def65932474 | MIT | CLEAN for scan. Markdown plus 2 small Python checkers (scripts/check_text.py, check_ux_copy.py): stdlib only (re, sys, unicodedata, collections, pathlib), read a file, no network or exec. Use the markdown references; scripts optional and only as host-side tools |
| android-cli-ui-automation | https://github.com/takahirom/android-cli-ui-automation-skill | acc65f89521a3311f89e08d78e9ba6c1e4b70ba7 | Apache-2.0 | CLEAN for scan. SKILL.md + README only: adb shell input/am start/monkey recipes and the Android CLI. Useful as prompt reference for screenshot-act loops; host-side adb, not on-device. Keep its LICENSE |
| android-adb (httprunner/skills) | https://github.com/httprunner/skills (folder android-adb) | a2f2c13619bd43cf8fca5319273725c156507840 | MIT | android-adb folder is a single SKILL.md, no scripts: CLEAN for scan (adb tcpip, input, ADB keyboard base64 text). Rest of the repo NOT approved: Feishu/Bitable skills use FEISHU_APP_SECRET and network fetch, irrelevant to Nova |
| anthropics/skills | https://github.com/anthropics/skills | e4bb5d960d87126ff3b3a8af1a104b7db67560ba | Per-skill LICENSE.txt, Apache-2.0 header on most; doc-coauthoring has none; THIRD_PARTY_NOTICES.md contains GPL-type text | Official, no injection phrases or exfiltration seen, but mostly desktop/doc/web skills with Python/Node scripts (webapp-testing runs subprocess, mcp-builder uses npm install). Not relevant to a phone agent. UNAPPROVED for bundling scripts; markdown-only skills such as skill-creator format are usable as format reference only. Check each license file before copying

Rejected/unchecked from the search results: sickn33/agentic-awesome-skills, VoltAgent/awesome-agent-skills, JayRHa/AgentSkills and other large collections (hundreds of third-party skills, not individually reviewable now), malikclaw, android-use and other lead skills: UNVETTED, do not use. Arabic leads not scanned: m3taz-ahmed/aizee, abdullah-elbedwehy/3ameiah, salmandev/arabic-skills-library.

## Batch 3 (2026-11-30, shallow clone, LICENSE read, pattern scan; nothing built or run)
| Item | URL | Commit | License | Notes |
|---|---|---|---|---|
| OpenPhoneUse | https://github.com/joungminsung/OpenPhoneUse | 54a3ef025dabc8524028506b2cf7204096a8de24 | MIT | Kotlin Android app with an AccessibilityService (app/src/main/java/com/phoneuse/service/PhoneUseAccessibilityService.kt, AccessibilityTreeReader.kt), risk gate (risk/), overlay, routines, MCP. README says no server, no analytics; grep found no analytics SDKs. Best code reference for accessibility tree reading and a risk gate. RED LINE (Fa): Nova must never touch money. If a risk gate is reused it must HARD-REFUSE money actions (payments, transfers, banking/wallet apps, purchases, billing, paid plans), never ask-then-do; no payment flows may be added. Deps include play-services-location and anthropic-java: do not copy those. Copy only small files with the MIT notice kept |
| MobileAgent-Android | https://github.com/GiggleWang/MobileAgent-Android | 31e3662d4bec9d8101997a2bd6f63a2c6d04e153 | MIT | Android port of Mobile-Agent: screenshot-plan-act-reflect loop (Manager/Executor/Reflector/Notetaker). Clean scan; only network target in code is huggingface.co model downloads (ModelManifest.kt). Idea: the 4-role loop and prompts. Its optional on-device models (Qwen3-VL-2B, MiniCPM-V, SmolVLM2 GGUF) carry their own licenses, check each before use |

Vosk Arabic models, from the table on https://alphacephei.com/vosk/models (page text, not the model files): vosk-model-ar-mgb2-0.4 and vosk-model-small-ar-tn-0.1-linto list Apache 2.0. vosk-model-ar-0.22-linto-1.1.0 license not confirmed from the page. Verify against the zip's README before bundling. Accuracy is weak for the small Tunisian model (dialect), so Whisper or sherpa-onnx remain better first choices for Egyptian Arabic.

MediaPipe LLM: still unvetted. No Android LLM sample in mediapipe-samples now. Prefer llama.cpp.

## Batch 4: remaining leads (2026-11-30, shallow clone, LICENSE read, grep scan; nothing built or run; pattern scan is not proof)
RED LINE (Fa): no money features. Any reused code that has payment/purchase/banking paths must have them removed or hard-refused.
| Item | URL | Commit | License | Verdict and integrator test |
|---|---|---|---|---|
| Juyu-phone-agent | https://github.com/goehou/Juyu-phone-agent | 7810db36e2b030d0bd55c91297b106314a4caad7 | Apache-2.0 | Kotlin app, AgentAccessibilityService + DeviceController (app/src/main/kotlin/com/phoneai/agent/accessibility/). No telemetry or exec hits; network only to LLM APIs the user picks (OpenAI, Anthropic, OpenRouter, DashScope, Moonshot). Good reference for the accessibility controller. 2 files mention payment/bank words: read them before copying. Test: build on emulator, run its accessibility controller against a settings screen (open Wi-Fi settings, toggle, back) and compare with Nova |
| closepaw | https://github.com/imoonkey/closepaw | 75dae2653f5a6b25d5df51ee7008b0f830de1536 | Apache-2.0 (keep NOTICE) | Large (947 files). Privacy policy says no telemetry/analytics; grep found no analytics SDKs. Has a shell tool with a blocklist (tool/impl ShellTool, test ShellToolBlocklistTest) and 17 files mentioning payment/bank words: heavy, so use as design reference only (blocklist idea), do not import. Test: read only; port the blocklist test cases into Nova's refusal tests (blocklisted commands must be refused) |
| android_agent (Phyllon-Tech) | https://github.com/Phyllon-Tech/android_agent | cc4533e66d3f8ff45ed09010fcc318ecbbebbb7f | NO LICENSE FILE | UNSAFE TO USE: no license means all rights reserved. Flutter app. Do not copy anything |
| MediaPipe LLM Inference | https://github.com/google-ai-edge/mediapipe | 7f293880ced0c1098d6d883a05f014179b6c6149 | Apache-2.0 | Still not vetted: no Android LLM sample in mediapipe-samples now, and the Android artifact (Maven) was not scanned. Skip; use llama.cpp. Test if ever needed: load a small .task model on emulator and compare latency with llama.cpp |
| onnxruntime | https://github.com/microsoft/onnxruntime | not fetched | MIT (not verified here) | Not vetted (clone failed). Pulled in anyway by sherpa-onnx builds; check the AAR sources then |
Test line for earlier items: llama.cpp = run its Android example with a small GGUF on emulator and time one reply; whisper.cpp = transcribe a 10 s Arabic clip with the base model and check text; Tesseract4Android + ara data = OCR a screenshot with Arabic text; sherpa-onnx = run SherpaOnnxVadAsr demo on emulator mic or file; android_world = host-side only, copy 3 task definitions into Nova emulator checks.

## Batch 5 (2026-11-30, pattern scan only, nothing built or run)
- Vosk Arabic model licenses, read from the table at https://alphacephei.com/vosk/models (page text, confirm in the zip before bundling): vosk-model-ar-mgb2-0.4 Apache 2.0; vosk-model-small-ar-tn-0.1-linto Apache 2.0; vosk-model-ar-tn-0.1-linto Apache 2.0; vosk-model-ar-0.22-linto-1.1.0 is AGPL, REJECT (copyleft). Tunisian models are dialect-specific. Prefer Whisper or sherpa-onnx models for Egyptian Arabic.
- MediaPipe LLM Inference: could not inspect the Android Maven artifact (maven metadata not reachable from my tools). Stays UNVETTED, do not use. Use llama.cpp.
- llama.cpp Android example: examples/llama.android (app + lib), pinned 616c931e4b6ea7dc8d3f59e2e056d056ffcbd8af. Deps only androidx + material, no telemetry hits, abiFilters arm64-v8a and x86_64 (runs on emulator). Test: build it, load a small official GGUF pushed by adb, time one reply. Reuse only the lib JNI module, keep the MIT notice.
- whisper.cpp Android examples: examples/whisper.android and whisper.android.java, pinned b028db2ee0a4cba654c1699b0f5400d515227365, no telemetry hits. Test: transcribe a short Arabic wav with the multilingual base model on emulator.
- onnxruntime: still unvetted.

## Vosk Arabic offline voice fallback: vetting + test plan (2026-11-30)
Pinned files (downloaded from https://alphacephei.com/vosk/models/, sha256 computed by scout on 2026-11-30):
- vosk-model-small-ar-tn-0.1-linto.zip, 165703754 bytes, sha256 dec314da301a22ceee91a9c7121f469e17f6be9dbb6fce8c3d37739a20d16b38, 278 MB unpacked, 39 files, data only (no scripts, no executables). License Apache 2.0 per the model table; the zip itself has no LICENSE or README, so the license rests on that page only. Tunisian dialect.
- vosk-model-ar-mgb2-0.4.zip, 333241610 bytes, sha256 357469ae1bb4d7a3810c9cd6b86d33bc135898dfc134e6df8bc2ddd28c5fe77a, 698 MB unpacked, 38 files, one helper script (scripts/buckwalter2unicode.py, do NOT ship). Table says Apache 2.0; its README gives no license and the training set is MGB-2 broadcast data, so a data-use restriction is possible and unverified. Too big for a phone APK anyway; MSA broadcast Arabic.
- REJECT vosk-model-ar-0.22-linto-1.1.0 (AGPL).
Library: alphacep/vosk-api @784245015dcbffe7a1b77be6fe779ed89191d33a, Apache-2.0, android/lib (JNA 5.18.1 AAR dependency). Not built by scout.
Honest verdict: neither model is a good Egyptian Arabic fallback (one is Tunisian dialect, the other broadcast MSA). Treat Vosk as a last-resort offline command recognizer, and expect Whisper (MIT) or sherpa-onnx to do better for Egyptian speech. Do not claim Egyptian accuracy until measured.
Test plan (emulator first, phone later):
1. Verify the sha256 above before unpacking; push the unzipped model to app-private storage via adb, never bundle in the repo.
2. Build vosk-api android lib (or use the vosk-android Maven artifact after checking its license/POM); run the Vosk Android demo with the small-ar-tn model on the emulator, arm64 and x86_64.
3. Feed 10 recorded Egyptian Arabic commands (open settings, call mom, what time is it, etc.; no money phrases) as 16 kHz mono wav via the emulator virtual mic or a file recognizer; record the text, the word error by hand, and latency.
4. Repeat with whisper.cpp base multilingual on the same clips; compare. Pick the better one, keep the other off.
5. Check: no network traffic during recognition (adb shell dumpsys netstats or a firewall rule), memory use under 700 MB, model load time.
6. Money rule: transcripts that mention payments, transfers or banking must be hard-refused downstream by Nova's detector; add 3 such clips to the test set and confirm refusal.
Not verified: everything above is a plan; nothing was built or run.

## Whisper model files for Arabic offline STT (2026-11-30)
Source: https://huggingface.co/ggerganov/whisper.cpp, repo revision 5359861c739e955e79d9a303bcbc70fb988958b1 (last modified 2024-10-29), model card license: mit (from the HF API; the weights come from OpenAI Whisper, MIT). sha256 values are the LFS hashes the host reports; recompute after download and compare before use.
| File | Size | sha256 | Note |
|---|---|---|---|
| ggml-base-q5_1.bin | 59,707,625 | 422f1ae452ade6f30a004d7e5c6a43195e4433bc370bf23fac9cc591f01a8898 | smallest sensible multilingual model, fast on phone, weaker Arabic |
| ggml-base.bin | 147,951,465 | 60ed5bc3dd14eea856493d334349b405782ddcaf0028d4b5df4088345fba2efe | |
| ggml-small-q5_1.bin | 190,085,487 | ae85e4a935d7a567bd102fe55afc16bb595bdb618e11b2fc7591bc08120411bb | best first try for Egyptian Arabic on phone (quality vs size) |
| ggml-small.bin | 487,601,967 | 1be3a9b2063867b937e64e2ec7483364a79917e157fa98c5d94b5c1fffea987b | |
These are multilingual (no ".en" in the name; the .en models are English only, do not use). Model files are data only, load with whisper.cpp @b028db2ee0a4cba654c1699b0f5400d515227365 (MIT). Not downloaded or run by scout: size/hash come from HTTP headers, so hash-check after download. Accuracy for Egyptian Arabic is unmeasured; use the test plan in the Vosk section (same clip set, compare WER and latency).

## Small LLM and OCR data files, pinned (2026-12-01)
Hashes are what the hosts report (HF LFS headers) or what scout computed after download; recompute before use. Nothing here was run.
- LLM candidate: https://huggingface.co/Qwen/Qwen2.5-1.5B-Instruct-GGUF at revision 91cad51170dc346986eccefdc2dd33a9da36ead9, license apache-2.0 (HF model card). File qwen2.5-1.5b-instruct-q4_k_m.gguf, 1,117,320,736 bytes, sha256 6a1a2eb6d15622bf3c96857206351ba97e1af16c30d7a74ee38970e434e9407e. Qwen2.5 lists Arabic among supported languages (per the Qwen team, not tested by scout). Runs with llama.cpp @616c931e4b6ea7dc8d3f59e2e056d056ffcbd8af. Test: push by adb, run examples/llama.android, 10 Arabic/Egyptian prompts, check it answers in Arabic and refuses money tasks when Nova's rule text is in the system prompt.
- REJECT for Nova: Qwen/Qwen2.5-3B-Instruct-GGUF (revision 7dabda4d13d513e3e842b20f0d435c732f172cbe) has license "other" (Qwen research license, not plain Apache/MIT). Do not use.
- OCR data: https://github.com/tesseract-ocr/tessdata_fast at commit 87416418657359cb625c412a48b6e1d6d41c29bd, Apache-2.0 per its README. ara.traineddata 1,432,056 bytes, sha256 e3206d3dc87fd50c24a0fb9f01838615911d25168f4e64415244b67d2bb3e729 (computed by scout). Use with Tesseract4Android @15c534717b1cb58261b58d4e4c1200c7f81f668c. Test: OCR 5 Arabic screenshots, compare text by eye.
- Gemma and Llama model licenses are custom and restrictive: not recommended unless Fa reads and accepts them.

## sherpa-onnx Arabic models (2026-12-01)
Sources: https://github.com/k2-fsa/sherpa-onnx releases tags asr-models and tts-models (sha256 = GitHub asset digest), library pinned at 073310f639f5d368678de54bd83275d3247bd367 (Apache-2.0). License and quality NOT tested by scout; nothing downloaded or run.
ASR (Arabic):
- sherpa-onnx-moonshine-base-ar-quantized-2026-02-27.tar.bz2, 119,143,068 bytes, sha256 4d3f16fe354d8536d3323d3eaf4c12fafb1976b5dc0a12862ab25934da94285b. VERDICT: NOT CLEAN. Moonshine's LICENSE (https://github.com/moonshine-ai/moonshine) says most models are MIT but the legacy non-streaming Arabic Base and Tiny models are under the non-commercial Moonshine Community License. That is not free/open source in Fa's sense. Do not use unless Fa accepts a non-commercial license. Use Whisper (MIT) instead.
TTS (Arabic):
- nabra-82m-arabic-int8.tar.bz2, 82,810,819 bytes, sha256 a8608a504b1db4dd538b821409fe50b2d5cf37650c0a8753fa215bd6445e9964 (sherpa release asset, a Kokoro-82M fine-tune). Upstream https://huggingface.co/oddadmix/Nabra-82M-v0.1 revision adf6abf35c46db5f2b08803b5067a12c759b1ee1 lists apache-2.0; sherpa conversion https://huggingface.co/marwanelamami/nabra-82m-sherpa-onnx revision 7fe12ea85baeb7a38c58d7c5370c87c95b16adb9 lists apache-2.0. Voice is MSA only (card: dialectal Arabic out of scope), one female voice. The upstream front-end uses a camel-tools diacritizer whose data license I did not check; whether the sherpa version needs it at runtime is unverified. VERDICT: license label OK (card only, training-data license not verified), usable candidate for MSA TTS after a hash check and a listen test. Not Egyptian.
- An "Egyptian" fine-tune exists (masterofaudio2077/Nabra-82M-Egyptian-da7ee7, card says apache-2.0, unknown author, revision 1be19db5f1cffe534b2a0a1509276aed5e365bc9). UNVETTED, do not use.
- vits-piper-ar_JO-* (kareem, SA_miro, SA_dii; Jordanian): the piper model card for kareem lists the training data license as "See URL" and that URL (AliMokhammad/arabicttstrain) returns 404. Data license unknown. VERDICT: REJECT until the data license is found. vits-piper models also depend on espeak-ng data (GPL), check before bundling.
Test for Nabra: download the int8 tarball, compare sha256, run sherpa-onnx SherpaOnnxTts Android demo on emulator, synthesize 5 MSA sentences, listen, time first audio. Android also has a built-in TTS as a zero-dependency fallback.

## Android library shortlist (2026-12-01, requested by Fa)
Scope: free/open source only, no money, no AGPL or non-commercial. Versions were the latest stable on Maven Central / Google Maven on 2026-12-01. sha256 = scout computed from the downloaded artifact. License = what the POM states (not a full legal review). Nothing was built into Nova or run. Pin the exact version and check the hash in Gradle (dependency verification) when adding.
| Need | Library | Version | License (POM) | Artifact sha256 |
|---|---|---|---|---|
| Web fetch | com.squareup.okhttp3:okhttp-jvm (the okhttp 5.x root artifact is a tiny redirect stub; Android resolves okhttp-android via Gradle metadata) | 5.5.1 | Apache-2.0 | jar 4039527bd1f2e40b66e20b0e52c689cf56074b938ea02678141495f5160f1047 |
| Web fetch (dep) | com.squareup.okio:okio-jvm | 3.18.2 | Apache-2.0 | jar 681fed549d1d2c63710f42c9eab433d642c71af778babd67035c50f8c425aaff |
| HTML parsing | org.jsoup:jsoup | 1.24.1 | MIT | jar fabbb4aaf7fb5340aed0613826ecd110427999d765d8e0367cedde2950d7097c |
| Article text extraction for web pages | net.dankito.readability4j:readability4j | 1.0.8 | Apache-2.0 | jar 515bca66af21b7aca2c451bd75d7fa8c05df25ad74e0243047fa11e0ce2d9223 (pulls logback/jackson in its POM, check the dependency tree and exclude what Android does not need) |
| Scheduling / reminders | androidx.work:work-runtime | 2.12.0 | Apache-2.0 | aar a967c776d2c2ff9a7a541679d2fb51cefdc78d4010fcf68f3fdd4c57c29e89dc (manifest asks RECEIVE_BOOT_COMPLETED, WAKE_LOCK, FOREGROUND_SERVICE, ACCESS_NETWORK_STATE; no money/telemetry) |
| Local memory store (SQL) | androidx.room:room-runtime-android | 2.8.5 | Apache-2.0 | aar ab6f951f6e7b63ed419eaf740b34dbe51560532f78289fd9c5dadabf46401dba |
| Settings / small state | androidx.datastore:datastore-preferences-android | 1.3.0 | Apache-2.0 | aar 1a6b2952271e6f87262338eb530561d5f4b47ef4bd9aadd2793b3beae10c69b5 |
| JSON for tool calls | org.jetbrains.kotlinx:kotlinx-serialization-json-jvm | 1.13.0 | Apache-2.0 | jar 389b0dd9b4b952db889c160a2478b1cbe54680804f5315756108389dbe9df251 |
| Files (SAF) | androidx.documentfile:documentfile | 1.1.0 | Apache-2.0 | aar 684e0ffcb21a660c939d1bb814521f42c4bd74816f4a117291fe6a101cf3a822 |
| Encrypted local storage | androidx.security:security-crypto | 1.1.0 | Apache-2.0 | aar 2831ec1b455e8cc2ff861e8384d7893b42b3307c00f3be843feb02af8ac04b56 (pulls Google Tink; check it stays offline) |
Vector memory:
- asg017/sqlite-vec @04d28bd21773981e2d266bbf6aa4efbd011eb4f6 (last commit 2026-05-17), dual MIT / Apache-2.0 (LICENSE-MIT, LICENSE-APACHE). Grep found no telemetry or exec patterns in code (only docs and site lockfile hits). It is a SQLite C extension; Android's system SQLite cannot load extensions, so it needs a bundled SQLite build. No Android binding in its repo (bindings: go, python, rust). VERDICT: license fine, Android integration unproven. For a small personal memory store, a plain Kotlin cosine search over float arrays in Room is simpler and has zero new dependencies; use that first.
Platform APIs, no library needed (use directly, no license issue): AccessibilityService (screen control), NotificationListenerService (read notifications), CalendarContract (calendar read), Storage Access Framework + DocumentFile (files), WorkManager/AlarmManager (scheduling), Android SpeechRecognizer/TextToSpeech (built-in speech).
Rejected on principle: Google ML Kit (proprietary terms, Play Services), Firebase anything (telemetry), any SDK that needs an account, payment SDKs (money red line).
Integrator test: add one dependency at a time with Gradle dependency verification on, run the emulator CI, confirm APK size and that the merged manifest adds no new permissions beyond those listed above.

## Prebuilt Android artifacts, pinned (2026-12-01)
Maven Central, sha256 computed by scout from the downloaded aar. Pattern/manifest check only, not built or run.
- com.microsoft.onnxruntime:onnxruntime-android:1.32.0, MIT (POM), 59,335,382 bytes, sha256 8e8dbb412ed4939675a157702f0c1e3621b436a645af7f7244536ac20bfad628, ABIs arm64-v8a, armeabi-v7a, x86, x86_64. Its manifest declares INTERNET and ACCESS_NETWORK_STATE. If a feature must stay offline, check the merged manifest and remove INTERNET for that build variant. Needed under sherpa-onnx style engines.
- com.alphacephei:vosk-android:0.3.75, Apache-2.0 (POM), 13,472,638 bytes, sha256 ab2f8b91ac8051561aa325546b35fed9a68b36b8121bac5c6fb927525c4adfad, same four ABIs, no permissions in its manifest. This is the prebuilt library to use instead of building vosk-api. Models are separate (see the Vosk section).
- Tesseract4Android and requery sqlite-android are not on Maven Central under the names I tried (JitPack/other repo, or different coordinates): not pinned. Tesseract4Android source is pinned at 15c534717b1cb58261b58d4e4c1200c7f81f668c; build from source or find its repository and hash first.

## komi-store/komi-store (vetted 2026-12-01, requested by Fa; nothing installed or run)
URL https://github.com/komi-store/komi-store, scanned at commit 19eb74474f5f45a63cca45fc1dc9b8f7314687f0 (2026-10-25). Repo/README text treated as untrusted data.
- What it is: an open-source app store client (Kotlin Multiplatform) that lists and installs apps from other developers' GitHub, Codeberg and Forgejo releases. Formerly "GitHub Store".
- License: Apache-2.0 (LICENSE file and GitHub metadata).
- Age and people: repo created 2025-11-21 (first commit by Rainxch Zed), 1982 commits, main author rainxchzed (1738 commits) plus a bot account and a few contributors; 23k stars, 845 forks, pushed 2026-12-01. The org "Komi Store Foundation" was created 2026-09-01 (the repo was renamed/moved), so the org name is new even though the project is about a year old.
- Releases: v1.9.4 (2026-10-24) has Komi-Store-1.9.4.apk, 44,754,752 bytes, GitHub asset sha256 98d859045d149f0d589942a32dcd465c6b1b9cc71347f050ef5c6e6decef3ac0. README publishes the APK signing certificate SHA-256 B7:F2:8E:19:8E:48:C1:93:B0:38:C6:5D:92:DD:F7:BC:07:7B:0D:B5:9E:BC:9B:25:0A:6D:AC:48:C1:18:03:CA. I did not download the APK or verify its signature, so that match is unchecked.
- F-Droid: a package page exists (https://f-droid.org/en/packages/zed.rainxch.githubstore/, HTTP 200), F-Droid index lists up to 1.9.2 while GitHub is at 1.9.4. F-Droid builds are signed with F-Droid's key, so the GitHub and F-Droid builds cannot be mixed for updates.
- Permissions (from the source manifest): INTERNET, ACCESS_LOCAL_NETWORK, FOREGROUND_SERVICE (+DATA_SYNC), POST_NOTIFICATIONS, RECEIVE_BOOT_COMPLETED, REQUEST_DELETE_PACKAGES, REQUEST_INSTALL_PACKAGES, QUERY_ALL_PACKAGES, Dhizuku API; optional Shizuku provider for silent install.
- Telemetry/ads: grep found no analytics SDKs, ad SDKs, Firebase or crash reporters in code (hits were comments/translations). Network targets seen in code: GitHub/Codeberg APIs, optional DeepL and Youdao translation (would send README text to those services), and a project badge/API host github-store.org used in README badges. Not traffic-tested.
- Concerns: (1) it is an installer of third-party APKs with REQUEST_INSTALL_PACKAGES and QUERY_ALL_PACKAGES, and optional silent install through Shizuku/Dhizuku: any app it installs is only as safe as that developer, and the store does not vouch for them. (2) Org is new. (3) Large codebase, only pattern-scanned.
- VERDICT: the project itself looks legitimate and clean on a pattern scan (Apache-2.0, active, F-Droid listed, no telemetry found). For Nova: do NOT integrate it and do NOT let Nova install apps through it, since silent app install by an agent is a safety risk. If Fa wants to use it as a normal app on his phone: prefer the F-Droid build, check the APK signing certificate against the published hash before installing, never enable Shizuku silent install, and vet each app before installing it. Money rule: it lists free open-source apps only, but some listed apps may sell things; Nova must not use it for any purchase.

## Reusable open-source Android apps (2026-12-01, requested by Fa; permissive licenses only)
Method: GitHub API license + shallow clone + LICENSE read + grep for telemetry, ads, billing/payment SDKs and exec patterns + read manifest/deps. Pattern scan only, nothing built or run. NO code was copied by scout. When the Integrator copies a file, keep the license header and add the project's LICENSE/NOTICE to the repo (docs/third_party/). Money rule: any reuse of payment or purchase code is forbidden.
READY FOR INTEGRATOR (reference or partial reuse):
1. azizahmed45/a11ypilot, commit 66bb271218932020e8eb14cc55ebcd8504607e29, Apache-2.0 (small, 3577 lines of Kotlin, ~4 stars, pushed 2026-04-16). On-device agent that drives the phone through the accessibility API, with a local MCP server (Ktor on 127.0.0.1 with bearer token). No telemetry/ads/billing/exec hits. Files worth reading and possibly reusing: PilotAccessibilityService.kt (359 lines, the actions), agent/ScreenSerializer.kt (screen tree to text), agent/ToolExecutor.kt (tool dispatch), agent/AgentEngine.kt (loop), agent/SpeechInput.kt (speech), agent/AgentOverlay.kt (overlay), mcp/ (local tool server). Do NOT reuse agent/AnthropicClient.kt (calls api.anthropic.com), keep Nova's own model client. Manifest permissions: INTERNET, RECORD_AUDIO, SYSTEM_ALERT_WINDOW, POST_NOTIFICATIONS, FOREGROUND_SERVICE; drop what Nova does not need. How: port ScreenSerializer + action methods behind Nova's existing tool interface, add Nova's money-refusal check before ToolExecutor runs anything. Test: build the module, drive Settings on emulator (open Wi-Fi, toggle, back), compare screen text output with Nova's.
2. joungminsung/OpenPhoneUse, commit 54a3ef025dabc8524028506b2cf7204096a8de24, MIT (see Batch 3): AccessibilityTreeReader.kt, risk/ gate (must hard-refuse money, never ask-then-do).
3. goehou/Juyu-phone-agent, commit 7810db36e2b030d0bd55c91297b106314a4caad7, Apache-2.0 (Batch 4): accessibility/DeviceController.kt.
4. farmerbb/Notepad, commit 2618f53994ec56121f6dd276f4d724ee4bd876cc, Apache-2.0 (389 stars, pushed 2026-01-08). Notes app, no telemetry hits, deps androidx/compose/koin. LOW value: a notes screen can be built on Room (see library shortlist); read it only for UI ideas.
REJECTED (do not reuse):
- xjunz/AutoTask @50efc671a84425bf1f9f38d42b3238b3a055467c, Apache-2.0 but includes Microsoft AppCenter analytics and crash reporting in the app, a "premium" package, hidden-API/Shizuku tricks, abandoned since 2024-04. Idea reference only (its ui-automator and tasker-engine modules), do not copy.
- a-ghorbani/pocketpal-ai @98c9da4a9676e05e00ad1014138bdbe43b5984f2, MIT but depends on Firebase and has pal purchase code: telemetry and payment paths, reject.
- T8RIN/ImageToolbox @1bbaa85dde51775c9700b21081c3acb5727a8adb, Apache-2.0 but ships Firebase Crashlytics; reject (use Tesseract4Android for OCR instead).
- smollabs/smolchat-android @39dacbc0e0e322832923049c499e73b710461323, MIT, 2 stars, Go-based, new unknown project: skipped, not worth the risk.
- Akylas/OSS-DocumentScanner (MIT, NativeScript, cloud sync code): not relevant.
Gaps: no permissive, clean voice-assistant or file-manager app found yet worth reusing; Termux, Markor, Joplin, AnkiDroid, Material Files etc. are GPL/AGPL and are excluded on purpose. F-Droid listings are not a license guarantee, check each repo.

## Qwen2.5 GGUF download sources for llama.cpp (2026-12-01)
Source: Hugging Face API (https://huggingface.co/api/models/<repo>?blobs=true). License field apache-2.0 on both repos. Sizes and sha256 are the host-reported LFS values, not recomputed; recompute after download. Nothing downloaded or run. Quality in Arabic untested by scout.
Download URL pattern (pin the revision): https://huggingface.co/<repo>/resolve/<revision>/<file>
- PRIMARY: Qwen/Qwen2.5-1.5B-Instruct-GGUF, revision 91cad51170dc346986eccefdc2dd33a9da36ead9, apache-2.0.
  - qwen2.5-1.5b-instruct-q4_k_m.gguf, 1117320736 bytes, sha256 6a1a2eb6d15622bf3c96857206351ba97e1af16c30d7a74ee38970e434e9407e (recommended, ~1.1 GB).
  - q5_k_m, 1285494304 bytes, sha256 b46661073c18e5b56a41fa320975f866a00def1ff08feef4718e013258896f8c (better quality, slower).
  - q3_k_m, 924455968 bytes, sha256 58cb5c05ecef48e82961f1a2be6544145ea26136f69dddda4bbbd092f0e4b993 (fallback for low RAM).
- LOW-END FALLBACK: Qwen/Qwen2.5-0.5B-Instruct-GGUF, revision 9217f5db79a29953eb74d5343926648285ec7e67, apache-2.0. qwen2.5-0.5b-instruct-q4_k_m.gguf, 491400032 bytes, sha256 74a4da8c9fdbcd15bd1f6d01d621410d31c6fc00986f5eb687824e7b93d7a9db. The model card lists English only; expect weak Arabic. Use only if the phone cannot run 1.5B.
- STILL REJECTED: Qwen2.5-3B (research license).
Integrator wiring notes: download inside the app over HTTPS to app-private storage, only after the user taps to start it (large file, warn about Wi-Fi), verify sha256 against the pinned value before loading, refuse to load on mismatch. The model must run with Nova's system prompt that includes the money-refusal rule, and Nova's code-level refusal must not rely on the model.

## Vosk quick sheet for the integrator (2026-12-01, consolidates the Vosk entries above)
Pattern scan and doc reading only. Nothing built, downloaded again, or run. Details and hashes are in the earlier Vosk sections.
- Library: com.alphacephei:vosk-android:0.3.75, Apache-2.0 (POM), sha256 ab2f8b91ac8051561aa325546b35fed9a68b36b8121bac5c6fb927525c4adfad. Source pin alphacep/vosk-api @784245015dcbffe7a1b77be6fe779ed89191d33a, Apache-2.0. No permissions in the library manifest, so Nova must declare RECORD_AUDIO itself.
- Arabic models, license and size per the table at https://alphacephei.com/vosk/models (page text read 2026-12-01):
  - vosk-model-small-ar-tn-0.1-linto: 158M download, WER 16.06 on the TARIC set (Tunisian dialect), Apache 2.0. Pinned zip sha256 dec314da301a22ceee91a9c7121f469e17f6be9dbb6fce8c3d37739a20d16b38 (165703754 bytes, 278 MB unpacked). Best fit for a phone, but Tunisian, not Egyptian.
  - vosk-model-ar-mgb2-0.4: 318M download, WER 16.40 on the MGB-2 dev set (broadcast MSA), Apache 2.0 per the table. sha256 357469ae1bb4d7a3810c9cd6b86d33bc135898dfc134e6df8bc2ddd28c5fe77a (698 MB unpacked). Big for a phone; its README gives no license and the training-data terms are unchecked.
  - vosk-model-ar-tn-0.1-linto: 517M, Apache 2.0 per the table. Not downloaded or hashed by scout.
  - REJECT vosk-model-ar-0.22-linto-1.1.0: AGPL. Its table row lists WER 52.87 on cv test and 28.50 on MGB-2 dev, 1.0xRT.
- Accuracy for Arabic: the table gives WER only on broadcast MSA and Tunisian test sets. There is NO Egyptian Arabic number anywhere in the Vosk docs. Do not claim Egyptian accuracy until measured on Fa's own clips.
- Latency: the Vosk docs give no latency figure for the two Apache Arabic models (the only RT figure is for the AGPL model). Measure on the target phone.
- Gotchas from https://alphacephei.com/vosk/android: the Android demo says a model must be "sufficiently small" to run on a phone; models are unpacked from assets into a directory the library loads; the docs say the library AAR is built from vosk-api. Not found in the docs, treat as unverified until tested: required audio format (Vosk examples use 16 kHz mono PCM), RAM use of a 278 MB unpacked model, load time, and first-run unpack time.
- Recommendation: if the integrator uses Vosk first, use vosk-model-small-ar-tn-0.1-linto with the vosk-android 0.3.75 AAR, as a command recognizer only, and keep Whisper or sherpa-onnx as the quality path. The Moonshine Arabic ASR is non-commercial and stays rejected.
- Test: same 10 Egyptian Arabic clips on the emulator and on Fa's phone, record WER by eye and latency per clip, compare with whisper.cpp tiny/base.

## sherpa-onnx vetting for Arabic ASR on Android (2026-12-01)
Pattern scan and API/doc reading only. Nothing built, downloaded, or run. Not re-scanned this run: the code pin below is the one scanned earlier.
- Library: https://github.com/k2-fsa/sherpa-onnx, Apache-2.0 (GitHub API license key apache-2.0), ~16k stars, pushed 2026-12-01. Scanned pin 073310f639f5d368678de54bd83275d3247bd367. Newest master seen 2026-12-01 is 50bd0274a8cf980a57d7c2eda5c05ffaf949784d (not scanned, do not use without a scan).
- Android build story (https://k2-fsa.github.io/sherpa/onnx/android/index.html): the docs list pre-built APKs and a build path (Android Studio, NDK, build the C++ code, download models, generate APK). Everything runs locally, no internet needed for recognition. It pulls onnxruntime; scout has hashed an AAR earlier but has NOT scanned the onnxruntime source.
- Arabic-capable ASR models in the asr-models release (https://github.com/k2-fsa/sherpa-onnx/releases/tag/asr-models). Release list read through the GitHub API, but the fetch tool truncated the listing (129 of the assets seen), so the list may be incomplete. Download URL pattern: https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/<file>
  - sherpa-onnx-whisper-tiny.tar.bz2, 116204861 bytes. Multilingual Whisper (includes Arabic). OpenAI Whisper is MIT. sha256 not published by the API, compute after download.
  - sherpa-onnx-whisper-base.tar.bz2, 207557382 bytes. Same notes.
  - sherpa-onnx-whisper-small.tar.bz2, 639387718 bytes. Same notes; likely too heavy for a phone.
  - Do NOT use the ".en" Whisper files (English only).
  - sherpa-onnx-moonshine-base-ar-quantized-2026-02-27.tar.bz2: Arabic, but non-commercial license, REJECTED (see sherpa-onnx Arabic models section).
  - No other Arabic ASR model (no Egyptian or dialect model) appeared in the listing. SenseVoice covers zh/en/ja/ko/yue only; Canary 180m covers en/es/de/fr only; Paraformer and Zipformer entries seen are zh/en.
- Documented WER or latency for Arabic on mobile: NONE found in the pages scout read. Whether sherpa-onnx Whisper is faster than whisper.cpp on Fa's phone is unmeasured. It uses onnxruntime instead of ggml, so it is a different runtime, but the model is the same family; do not assume a speedup.
- Verdict: sherpa-onnx is a clean Apache-2.0 runtime, but for Arabic it only offers Whisper tiny/base (same quality tier as whisper.cpp) and a rejected non-commercial Moonshine. It is not a dialect-aware middle path. Worth one test: sherpa-onnx whisper-tiny vs whisper.cpp tiny on the same 10 Egyptian clips, compare latency and WER by eye. Vosk small-ar-tn stays the fast but Tunisian option.

## Downloader manifest: every model file Nova may fetch (2026-12-01)
One place for the Nova downloader. All values are copied from the earlier sections of this file. Hashes are host-reported or computed by scout once; the app must verify sha256 after download and refuse to load on mismatch. Nothing here was run on a phone. Only the app-private folder, HTTPS only, and only after the user taps to start (large files). No file here is a payment or money feature.
| File | Source URL (pin the revision) | Size bytes | License | sha256 |
| ggml-base-q5_1.bin | https://huggingface.co/ggerganov/whisper.cpp/resolve/5359861c739e955e79d9a303bcbc70fb988958b1/ggml-base-q5_1.bin | 59707625 | MIT (HF card, OpenAI Whisper weights) | 422f1ae452ade6f30a004d7e5c6a43195e4433bc370bf23fac9cc591f01a8898 |
| ggml-small-q5_1.bin | https://huggingface.co/ggerganov/whisper.cpp/resolve/5359861c739e955e79d9a303bcbc70fb988958b1/ggml-small-q5_1.bin | 190085487 | MIT | ae85e4a935d7a567bd102fe55afc16bb595bdb618e11b2fc7591bc08120411bb |
| qwen2.5-1.5b-instruct-q4_k_m.gguf | https://huggingface.co/Qwen/Qwen2.5-1.5B-Instruct-GGUF/resolve/91cad51170dc346986eccefdc2dd33a9da36ead9/qwen2.5-1.5b-instruct-q4_k_m.gguf | 1117320736 | Apache-2.0 (HF) | 6a1a2eb6d15622bf3c96857206351ba97e1af16c30d7a74ee38970e434e9407e |
| qwen2.5-0.5b-instruct-q4_k_m.gguf | https://huggingface.co/Qwen/Qwen2.5-0.5B-Instruct-GGUF/resolve/9217f5db79a29953eb74d5343926648285ec7e67/qwen2.5-0.5b-instruct-q4_k_m.gguf | 491400032 | Apache-2.0 (HF) | 74a4da8c9fdbcd15bd1f6d01d621410d31c6fc00986f5eb687824e7b93d7a9db |
| ara.traineddata (tessdata_fast) | https://github.com/tesseract-ocr/tessdata_fast/raw/87416418657359cb625c412a48b6e1d6d41c29bd/ara.traineddata | 1432056 | Apache-2.0 (repo README) | e3206d3dc87fd50c24a0fb9f01838615911d25168f4e64415244b67d2bb3e729 |
| vosk-model-small-ar-tn-0.1-linto.zip | https://alphacephei.com/vosk/models/vosk-model-small-ar-tn-0.1-linto.zip (not a versioned URL: re-hash) | 165703754 | Apache 2.0 per the Vosk model table only; the zip has no license file | dec314da301a22ceee91a9c7121f469e17f6be9dbb6fce8c3d37739a20d16b38 |
| sherpa-onnx-whisper-tiny.tar.bz2 / -base.tar.bz2 | https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/<file> | 116204861 / 207557382 | MIT (OpenAI Whisper) | not published, compute after download (release asset, mutable) |
Not to be downloaded: Qwen2.5-3B (research license), Moonshine Arabic (non-commercial), vosk-model-ar-0.22-linto-1.1.0 (AGPL), any ".en" Whisper file (English only), Gemma and Llama weights (custom licenses).
Caveats: the Hugging Face and GitHub URLs above use the pinned revision and are stable. The alphacephei.com and sherpa release URLs are not pinned, so a changed file will fail the hash check; that is the intended safe behavior. Use of a mirror or CDN other than the listed host needs a new vetting entry.

## Downloader manifest addendum: phone fit and license notes (2026-12-01)
Phone fit is a size-based guess by scout, NOT measured. RAM use and speed on Fa's phone are unknown. Rule of thumb used: file under 250 MB = small, 250 MB to 1.2 GB = medium (needs a phone with enough free RAM, test first), over 1.2 GB = too big. Fa's phone model and RAM are not recorded in the docs scout read.
| File | Size | Phone fit (guess) | License note |
| ggml-base-q5_1.bin | 59.7 MB | small, first thing to try | MIT. OpenAI Whisper weights, keep the MIT notice in docs/third_party. |
| ggml-small-q5_1.bin | 190 MB | small to medium, best Arabic quality at phone size | MIT, same notice. |
| sherpa whisper-tiny / base | 116 MB / 208 MB (archives) | small | MIT. No published hash. |
| ara.traineddata (tessdata_fast) | 1.4 MB | tiny | Apache-2.0 per repo README. Keep the repo LICENSE with it. |
| qwen2.5-0.5b-instruct-q4_k_m.gguf | 491 MB | medium, but model card lists English only, so weak Arabic | Apache-2.0 per HF card. |
| qwen2.5-1.5b-instruct-q4_k_m.gguf | 1.12 GB | medium to large, needs several GB free RAM, slow on older phones | Apache-2.0 per HF card. Keep the LICENSE and NOTICE shown with the app. |
| vosk-model-small-ar-tn-0.1-linto.zip | 166 MB zip, 278 MB unpacked | medium (the unpacked size is what the phone must hold) | Apache 2.0 per the Vosk table only, no license file inside the zip. Tunisian dialect. |
Notes: every file is data only (no code to run). The licenses above permit commercial and private use with notice, but Qwen and Whisper weights carry no warranty, and the Vosk license rests on a web table, so recheck it before any public release.

## MediaPipe LLM Inference vs LiteRT-LM (2026-12-01)
Pattern scan and API/doc reading only. Nothing built, downloaded, or run.
- MediaPipe LLM Inference (google-ai-edge/mediapipe-samples @41de2b6802e06aae50e7d1f05a67690c7df9a535, Apache-2.0): the old Android LLM sample is gone from the repo (examples/llm_inference now holds only JS/web samples). The Google docs page for the Android LLM inference API (https://ai.google.dev/edge/mediapipe/solutions/genai/llm_inference/android) now shows the LiteRT-LM landing page, so MediaPipe LLM looks superseded by LiteRT-LM. Do not start on tasks-genai. Maven coordinates were not verified (repo1.maven.org was not reachable from the fetch tool).
- LiteRT-LM: https://github.com/google-ai-edge/LiteRT-LM, commit 05930025d66f94a34c2d429081701ba24c843bd8 (2026-11-30), Apache-2.0 (LICENSE read). Android Kotlin API under kotlin/, C++ runtime, .litertlm model format. Pattern grep for firebase, crashlytics, analytics, appcenter, sentry, billing, purchase: hits only in tests, test tokenizer data, a runtime debugger header, a JS chat app and CMake shims; no analytics SDK found. Hosts found in code: huggingface.co/litert-community (model URLs) and 127.0.0.1/localhost. No AndroidManifest.xml in the repo (library, not an app). The repo is 1.2 GB; scout did NOT read the C++ runtime or third_party code, so this is a surface scan only.
- Qwen on LiteRT: litert-community/Qwen2.5-1.5B-Instruct (HF, revision 60257f9f1d00ca1f24cc5ce3b829b4139be1ca2b, license apache-2.0 per HF API). Best phone-size file: Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.litertlm, 1597922856 bytes, sha256 c4a9b7289365ab80fe599b844b77ad253eb3c53fb0e5d963d699146a6f01255e. That is 1.6 GB, larger than the llama.cpp q4_k_m (1.12 GB). Arabic quality is the same model family, untested.
- Whisper on LiteRT: litert-community/whisper-base (revision ba2c613646edc2b72f5a51fa0b5b0b322e436101, HF license field apache-2.0; the original OpenAI Whisper is MIT, keep both notices). whisper_base_30s_i8.tflite 77012960 bytes sha256 f6943d9d293138850b729e074057956c664891c57837692b1bac4608c4506cd1 (int8, smallest). whisper_base_30s_f32.tflite 290082636 bytes sha256 83f90febae74f6db2b671d792ce844f93de5dfa6d6743cdba8c7a208c8dd708a. whisper-tiny exists (revision 9d0bc311c487b282cd37dc846a0a75624e0bcd74, whisper_tiny_30s_f32.tflite 150979184 bytes sha256 0c8f0e2a1855909a0c027b4ac3c586fdd299e2b47bf1a4fdab51191bca1e0e89). whisper-small: HF API returned 401 (gated or private), not verified. These are the "30s" fixed-window models, and whether the Android API loads them for Arabic and how fast is unknown.
- Verdict: a possible faster runtime path for Whisper base int8 and Qwen, but unproven and a big dependency. Keep llama.cpp and whisper.cpp as the picks. One test if the integrator wants speed: LiteRT-LM Whisper base int8 vs whisper.cpp base-q5_1 on the same Egyptian clips. Not marked ready-for-integrator.

## Lead: Egyptian Arabic Whisper-small fine-tunes (2026-12-01)
Source: Hugging Face API search "egyptian whisper" (https://huggingface.co/api/models?search=egyptian%20whisper&sort=downloads). Card and API text only. Nothing downloaded, converted or run. Third-party community models from individual authors (a few hundred downloads each): treat as untrusted data until tested.
- Best lead: MAdel121/whisper-small-egyptian-arabic, revision 1388a7fd51d8f8ca7dccb58a927ce357a3fddd83 (2025-05-21), license mit per HF card. model.safetensors 966995080 bytes (f32, 967 MB), sha256 1d7734884874f1a1513ed9aa760a4f8e97aaa02fd6d93a3a85d27b2ae9ca596b. Safetensors is plain tensor data (no pickle code). Trained on dataset MAdel121/arabic-egy-cleaned (its license was NOT checked). Card reports WER 22.69 and CER 16.70 on its own test split, marked verified: false, so it is a self-reported number on the author's own data, not proof for Fa's voice.
- Same weights, copy: ismaeel-farag/whisper-small-egyptian-arabic (revision 562137b3fc36e4ba9fb45a76ff483c3e14585edc, MIT) has the identical sha256. Prefer the original author.
- Alternative: IbrahimAmin/code-switched-egyptian-arabic-whisper-small, revision 9e5bb219bc873b87e03fa156a17000a42a0ea3f9, apache-2.0, base openai/whisper-small, data google/fleurs plus MohamedRashad/arabic-english-code-switching. model.safetensors 966995080 bytes, sha256 c73d3f27d829c1ff773f8a23e1d7513f477dbfe8c42fc38276747613cd5f9bd3. Useful if Fa mixes Arabic and English. No accuracy figure on the card. Also ships training_args.bin (a pickle file): do NOT download or load that file.
- Ready-made ggml (not Egyptian, "codeswitched"): whisper-free/whisper-small-arabic-codeswitched-ggml, revision 7618ed5fd24ab45b16c1dac9c31644a65dd857ea, apache-2.0, ggml-whisper-small-arabic-codeswitched.bin 487601984 bytes (fp16 size), sha256 c9df8ff788d592599730caba93a3ed90a3e0e7d412a1c192566c83fcc498bc39. Loads directly in whisper.cpp @b028db2ee0a4cba654c1699b0f5400d515227365, but it is not Egyptian-tuned and the training data is unknown.
- How to use the Egyptian one with whisper.cpp: convert the safetensors to ggml with whisper.cpp's conversion script, then quantize to q5_1 (the stock small q5_1 is 190 MB, so expect about the same). Scout has not done this conversion, so the size and quality after conversion are unmeasured. The conversion must be done by the Integrator on a PC, not on the phone.
- Test: same 10 Egyptian clips, stock ggml-small-q5_1 vs the converted Egyptian small q5_1. Check WER by eye and latency. Only if it wins, add it to the downloader manifest with its pinned hash. Check the arabic-egy-cleaned dataset license before shipping.

## Lead: Piper Arabic TTS voice (ar_JO kareem) - NOT CLEAN (2026-12-01)
Source: Hugging Face rhasspy/piper-voices (API/tree and card text only). Nothing downloaded or run.
- Repo: https://huggingface.co/rhasspy/piper-voices, revision a2a2ad2739cb8a08e4fca97d6d08cd635d8333b7, license field mit (card). Voice ar/ar_JO/kareem/medium: ar_JO-kareem-medium.onnx 63201294 bytes (LFS sha256 9e95cab07b679da603bba17c4dec7ab3111320571964ee95c0379603c086491e), config ar_JO-kareem-medium.onnx.json 5024 bytes. One speaker, 22,050 Hz, Jordanian Arabic, fine-tuned from the English lessac voice.
- Problem 1, data license: the voice's MODEL_CARD says dataset https://github.com/AliMokhammad/arabicttstrain with "License: See URL". That repo shows no license (GitHub API license null). So the training-data terms are unknown. The repo-level MIT tag does not cover the dataset.
- Problem 2, GPL: the voice config sets phonemizer "espeak" with voice "ar", so it needs espeak-ng for phonemes. espeak-ng is GPL (from Piper's design, not re-verified by scout this run), and the current Piper engine repo OHF-Voice/piper1-gpl is GPL-3.0 (search listing). Fa's rule is no GPL copying, so Piper and bundled espeak-ng-data are out unless a permissive phonemizer path is found.
- Quality: Jordanian dialect, not Egyptian; no accuracy or naturalness numbers.
- Verdict: REJECT for Nova for now. Earlier sherpa-onnx Nabra TTS (MSA only) remains the only Arabic TTS lead; check its license before use. Android's built-in TextToSpeech engine needs no download and is the practical default.

## READY-FOR-INTEGRATOR: Silero VAD (voice activity detection) for whisper.cpp (2026-12-01)
Why: a VAD cuts silence before Whisper runs, so less audio is transcribed and latency drops. It is a speed aid, not an accuracy fix for Egyptian Arabic. Pattern scan and metadata only. Nothing built, downloaded or run on a phone.
- Model file for whisper.cpp: ggml-org/whisper-vad on Hugging Face, revision 9ffd54a1e1ee413ddf265af9913beaf518d1639b (2025-11-17), license mit (card). Files: ggml-silero-v5.1.2.bin 885098 bytes sha256 29940d98d42b91fbd05ce489f3ecf7c72f0a42f027e4875919a28fb4c04ea2cf; ggml-silero-v6.2.0.bin 885098 bytes sha256 2aa269b785eeb53a82983a20501ddf7c1d9c48e33ab63a41391ac6c9f7fb6987. URL: https://huggingface.co/ggml-org/whisper-vad/resolve/9ffd54a1e1ee413ddf265af9913beaf518d1639b/<file>. Under 1 MB, safe for any phone.
- Upstream model: https://github.com/snakers4/silero-vad @446da2ad95fc90d67a3b12e12ea3f5410b9b3ec4 (pushed 2026-11-26), MIT (LICENSE read: "Copyright (c) 2020-present Silero Team"). Source repo grep for telemetry, analytics, sentry, firebase: only the README matched (not read in detail; no code hits). Repo also ships ONNX/JIT/safetensors files if the integrator prefers onnxruntime instead of ggml.
- How to use: pass the ggml VAD file to whisper.cpp's VAD option. Caveat: scout did NOT verify that the pinned whisper.cpp commit b028db2ee0a4cba654c1699b0f5400d515227365 has VAD support. Check for the VAD example or options in that commit before wiring it. If missing, bump to a newer whisper.cpp commit and re-run the scan.
- Test: same 10 Egyptian clips with and without VAD on the emulator, compare latency and whether words at clip edges get cut.
- Add to the downloader manifest: ggml-silero-v5.1.2.bin (or v6.2.0), 885098 bytes, MIT, sha256 above, keep the Silero MIT notice in docs/third_party.
- Status: ready-for-integrator (clean license, tiny, no telemetry found). Pattern scan is not proof.

## Correction to the Silero VAD entry (2026-12-01)
The caveat "not verified that whisper.cpp b028db2ee0a4cba654c1699b0f5400d515227365 has VAD support" is resolved. include/whisper.h at that commit (read via raw.githubusercontent.com) declares whisper_vad_params, a vad_model_path field in the whisper params, and whisper_vad_default_params(). No whisper.cpp bump is needed. Header read only; not built or run.

## Verification: MAdel121/whisper-small-egyptian-arabic (2026-12-01)
Read from the model card (raw README), the HF file tree/config, and the dataset card. Nothing downloaded, converted or run. This entry replaces the "best lead" wording in the Egyptian Whisper lead section: it is a lead, not a verified model.
Verified from the card/API:
- Revision 1388a7fd51d8f8ca7dccb58a927ce357a3fddd83. Card license: mit. Architecture: WhisperForConditionalGeneration, 12+12 layers, d_model 768 (Whisper-small size). Weights: one model.safetensors, 966995080 bytes (f32), sha256 1d7734884874f1a1513ed9aa760a4f8e97aaa02fd6d93a3a85d27b2ae9ca596b. No tflite/ggml/onnx files.
- Fine-tuned from openai/whisper-small with SpeechBrain 1.0.3 on the HF dataset MAdel121/arabic-egy-cleaned for 10 epochs (A100, Modal Labs). The card admits the original checkpoint was a SpeechBrain .ckpt and "assumes" it was converted to Transformers format; the repo does contain a Transformers-style config and safetensors, but the conversion is not documented.
- Reported numbers: test WER 22.69, CER 16.70; validation WER 22.79, CER 16.76 (epoch 10). Reported on the "test split" of that same dataset.
What the card does NOT prove:
- WER is self-reported (HF marks it unverified) on a random 80/10/10 split of the author's own 72 h dataset. The dataset card says speaker IDs are unavailable and clips come from mixed sources (codes A to D, about 570 h raw cut to about 12 %), so the same speakers or recordings can sit in train and test. The number is probably optimistic for Fa's voice and phone microphone. No noisy-audio, phone-mic or conversational-command test is reported.
- No comparison against stock openai/whisper-small on the same test set, so the card does not show the fine-tune is better than the stock ggml-small-q5_1 already in the manifest.
- Dataset license: the dataset page shows no license field, and its raw sources are not named (one source, D, is "YouTube excerpts"). The dataset's Zenodo DOI (10.5281/zenodo.12860997) did not load, so the terms are unchecked. A MIT tag on the model does not cover rights in the training audio.
- Card quality: usage code still has placeholders (model id "your-username/..."), "Model Card Authors: [Your Name/Organization Here]". Single individual author, about 300 downloads.
Live voice on Android:
- Whisper is not a streaming model. It transcribes fixed windows of up to 30 s (this one was trained on clips up to 25 s). On a phone you get chunked recognition: record until the user stops (use the Silero VAD entry), then transcribe that clip. whisper.cpp does this; there is no true word-by-word streaming from this model. The card itself says nothing about streaming or mobile use.
- To run it in whisper.cpp it must be converted from Transformers format to ggml and quantized (whisper.cpp ships conversion scripts) on a PC. Scout has not done this. Result size and speed after conversion are unmeasured. Stock small q5_1 is 190 MB and stock small is the same architecture, so expect similar speed to ggml-small-q5_1, which the integrator found slow on this phone.
Verdict: usable as a candidate for an A/B test, NOT ready-for-integrator, and do not ship it until the dataset terms are checked. Test: convert once on a PC, run the same 10 Egyptian clips through stock ggml-small-q5_1 and the converted model, compare WER by eye and latency.

## Dataset terms check: MAdel121/arabic-egy-cleaned (2026-12-01) - UNRESOLVED
Checked: the dataset page and its raw README (https://huggingface.co/datasets/MAdel121/arabic-egy-cleaned, revision e7d410a193e90eabfab6e839589cfa2b209df315, last modified 2025-05-04), the HF API record, the author profile https://huggingface.co/MAdel121, the Zenodo DOI 10.5281/zenodo.12860997, and a web search.
- No license anywhere: the dataset API record has no license tag, and the README has no license section or terms. The author profile lists models and datasets but states no terms.
- Sources are only described by letter codes: A ~465 h "long clips, heavy overlap", B ~65 h, C ~5 h dual-channel conversations, D ~2.5 h "YouTube excerpts", other under 5 h. No names, URLs or licenses for any of them. The cleaning kept about 12 % of 570 raw hours.
- Zenodo DOI: two fetches timed out, then https://zenodo.org/records/12860997 returned not-found (CRAWL_NOT_FOUND). A search of zenodo.org for the dataset found nothing under this name. The dataset page's usage example still has a placeholder id, so the README looks unfinished. No paper or linked repo was found.
- Conclusion: the terms are UNRESOLVABLE from public sources. The training audio probably includes third-party broadcast or YouTube material (source D is YouTube), so redistribution and commercial rights are unknown. The MIT tag on the model does not clear it.
- Consequence: keep MAdel121/whisper-small-egyptian-arabic (and the identical-weights copy ismaeel-farag/...) as a private A/B test candidate only. Do not put it in the downloader manifest or ship it, unless Fa accepts the unknown dataset terms himself or the author clarifies. The other Egyptian lead (IbrahimAmin/code-switched-egyptian-arabic-whisper-small, trained on google/fleurs, CC-BY-4.0 per its own page as I recall, plus MohamedRashad/arabic-english-code-switching) has not had its dataset terms checked either.

## Dataset license corrections + Android library scan: android-vad (2026-12-01)
Part 1, dataset licenses for the other Egyptian lead (IbrahimAmin/code-switched-egyptian-arabic-whisper-small), read from the HF API this run:
- google/fleurs: license cc-by-4.0 (HF tag), dataset revision 70bb2e84b976b7e960aa89f1c648e09c59f894dd. This confirms the earlier "as I recall" note.
- MohamedRashad/arabic-english-code-switching: license GPL (HF tag license:gpl), revision 4a3bffc45219c35949470de32b8d4cb328b0ce11 (2024-07-04). The IbrahimAmin model is trained on it, so GPL-licensed training data sits behind a model tagged apache-2.0. Whether GPL applies to model weights is a legal gray area scout cannot settle. Under Fa's no-GPL rule, treat that model as NOT CLEAN too, not just the MAdel121 one. Both Egyptian fine-tunes stay private test candidates only.
Part 2, library: gkonovalov/android-vad (VAD for Android), commit 1b006d0aaf8fa269986a8c95a196055550c9b877 (2025-07-15). License: MIT (LICENSE.md text read; README says MIT, Georgiy Konovalov). Pattern grep for firebase, crashlytics, analytics, appcenter, sentry, billing: no hits. The only permission is RECORD_AUDIO in the example app (the library modules declare none). Hosts in code: only comment links (Microsoft docs, agner.org), no network calls found.
- Modules: webrtc (WebRTC VAD, native C++, no ML dependency, the lightest), silero (uses com.microsoft.onnxruntime:onnxruntime-android:1.22.0 plus the bundled silero_vad.onnx, 1807522 bytes, sha256 a35ebf52fd3ce5f1469b2a36158dba761bc47b973ea3382b3186ca15b1f5af28), yamnet (TensorFlow Lite audio-task library, sound classification, not needed).
- Reuse: the webrtc module gives a cheap on-device speech/silence gate with no model download, if the integrator does not want to call whisper.cpp's built-in Silero VAD. The silero module is redundant with whisper.cpp VAD and would pull onnxruntime (its source repo returned 404 for scout, see the open item). Prefer whisper.cpp's own VAD first, android-vad webrtc as the fallback.
- Limits: scout did not read the native WebRTC code or build anything, and WebRTC VAD detects speech/non-speech only, not words. Pattern scan is not proof. Mark ready-for-integrator for the webrtc module only, as an optional fallback.

## Clean-licensed small Arabic STT search (2026-12-01)
Asked for: weights AND training-data licenses verifiable, small model, Egyptian if possible. Method: HF API search "whisper tiny/base/small arabic", model cards, dataset cards. Nothing downloaded, converted or run. All WER values below are self-reported (HF marks them verified:false).
Data licenses checked:
- Mozilla Common Voice: CC0, per the Common Voice legal terms (https://commonvoice.mozilla.org/en/terms: "available under the Creative Commons CC0 public domain dedication" and "through MDC under a CC0 license, unless otherwise specified"). The HF dataset page for common_voice_17_0 shows no license tag, so the Mozilla terms page is the source. Common Voice Arabic is mostly MSA read sentences from many speakers, NOT Egyptian-specific.
- google/fleurs: CC-BY-4.0 (HF tag, already confirmed). Needs attribution.
- oddadmix/lahgtna-v3-small (267 h, 13 dialects incl. Egyptian 20 h train): no license field, no named sources in the card. UNRESOLVED.
- MGB-2/MGB-3 style broadcast data and Jordan-Audio (used by some models): terms not checked by scout, treat as unresolved.
Candidates:
1. Omar10lfc/whisper-small-arabic (revision f0367e3235ed..., HF card apache-2.0, base openai/whisper-small which is MIT). Data: Common Voice Arabic (CC0). model.safetensors 966995080 bytes (f32). WER 20.61 on "300 held-out clips of the Common Voice Arabic test split", baseline stock small 42.69 on the same clips (self-reported). Caution: the card says train/dev/test were combined, shuffled, and the first 25,000 clips used for training, so the "held-out" test clips may overlap training data; the 20.61 can be inflated. Not Egyptian. Verdict: A/B candidate (license-clean on card; accuracy claim unproven). Same size and speed class as stock small, so it will NOT be faster.
2. Mohammadawad1/whisper-tiny-arabic-finetuned-v1 (revision afa7e19244a4..., apache-2.0, base openai/whisper-tiny MIT). Data: Common Voice 17 Arabic (CC0). Weights are a pytorch_model.bin of 151099430 bytes: a pickle file, do not load it on an untrusted path; convert it in an isolated environment (or find a safetensors copy). WER 45.26 (CER 16.03) on CV17 test, self-reported. Tiny class is the fast option but 45 % WER is poor. Verdict: A/B candidate for speed only. Not Egyptian. Training details on the card are empty ("More information needed").
NOT CLEAN or unresolved, do not use: oddadmix/whisper-small-arabic-dialectal-v2 (data license unresolved), RingoJet/whisper-small-egyptian-arabic-mgb3 (no dataset named on the card, MGB-3 terms unchecked), YazanSalameh/Whisper-base-Arabic (data includes MGB-2 transcripts and Jordan-Audio, terms unchecked), the two earlier Egyptian fine-tunes (MAdel121 unresolvable terms; IbrahimAmin GPL training data).
Stock baseline: openai/whisper (MIT) ggml tiny/base/small from the whisper.cpp pins remain the cleanest on weights, with the caveat that OpenAI does not publish the training data.
Conclusion: no model found that is clean AND Egyptian AND small. The clean choices are Common Voice fine-tunes (MSA-leaning) or stock Whisper. For speed, the practical lever is the model size (base-q5_1 60 MB, tiny) plus VAD chunking, not a fine-tune. Fa's own recorded Egyptian clips, consented and licensed by him, would be the only fully clean Egyptian training data.

## Whisper ggml sources for the mic app (license and hash pinning)

Source: https://huggingface.co/ggerganov/whisper.cpp, model repo sha 5359861c739e955e79d9a303bcbc70fb988958b1 (read via the HF API on 2026-12-01). Card license: mit. Metadata review only. Nothing downloaded, hashed locally or run. Not tested on Fa's phone.

License: HF card says MIT. The weights are OpenAI Whisper converted to ggml, and OpenAI Whisper is MIT. whisper.cpp code is MIT. Multilingual models (no .en) are the ones that do Arabic; .en models are English only, so do not use them.

Pinnable SHA-256 (HF LFS oid, API blobs=true), size in bytes:
- ggml-tiny.bin 77691713 be07e048e1e599ad46341c8d2a135645097a538221678b7acdd1b1919c6e1b21
- ggml-tiny-q5_1.bin 32152673 818710568da3ca15689e31a743197b520007872ff9576237bda97bd1b469c3d7
- ggml-tiny-q8_0.bin 43537433 c2085835d3f50733e2ff6e4b41ae8a2b8d8110461e18821b09a15c40c42d1cca
- ggml-base.bin 147951465 60ed5bc3dd14eea856493d334349b405782ddcaf0028d4b5df4088345fba2efe
- ggml-base-q5_1.bin 59707625 422f1ae452ade6f30a004d7e5c6a43195e4433bc370bf23fac9cc591f01a8898
- ggml-base-q8_0.bin 81768585 c577b9a86e7e048a0b7eada054f4dd79a56bbfa911fbdacf900ac5b567cbb7d9
- ggml-small.bin 487601967 1be3a9b2063867b937e64e2ec7483364a79917e157fa98c5d94b5c1fffea987b
- ggml-small-q5_1.bin 190085487 ae85e4a935d7a567bd102fe55afc16bb595bdb618e11b2fc7591bc08120411bb
- ggml-small-q8_0.bin 264464607 49c8fb02b65e6049d5fa6c04f81f53b867b5ec9540406812c643f177317f779f

The README also lists git SHA-1 values per model. Prefer the SHA-256 above: the app should verify it after download and refuse on mismatch. Download URL pattern: https://huggingface.co/ggerganov/whisper.cpp/resolve/<repo sha above>/<file>. Pinning to the repo sha instead of main keeps the file from changing under us.

tokens.txt: the ggerganov/whisper.cpp repo has NO tokens.txt. The vocabulary is inside each ggml .bin, so whisper.cpp needs no separate tokenizer file. A tokens.txt is a sherpa-onnx convention (sherpa-onnx whisper models). If the keyboard app expects tokens.txt, it is using sherpa-onnx whisper files, which are a different source and must be vetted separately. I have not seen the keyboard builder's exact download URLs, so I could not check what the app really fetches.

Verdict: READY for license (MIT) and hash pinning. Recommended Arabic picks by speed: tiny-q5_1 (32 MB), base-q5_1 (60 MB), small-q5_1 (190 MB). Accuracy for Egyptian Arabic is not measured here. Open: confirm the app's real URLs match this repo and pattern.

## Keyboard app STT models: license and hash check (small = NOT CLEAN on data terms)

Metadata review via HF API and raw cards on 2026-12-01. Nothing downloaded, hashed locally or run. Not tested on Fa's phone.

SMALL: https://huggingface.co/pantinor/sherpa-whisper-small-arabic-dialectal-v2 (repo sha 8e302bf869145f33ee66c3702df5c1b82d7902d8)
- It is a sherpa-onnx int8 conversion of oddadmix/whisper-small-arabic-dialectal-v2 (card base_model; upstream repo sha 1bc3e652fd4c0a4dfc9a94c8629af219ffaddff1). Yes, it is the same fine-tune I flagged earlier.
- Declared license on both repos: apache-2.0. Base openai/whisper-small is MIT.
- Training data: oddadmix/lahgtna-v3-small (54.6k clips, 267 h, 13 dialects). Its dataset card (sha ae0c5434f0d40c47db8953bbdba523666136747c) has NO license field and names NO source corpora. I found nothing that says where the audio came from or under what terms.
- So the weights' own license is declared Apache-2.0, but the training-data terms are UNRESOLVED. Verdict: NOT CLEAN under our rule (data terms unverifiable). It ships in the keyboard app today, so this is a live issue. The conversion author is a third party (pantinor), not oddadmix.
- Files and sha256 (HF LFS): decoder.int8.onnx 262708124 B 146ea218d11eab066f0fad6a716f3d58d5b72252b5a1f88fec16209b269ed1af; encoder.int8.onnx 112154512 B 90c61176abb1ac46b98e90fcb0f797686953f44e7c5d9508f1f216c628ccb26c; tokens.txt 816730 B (not LFS, no sha256 published; git oid only).
- Self-reported (card, not independently verified): upstream WER 0.4034 on its balanced test, Egyptian 0.340; the converter measured 0.486 on a 35-clip Egyptian sample, versus 0.632 for stock small.
- The card links to a third-party scout report on GitHub that I did not read.

TINY: https://huggingface.co/csukuangfj/sherpa-onnx-whisper-tiny (repo sha 65176e2deb88badc814a94058666cadccc29b61c, last modified 2024-07-13)
- The repo has no README and no license metadata (cardData null). The weights are a conversion of stock OpenAI Whisper tiny, which is MIT, but this repo does not state a license itself. Verdict: likely clean (MIT upstream), but the license is inferred, not stated on the repo. Treat as A/B READY pending a LICENSE note or pinning to the official sherpa-onnx release asset instead.
- Files and sha256: tiny-encoder.int8.onnx 12937772 B d24fb083ae3b1041fc24e97971d60e280c9342201fbb67b0ab428a8b4a51a434; tiny-decoder.int8.onnx 89855401 B d2fece8dd42771f1df975c6c0445770d0c292bf7547c2cae04a6c0cc57540925; tiny-tokens.txt 816730 B (no sha256 published; same size as the small model's tokens.txt, as expected for the stock multilingual vocabulary).
- tiny is the multilingual model (no .en), so it can do Arabic, but its Arabic accuracy is poor and was not measured here.

Recommendation: the keyboard app should pin by repo sha plus sha256 and verify after download. For the small model, either swap to a clean option (stock whisper small/base ggml from ggerganov/whisper.cpp, MIT, hashes logged above, or the Common Voice fine-tune in the clean STT section, which is CC0 data but not Egyptian) or have Fa decide to accept the unresolved data risk. That is Fa's decision, not mine.

## Closing items (2026-12-01 evening): onnxruntime, Tesseract4Android, VAD recommendation, license note

onnxruntime source scan: NOT DONE, unverifiable from here. github.com/microsoft/onnxruntime and its API both return not found from my fetch tool, so I could not scan the source. What I did check, as metadata only: Maven Central has com.microsoft.onnxruntime:onnxruntime-android with release 1.22.0 and newer up to 1.32.0 (maven-metadata.xml at https://repo1.maven.org/maven2/com/microsoft/onnxruntime/onnxruntime-android/maven-metadata.xml). The 1.22.0 POM declares MIT and SCM github.com/microsoft/onnxruntime. I did not scan the AAR contents and have no verified checksum of it, so nothing here shows the binary is free of telemetry. The integrator should hash the AAR against the .sha256 file Maven publishes and scan the unpacked AAR before use, or avoid it and use whisper.cpp (no onnxruntime).

Tesseract4Android coordinates: from the project README (https://github.com/adaptech-cz/Tesseract4Android, license Apache-2.0): implementation 'cz.adaptech.tesseract4android:tesseract4android:4.9.0' (an OpenMP variant tesseract4android-openmp:4.9.0 also exists), served from JitPack (maven url https://jitpack.io), NOT Maven Central (Central search found 0 artifacts for this group). The JitPack build list for the group (https://jitpack.io/api/builds/cz.adaptech.tesseract4android/tesseract4android) shows several versions as ok; I did not confirm that 4.9.0 specifically is listed ok. It needs separate tessdata files (including Arabic), whose license (Apache-2.0 in the tessdata repos) I have not re-checked here. Nothing was built or run.

VAD recommendation for the integrator (Vosk-first per the current queue): 1) With Vosk, use Vosk's own end-of-utterance detection first and add no separate VAD dependency yet. 2) If the whisper path is used, use whisper.cpp's built-in VAD with the Silero VAD model (MIT), pinned at the whisper.cpp commit b028db2e noted in the Silero section above. That adds no extra library. 3) Do not add android-vad or another wrapper unless the above is not enough (see the android-vad scan). Not tested on Fa's phone.

Standing model-license note: allowed licenses are MIT, Apache-2.0 and BSD only, for code AND weights AND training data. A model with unverifiable training-data terms is NOT CLEAN even when its repo says Apache-2.0. As of today this applies to pantinor/sherpa-whisper-small-arabic-dialectal-v2 (shipped in the keyboard app) and to every Egyptian fine-tune found. Clean fallbacks: stock Whisper ggml (MIT, sha256 pins above) and Common Voice fine-tunes (CC0 data, MSA-leaning). Pin every model by repo commit and sha256, and verify after download. No payments, banking or billing code anywhere in Nova.


## Offline voice pack "not ready" (Nabra JS pack): code reading, not reproduced (2026-12-02)

Engine: oddadmix/Nabra-7M-Distill-ONNX (Apache-2.0, repo sha bbac0f1e6b001bfae89871be366a4b000180deb2, model_fp16.onnx) run with onnxruntime-web 1.22.0 (WASM) plus espeak-ng 1.52 WASM from Oddadmix/nabra-tts (@main, unpinned). The nabra-tts README says the bundled espeak-ng is GPL-3.0-or-later, which breaks our MIT/Apache/BSD rule. Files are downloaded at run time from jsdelivr and huggingface into IndexedDB (ai-agent/index.html, file list about lines 2765-2772, nbDownload about 2779-2799, nbSetup0 about 2801-2814). No ort or wasm file is in the repo or app assets (assets hold only skills/).
Symptom: "no available backend found. ERR: [wasm] TypeError: Failed to fetch" after a successful download.
Likely cause (not proven): the page loads from file:///android_asset/www/index.html (MainActivity.java about lines 143 and 940), an opaque file:// origin. ORT is given blob: URLs for its .mjs and .wasm and runs in a proxy worker (ort.env.wasm.proxy=true, about lines 2805-2806), and fetching or importing those blob: URLs from the worker fails.
Fixes in order: (1) test with localStorage aiOrtProxy='0'; (2) serve the page through WebViewAssetLoader on https://appassets.androidplatform.net and ship pinned local ORT files (MIT) with relative wasmPaths; (3) or drop this pack and keep the native voice. Also open: espeak-ng GPL and fp16 on the WASM provider.

## Stack check for the proposed Kotlin architecture (2026-12-02)

Apache-2.0: Kotlin, AndroidX (Compose, Room, DataStore, WorkManager), Retrofit, OkHttp, KSP. Transitive dependencies not checked. Platform limits: WorkManager periodic minimum 15 minutes; Android 14 requires a foreground service type; Google Play prohibits autonomous Accessibility automation unless a verified accessibility tool, so distribution is by sideloaded APK; canPerformGestures must be set for gestures. Not checked: Android 13+ restricted settings for sideloaded accessibility services. Note: docs/LIBRARIES.md is stale compared with the scout findings above (Tesseract/whisper/sherpa status, STT license verdicts).
