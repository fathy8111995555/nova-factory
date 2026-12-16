# The emulator gate

What it is: `.github/workflows/nova-emulator.yml` builds the engine for x86_64, puts the model on the
device, and runs the instrumentation tests so a screenshot of an answer is evidence and not a drawing.

## Run 28 (commit 645abbef) — failed, cause found

- Every step before the emulator passed, including the x86_64 engine build (2m 56s) and the model
  download.
- The emulator booted and the model reached the device:
  `491400032 bytes in 4.399s`.
- Then `gradle :app:connectedDebugAndroidTest` returned non-zero, and the emulator runner treated
  that as the end of the script. The lines after it never ran, so the run summary never got the
  gradle tail, the test's own notes, or `df -h /data` — and `shots/` stayed empty, which is why the
  screenshots step found no PNGs.

So the failure is inside the tests, and the reason was unreadable because the script stopped before
recording it. That is a defect in the gate, not in the app.

## Fixed

The gradle line is now `... || STATUS=$?`, so the script always reaches the summary block. The next
gate run writes the last 80 lines of the gradle log, the device notes from
`/sdcard/Download/nova-inference.txt`, and the device's free space into the run summary, where it can
be read without the log viewer.

## Open

No gate run has passed yet. Until one does, real inference on a device and the first-launch download
are unproven on hardware; the delivery APK was built, signed and checked, and that is all.


## 2026-12-16, after the three fixes

The prompt now carries a budget so it cannot overflow the context, the chat header opens the one
settings screen, and the bottom bar sits clear of the system bars. The APK built after these fixes is
still unproven on hardware: it is checked on a phone, not here.
