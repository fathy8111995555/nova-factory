# Third-party code in Nova

Every entry keeps its license text under third_party/. Free and open source only.

## a11ypilot (adapted)
- Source: https://github.com/azizahmed45/a11ypilot, commit 66bb271
- License: Apache-2.0, see third_party/a11ypilot/LICENSE and third_party/a11ypilot/NOTICE
- Used in: app/src/main/java/com/builder/htmlapp/engine/ScreenDsl.kt (compact screen text for the agent)
- Changes: rewritten behind a DslNode interface, secret-looking text masked before any model sees it. No MCP server. Every action still goes through the existing gates.

## llama.cpp (MIT)
- Source: https://github.com/ggml-org/llama.cpp, commit 616c931e4b6ea7dc8d3f59e2e056d056ffcbd8af
- License: MIT, see third_party/llama.cpp/LICENSE. The source is cloned at the pin in CI and never committed.
- Used in: libnova_llama.so (app/src/main/cpp-llama, scripts/build-llama-android.sh), reached through JniLlamaEngine.
- The library shipped in app/src/main/jniLibs/arm64-v8a/libnova_llama.so is the observed binary from the public
  1218 release, imported with both digests pinned (APK c9a55535…, member b1c1bf8e…). It is not a rebuild from the
  pin above; a rebuild produces different bytes from the same source and the same JNI surface.
- Model: Qwen2.5-1.5B-Instruct Q4_K_M, Apache-2.0, pinned by size and sha256 in LlamaModel. Downloaded by the app, never in git.
