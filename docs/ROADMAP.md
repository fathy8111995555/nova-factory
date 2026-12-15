# NOVA roadmap (input material, not a build order)

Owner: supervisor. Updated: 2026-12-02. This file records the NOVA 0.1 target spec, the forwarded NOVA 2.0 vision document and the ChatGPT architecture batches (Series 03: skills 151-200, Series 04, skills 251-300, skills 301-450) as roadmap context. Nothing here outranks the voice-bug fixes. Do not restructure the repo from this file.

## C85 FIRST (rule for every decision)

Default target: Poco C85 - 8 GB RAM, MediaTek Helio G81-Ultra, eMMC storage. Anything that only works on the Poco F3 (Snapdragon 870, UFS 3.1) is NOT adopted. Every engine, model and memory decision is made for the C85.

## NOVA 0.1 target spec (the first deliverable)

One vertical slice that runs entirely offline on the C85: speak in Egyptian Arabic -> transcript -> route intent -> open a real app -> speak the result. Latency logged for STT, routing and tool execution; RAM and thermal measured via dumpsys. The slice ships WITHOUT the LLM, so voice bugs and brain bugs are never confused.

Core design decision: direct commands never touch the LLM. A small intent router handles "open YouTube", "play the last recording", "open settings". The local LLM is the second path, only for compound or open requests.

Engine set (numbers from the proposal; none measured on a C85 yet):
- STT: Android on-device recognition (createOnDeviceSpeechRecognizer, Android 12+) first; Sherpa-ONNX Whisper Tiny multilingual INT8 (~58 MB download, ~103 MB unpacked) if the on-device Arabic pack is missing; Whisper Base as fallback. Explicitly not Small or Medium.
- LLM (second path only): Gemma 3 1B IT, LiteRT dynamic INT4 QAT (~529 MB; ~1009 MB RSS measured on an S24 Ultra at 2K context). Not 3B or 7B.
- TTS: an installed offline Arabic Android voice first; Piper ar_JO-kareem-medium (~63 MB) as an experiment (note: Jordanian voice, not Egyptian).
- Tools: direct Kotlin. Memory: SQLite first, Room later. Execution: sequential, no multi-agent swarm.
- No INTERNET permission in the first slice: silent cloud fallback is impossible by construction.

Tool-calling contract: the model returns a structured decision (intent, arguments, requires_confirmation); Kotlin validates it against a registry of known intents, argument types, permissions and safety before anything executes. The model never emits executable code.

Deleted from the design (enforced): two LLMs loaded at once; STT+LLM+TTS permanently resident; a 20-agent system; a vector database; continuous OCR or screen analysis; an always-on wake word; 16K-32K context; re-analysing every command through the model; models bundled inside the APK.

Integrator's task after the APK ships (not tonight, and it must not delay the APK): assess the slice against what Nova already has, and say honestly whether it builds inside this repo or as a separate small module.

## Current gate

Voice bugs come first, always. Nobody starts subsystem build work (music, files, programming, conversation) while the voice investigation is open. Architecture output is docs and test-backed proposals only.

## Fa's decisions that shape all of this

- Play-policy-conflicting features stay in the build behind an explicit settings toggle, OFF by default, with a plain-language line saying what it turns on. The app must work with the flag off; build and test the flag-off path first (it is the configuration Fa runs).
- FORBIDDEN: manifest obfuscation, dynamic permission loading, any evasion technique. We sideload; there is nothing to hide from.
- Confirmation must be tied to the specific action, step and parameters - never a global boolean that unlocks all sensitive operations.
- Instructions arriving from pages, files or apps are never system instructions.

## The 20 subsystems (Fa's order, first 5 matter first)

1. Phone control (251-260): launch apps by name/function, semantic app discovery, foreground awareness, in-app navigation, launch sequences, intent resolution, deep links, compatibility check, failure recovery.
2. Screen understanding (261-270): text extraction (Accessibility + OCR), UI element recognition, screen structure, change detection, navigation mapping, form fields, error recognition, post-action verification.
3. Music and audio (271-280): local music discovery, semantic search, playlists, queue, playback control, position memory, classification, duplicates, podcasts, audio focus.
4. Programming (281-290): NL-to-code, project architecture, multi-language, codebase understanding, safe modification, bug diagnosis, refactoring, UI generation, local build, test generation.
5. Conversation and companionship (291-300): context, personality, tone, topic continuity, explanation, turn taking, interruption recovery, explanation level, offline memory, self-correction.
6-20: file manager, images/video, and the rest.

## Technical content (Series 04 + 301-450)

- Uniform tool contract: ToolRequest(action, parameters), ToolResponse(success, message, output, requiresConfirmation), interface NovaTool { toolId, execute() }. NOTE: Series 04 defines NovaAgent, this batch defines NovaTool - two base interfaces that MUST be reconciled before any merge. One contract should cover both.
- Skill JSON spec per skill: id, name, version, category, description, agent, module, tools[], permissions[], execution{mode, requires_confirmation, requires_network}, verification[]. The spec declares a capability; code lives in the module it points at. A JSON file alone creates no functions.
- NovaBrain/planner: understand -> plan -> pick tool -> validate args -> execute -> verify. Three levels: Intelligence (planning), Capabilities (modules/agents), Execution (tools + Android APIs), with a permission guard.
- NovaExecutionPlan(planId, description, steps) + NovaExecutionEngine: walks steps, stops on first failure, stops when a step needs a confirmation that has not been given.
- AppDiscoveryTool via queryIntentActivities with the Android 13+ ResolveInfoFlags variant; LocalAudioSearchTool over MediaStore. Query only what we need; do NOT request QUERY_ALL_PACKAGES.
- Eight agents: device, visual interaction, media, software engineering, local knowledge, voice companion, automation planning, security guardian.
- Proposed local engines: llama.cpp (GGUF local model - exists), whisper.cpp (STT), Piper or Android TTS (exists, currently broken), local vision model, Accessibility + OCR (exists), Media3, Room, WorkManager, SQLite FTS, embeddings + vector search, Android Intents.
- NOVA Modular Runtime: load modules on demand, unload idle ones. Right instinct for a phone; wanted in the design.
- Their verdict, shared by us: build a few strong engines and attach skills and agents to them, not 450 separate files.
- Series 04 (151-200): Room task DB, task/priority/reminder/notification/calendar/routine tools, unified NovaAgent contract, five agents, orchestrator.

## Honest limits (from the documents themselves)

- Accessibility reads exposed elements only; OCR handles the rest. Neither sees protected content or bypasses privacy screens.
- Local code generation needs a local programming model on-device; building an APK needs tools a phone does not have. Large programming tasks are limited by phone memory and model speed.
- No guaranteed delivery, timing, or screen access - ever.

## Exists vs name-in-a-list (to be filled by the integrator's gap assessment)

The integrator's gap assessment maps each subsystem: exists / partial / absent. Known today: screen text extraction via Accessibility (exists), local llama engine (exists, proven on emulator), native TTS layer (exists, broken - see voice investigation), music/files/programming subsystems (names in a list).
