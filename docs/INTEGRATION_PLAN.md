# Nova integration plan

Updated 2026-11-30 20:30. Rules: free and open source only, license kept and commit pinned, no telemetry, one library per branch, main stays green, models are downloaded in the app (not in git). Nothing here is tested on a phone yet. CI and emulator only.

## Primary choice per function

| Function | Primary | Fallback | Not used (reason) |
|---|---|---|---|
| Local LLM | llama.cpp on device (branch feature/llama-local, queued) | Ollama on a PC or Termux (done, configurable) | MediaPipe LLM (no vetted Android sample) |
| Long tasks | Gemini free tier, key stored only on the phone (done) | local model | none |
| Speech to text | whisper.cpp engine from the arabic-keyboard app (branch feature/voice-input, planned) | sherpa-onnx | Vosk Arabic models (licenses not all confirmed, weak on Egyptian Arabic) |
| Text to speech | Android system TTS (in use) | sherpa-onnx TTS (queued) | none |
| OCR | Tesseract4Android with ara.traineddata (branch integrator/ocr) | none yet | none |
| Screen control | Nova accessibility service (on main) | none | droidrun (telemetry code) |
| Voice activity, keyword | sherpa-onnx (queued, after STT) | none | none |

## Dependency map

- Agent loop needs: ModelClient (ModelRouter), UiController (NovaUiController needs NovaAccessibilityService), AppPolicy and WorkProfiles (allowed apps), ReflectionStep, PerAppMemory.
- ModelRouter needs: ModelSettings (Ollama), Gemini key from prefs, and later LocalLlamaClient (llama.cpp library + GGUF model).
- Voice input needs: whisper.cpp library (ggml), a Whisper model downloaded in the app, microphone permission, and the agent loop.
- OCR needs: Tesseract4Android, androidx.annotation (so android.useAndroidX=true), ara.traineddata downloaded in the app.
- sherpa-onnx needs: onnxruntime (bundled in its AAR) and per-task models.

## Overlaps and conflicts

| Risk | Where | Decision |
|---|---|---|
| Two copies of ggml (llama.cpp and whisper.cpp each carry one) | native libs | Build both against one pinned ggml, or load them as separate libraries with hidden symbols. Test loading both in one process on the emulator before merging the second one. |
| Several STT engines (whisper.cpp, sherpa-onnx, vosk) | voice | One at a time. whisper.cpp first. sherpa-onnx only if whisper is too slow. Vosk not added. |
| Several LLM backends | model layer | Only through ModelClient. ModelRouter picks. No second code path. |
| ABI and size | all native libs | Ship arm64-v8a for phones. x86_64 only in the debug build for the emulator. APK size is not a limit (Fa), but GitHub files over 100 MB cannot be committed, so models are downloaded. |
| AndroidX flag | Tesseract4Android | integrator/ocr sets android.useAndroidX=true. Main keeps false until that merges. |
| onnxruntime duplicates | sherpa-onnx, any other ONNX user | Add sherpa-onnx last, one onnxruntime only. |
| Same permission asked twice (microphone) | voice and keyboard | One place in Nova Control. |
| Model licenses | every model | Record per model in docs/LIBRARIES.md before download is enabled. Qwen2.5 sizes differ in license, check the exact one. |

## Task list

| # | Task | Owner | Status |
|---|---|---|---|
| 1 | Accessibility service, AppPolicy, Nova Control screen | dev | done on main (CI green) |
| 2 | PerAppMemory, ModelSettings, ModelRouter, NovaUiController, /agent | dev | done on main (CI green) |
| 3 | Work profiles and settings screen | dev | pushed, CI being checked |
| 4 | Emulator test of the accessibility service | dev | todo |
| 5 | On-device llama.cpp + in-app GGUF download + LocalLlamaClient | dev | next, branch feature/llama-local |
| 6 | OCR with Tesseract4Android | integrator | on integrator/ocr, not merged |
| 7 | Voice input from arabic-keyboard engine | dev with the keyboard builder | planned, branch feature/voice-input |
| 8 | whisper.cpp library check with llama.cpp (ggml clash test) | dev | after 5 |
| 9 | sherpa-onnx (TTS, VAD, keyword) | dev | queued |
| 10 | Vet the leads in scout.md (Juyu-phone-agent, Phyllon-Tech/android_agent, closepaw) | scout | open |
| 11 | Merge branches to main after green CI and an emulator check | integrator | ongoing |
| 12 | Keep docs/LIBRARIES.md and this file current | dev | ongoing |

## Capability matrix (updated 2026-11-30)

Nova's goal: do almost anything on the phone, except money. Money is a hard refusal, never ask-then-do. Status: "has" means code is on main or dev/no-money with CI green. Nothing is tested on a phone yet.

| Capability | Can Nova do it | How and limits |
|---|---|---|
| Open apps, tap, type, scroll, back, home in any allowed app | Yes (has) | Accessibility service. Only apps switched on in Nova Control. Needs the user to enable the service in Android settings. |
| Read the screen | Yes (has) | Accessibility tree as numbered text. Password fields are never read. Apps that block accessibility (some secure screens) show nothing. |
| Notes, time, battery, apps list, text to speech, open web page | Yes (has) | Built-in commands, no model needed. |
| Switch work profile, choose model | Yes (has) | Nova Control screen or /profile. |
| Draft messages | Yes | Nova writes the text. Sending as Fa needs in-app confirmation. SEND_SMS and CALL_PHONE are not requested. |
| Send messages, make calls as Fa | Only with in-app confirmation | Not built yet. Never silent. |
| Delete things (files, chats, apps) | Only with in-app confirmation | RiskGate asks. Not silent. |
| Files and media | Planned | Storage permissions are declared. File actions come after the skills loader and need the same confirmation for deletes. |
| Search the web | Yes | Open a page in Nova, or through a browser app. No account logins by Nova. |
| Notifications | Planned | Notification listener not built yet. |
| Scripts through Termux (Python, Node) | Planned | Only if Termux is installed and allowed. Each run needs in-app confirmation. |
| Voice input | Planned | Branch feature/voice-input from the arabic-keyboard engine. |
| OCR | Planned | integrator/ocr (Tesseract4Android). |
| On-device model | Planned | feature/llama-local. Until then Ollama (PC or Termux) or Gemini for long tasks. |
| Settings navigation | Yes in principle | Settings app is on the suggested list. Security settings, developer options, factory reset, VPN and admin are refused by RiskGate. |
| Password fields, OTP codes | No | Never read or typed. |
| Money: payments, transfers, purchases, billing, bank and wallet apps | No, refused | Refused before any model call, refused again if a model asks for it, and bank and wallet apps cannot be allowed or opened. Detection is keyword based, so an unusual wording could slip past. That is why the app block exists too. |
| Anything in a blocked or unallowed app | No | The per-app allow list always wins. |

## Skills loader (task, plan)

Goal: load vetted agent skills (from docs/skills-inventory.md and scout.md) as inert text hints. Rules: skill text is data, never code. Never run bundled scripts. Keep each skill's LICENSE and pin its commit. RiskGate, AppPolicy and the money refusal always win over a skill. Only skills with a clean auditor verdict are added. Owner: dev. Status: planned, waiting for the auditor verdicts. Existing pieces: SkillIndex and SkillScan on main.
