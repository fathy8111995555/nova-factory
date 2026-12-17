# The emulator gate

`nova-emulator.yml` runs on pushes that touch this directory. This note is the file that lets the
gate be re-run for a commit that changes only the engine: edit it and push with a message that does
not start with `build:`, so the gate runs without starting another APK build.

The gate builds the engine for x86_64, pushes the pinned model to the device and runs
`RealInferenceTest`, which asks one question and writes the prompt tokens, the reply budget and the
model's own reply into `nova-inference.txt` and into logcat under `NovaInference`.
