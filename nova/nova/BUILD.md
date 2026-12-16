# Nova delivery build

What this build contains, and what it has to prove:

- The prompt is measured in the model's own tokens (the JNI tokenizer, carried through the router),
  and the question is sent as one ChatML turn that ends at `<|im_end|>`.
- The engine library is built from the pinned llama.cpp in the same run, and the packaged
  `libnova_llama.so` is checked for `nativeCountTokens` before the APK is attached.
- The build number grows by one per build, is read back out of the signed APK, and is refused if it
  is not above the last recorded one.
- The device gate prints the prompt token count, the reply room, the reply itself, and the engine's
  own log line when it refuses a prompt.

Evidence for every number lives on the `evidence` branch after the run.
