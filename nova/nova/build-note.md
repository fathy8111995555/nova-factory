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
## The fix in this build

The previous build could not start. `rikka.shizuku.ShizukuProvider` was declared
`android:exported="false"`, and the Shizuku library throws `IllegalStateException("android:exported
must be true")` from `attachInfo`, so the process died while it was binding the application. The
provider is now exported, which is the shape the library documents and requires, and the permission
on it is what keeps it reachable only by the Shizuku server. The device gate now fails when the
instrumentation records no reply, and it names this failure directly through
`OpensTest.theShizukuProviderIsDeclaredTheWayItsLibraryRequires`.

With that fix the gate recorded a real reply from the shipped model on the emulator: 60 prompt
tokens, a 512-token reply budget, a 4096-token context.
