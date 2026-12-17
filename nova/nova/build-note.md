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

## The model ships inside the APK

The previous build downloaded the 491,400,032-byte model from Hugging Face on the first launch. Fa's
decision on 16 Dec was the opposite: the model belongs inside the APK, chosen automatically, with
nothing for the user to set up. This build does that. First run copies `assets/model.gguf` into the
app's own storage, so a phone with no network answers on the first launch. The download stays only
as the last resort for a build that shipped without the asset, and the screen asks before it starts,
because it is half a gigabyte of someone's data. The install screen also offers the phone's own file
picker and the system settings, so a failed install is never a dead end.

The build prints the model's entry and size from the APK itself, and refuses the build when that
size is not 491,400,032.
