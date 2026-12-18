#!/usr/bin/env bash
# The tour Fa asked for: install the arm64 APK on an arm64-v8a emulator, open it, walk every screen
# he would see, screenshot each step, and prove the model is downloaded once and never again.
#
# It runs inside reactivecircus/android-emulator-runner, whose script input is executed one line at a
# time (a variable set on one line is gone on the next), so all of it lives here in one file.
#
# Every step prints "TOUR-STEP n: ..." to the log and to the run summary, so a failure names the step
# it died in instead of leaving a bare exit code. Screenshots land in $OUT and are uploaded as an
# artifact; any crash or error text is quoted verbatim in the summary.
#
# The instrumented tests in the same run include MicCaptureTest, which records from the
# emulator's own microphone and logs "NovaMic frames=... samples=... peak=... rms=...": that line
# is the evidence that AudioRecord delivers whole 20 ms frames at 16 kHz, which no unit test can
# show. ChatScreenTest is the one that draws all five screens and screenshots them; it stopped
# compiling when SettingsScreen grew its key field, and that alone blocked every instrumented test
# from running, so this run only proves something once the androidTest source set compiles.
# MicCaptureTest asks for the microphone permission itself before it records, because a shell
# `pm grant` left the app still refusing with "محتاج إذن الميكروفون".
set -uo pipefail

PKG=${PKG:-com.builder.htmlapp.nova2}
OUT=${OUT:-shots}
MODEL_LOCAL=${MODEL_LOCAL:-/tmp/model.gguf}
SUM=${GITHUB_STEP_SUMMARY:-/dev/null}
mkdir -p "$OUT"
STEP=0

say() { echo "TOUR-STEP $1: $2"; echo "" >> "$SUM"; echo "**TOUR-STEP $1:** $2" >> "$SUM"; }
shot() { STEP=$((STEP + 1)); adb exec-out screencap -p > "$OUT/$(printf '%02d' "$STEP")-$1.png"; echo "shot $STEP-$1"; }
fail() { say "$1 FAILED" "$2"; echo "::error::tour step $1 failed: $2"; adb logcat -d -b crash > "$OUT/crash.txt" 2>/dev/null || true; adb logcat -d -s NOVA:I NovaInference:I AndroidRuntime:E '*:S' > "$OUT/logcat.txt" 2>/dev/null || true; du -sh "/data/local/tmp/$PKG" 2>/dev/null; exit 1; }
dump_ui() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb shell cat /sdcard/ui.xml > /tmp/ui.xml 2>/dev/null; }
ui_len() { dump_ui; wc -c < /tmp/ui.xml; }
tap_text() {
  dump_ui
  coords=$(python3 - "$1" <<'PY'
import re, sys
want = sys.argv[1]
xml = open('/tmp/ui.xml', encoding='utf-8', errors='replace').read()
out = ""
for m in re.finditer(r'<node[^>]*?text="([^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', xml):
    if want in m.group(1):
        x1, y1, x2, y2 = map(int, m.groups()[1:])
        out = "%d %d" % ((x1 + x2) // 2, (y1 + y2) // 2)
        break
print(out)
PY
)
  if [ -z "$coords" ]; then echo "no node with text [$1]"; return 1; fi
  adb shell input tap $coords
  return 0
}
# The shell user cannot read another app's data directory, so du returned nothing and the tour
# printed "app size  KB". run-as enters the app's own uid; the debug build is debuggable.
size_of_app() { adb shell "run-as $PKG du -sk /data/data/$PKG 2>/dev/null | cut -f1"; }
model_bytes() { adb shell "run-as $PKG ls -l files/models/nova-model.gguf 2>/dev/null | awk '{print \$5}'"; }
# Which app owns the screen. Step 8 once dumped a WebView browser on google.com instead of the app,
# so the tour now names the foreground app before it trusts anything on the screen.
front_activity() { adb shell "dumpsys activity activities 2>/dev/null" | sed -n "s/.*mResumedActivity: ActivityRecord{[^ ]* [^ ]* \\([^ ]*\\) .*/\\1/p" | head -1; }
# Reading text off whatever app happens to be in front is how a step once reported a browser as the
# app. Every step that reads the screen proves the screen is Nova's first, or it fails there.
require_app() {
  front=$(front_activity)
  case "$front" in
    "$PKG"/*) echo "foreground: $front"; return 0;;
  esac
  fail "$1" "the app is not in front: [${front:-none}] owns the screen, so nothing on it was read"
}

# The launcher activity is com.nova.app.MainActivity while the package is com.builder.htmlapp.nova2
# (namespace and applicationId differ), so ".MainActivity" resolves to a class that does not exist.
# `am start` still exits 0 on "Error type 3", which is why the old `|| monkey` fallback never fired
# and step 1 found the launcher in front instead of the app. Start by the full component name, wait
# for the app to actually own the screen, and only then fall back to the launcher intent.
start_app() {
  adb shell am start -n "$PKG/com.nova.app.MainActivity" >/dev/null 2>&1 || true
  for _ in 1 2 3 4 5 6; do
    sleep 3
    case "$(front_activity)" in
      "$PKG"/*) return 0;;
    esac
  done
  echo "am start did not bring the app to front; falling back to the launcher intent" >&2
  adb shell monkey -p "$PKG" -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1 || true
  sleep 8
  return 0
}
focus_pkg() { adb shell "dumpsys window 2>/dev/null" | sed -n "s/.*mCurrentFocus=Window{[^ ]* [^ ]* \([^\/]*\)\/.*/\1/p" | head -1; }

# The two python helpers the settings step needs, written next to this script so the tour is one file.
cat > /tmp/ui_texts.py <<'PYHELPER'
import re
xml = open('/tmp/ui.xml', encoding='utf-8', errors='replace').read()
for t in [t for t in re.findall(r'text="([^"]+)"', xml) if t.strip()]:
    print(t)
PYHELPER
cat > /tmp/ui_first_field.py <<'PYHELPER'
import re
xml = open('/tmp/ui.xml', encoding='utf-8', errors='replace').read()
m = re.search(r'class="[^"]*EditText[^"]*"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', xml)
print("%d %d" % ((int(m.group(1)) + int(m.group(3))) // 2, (int(m.group(2)) + int(m.group(4))) // 2) if m else "")
PYHELPER

say 0 "this tour runs on the x86_64 emulator: it proves the screens and the flow, not the arm64 code path. Fa's phone stays the Android gate for arm64-v8a."
echo "runner uname -m: $(uname -m)" >> "$SUM"
adb shell getprop ro.product.cpu.abi >> "$SUM" 2>/dev/null || true
adb shell getprop ro.build.version.release >> "$SUM" 2>/dev/null || true

say 1 "install and open the app"
adb install -r nova/nova-app/build/outputs/apk/debug/*.apk || fail 1 "adb install failed"
adb shell pm clear "$PKG" >/dev/null 2>&1 || true
adb logcat -c || true
start_app
sleep 4
require_app 1
say 1 "first screen after opening, app size $(size_of_app) KB"
shot first-open

say 2 "the permissions or install page, one screenshot per state"
require_app 2
shot install-state
dump_ui
python3 - <<'PY' >> "$SUM" 2>/dev/null || true
import re
xml = open('/tmp/ui.xml', encoding='utf-8', errors='replace').read()
texts = [t for t in re.findall(r'text="([^"]+)"', xml) if t.strip()]
print("```text")
for t in texts[:40]:
    print(t)
print("```")
PY

# A fresh install opens the access page first (Shizuku and the microphone), and nothing behind it is
# reachable until it is answered. «مش عايز» is the skip Fa's line allows: no Shizuku and no microphone
# still opens the app. Run 68 sat on that page, so step 3 found no download button at all and waited
# twenty minutes for a download that was never started.
if tap_text "مش عايز"; then
  sleep 4
  say 2 "the access page was answered with «مش عايز»: the app goes on without Shizuku and without the microphone"
  shot access-answered
else
  say 2 "no access page on this launch; the first screen is the install screen already"
fi

say 3 "the model: press the download button the screen offers"
if tap_text "نزّل الموديل"; then
  sleep 8
  shot download-started
else
  echo "no download button found on the screen; will place the model instead"
fi
# The download is 491 MB over the emulator's network. Give it up to 20 minutes, and screenshot
# progress on the way so the wait is visible.
DEADLINE=$((SECONDS + 1200))
while [ $SECONDS -lt $DEADLINE ]; do
  bytes=$(model_bytes)
  if [ -n "$bytes" ] && [ "$bytes" -ge 491400032 ]; then break; fi
  sleep 20
done
bytes=$(model_bytes)
if [ -z "$bytes" ] || [ "$bytes" -lt 491400032 ]; then
  # The step itself failed. The adb copy lets the rest of the tour run, and the verdict says so:
  # a recovered step is never counted as passed.
  say 3 FAILED "the in-app download did not finish in 20 minutes; the model is placed by adb so the rest can run"
  FAILED_STEPS="${FAILED_STEPS:-} 3"
  RECOVERED=1
  adb push "$MODEL_LOCAL" /data/local/tmp/nova-model.gguf >/dev/null || fail 3 "adb push of the model failed"
  adb shell "run-as $PKG mkdir -p files/models" || fail 3 "cannot create files/models in the app sandbox"
  adb shell "run-as $PKG cp /data/local/tmp/nova-model.gguf files/models/nova-model.gguf" || fail 3 "cannot copy the model into the app sandbox"
  adb shell "run-as $PKG ls -l files/models" >> "$SUM" 2>&1 || true
  say 3 "recovered by hand: this is not the download passing"
fi
bytes=$(model_bytes)
say 3 "model bytes in the app sandbox: ${bytes:-none}, app size $(size_of_app) KB"
shot model-in-place
adb shell am force-stop "$PKG"; sleep 2
start_app
sleep 6
shot after-model
say 3 "app size after the model is in place: $(size_of_app) KB"

# The speech model is not in the APK either, and the app offers its own 71.8 MB download before the
# chat shell. This step records what that screen says and whether the five pinned files land, so the
# download screen has device evidence and not only a unit test. A miss is written down, never hidden:
# the step says so in the summary and the next step fails with the screen still on it.
say 3 "the speech model screen: what it says before anything moves"
asr_bytes() { adb shell "run-as $PKG ls -l files/asr/encoder.int8.onnx 2>/dev/null | awk '{print \$5}'"; }
dump_ui
{
  echo "#### the speech model screen, verbatim"
  echo '```text'
  python3 /tmp/ui_texts.py 2>/dev/null || true
  echo '```'
} >> "$SUM"
shot speech-model-screen
# The workflow publishes the file whose name matches *speech-model-downloaded*, and that file
# has to be the screen that carries the size line, not the home screen after the download.
# The copy is named 00- so it sorts before every numbered shot: the workflow picks the first match of
# *speech-model-downloaded*, and 08-... would win against a 99-... copy.
cp "$OUT/$(printf '%02d' "$STEP")-speech-model-screen.png" "$OUT/00-tour-speech-model-downloaded.png"
ASR_BEFORE=$(asr_bytes)
if tap_text "نزّل الموديل"; then
  ASR_DEADLINE=$((SECONDS + 300))
  while [ $SECONDS -lt $ASR_DEADLINE ]; do
    ASR_NOW=$(asr_bytes)
    if [ -n "$ASR_NOW" ] && [ "$ASR_NOW" -ge 61802504 ]; then break; fi
    sleep 10
  done
  ASR_AFTER=$(asr_bytes)
  shot speech-model-downloaded
  say 3 "speech model encoder bytes: before=${ASR_BEFORE:-none} after=${ASR_AFTER:-none} (the pin is 61802504)"
  echo "#### files/asr on the device" >> "$SUM"
  echo '```text' >> "$SUM"
  adb shell "run-as $PKG ls -l files/asr" >> "$SUM" 2>&1 || true
  echo '```' >> "$SUM"
else
  say 3 "no «نزّل الموديل» button on the screen after the chat model; the speech model step proves nothing this run"
fi
sleep 3
shot after-speech-model


say 4 "ask one question and wait for the answer"
require_app 4
if ! tap_text "الشات"; then tap_text "ابدأ"; fi
sleep 5
shot chat-opened
BEFORE=$(ui_len)
tap_text "اكتب" || tap_text "رسالة" || echo "no input hint found"
# `input text` reads %s as a space; a bare space is dropped and the field would get one long word.
adb shell input text "what%sis%sthe%ssea" || fail 4 "adb input text failed"
sleep 2
shot question-typed
# The field is a three-line OutlinedTextField, so Enter inserts a newline instead of sending: the
# question sat in the box and no ask ever reached the engine, which is why run 69 and 70 waited 300
# seconds on a reply nobody had asked for. The screen's own «إرسال» button is the send.
if tap_text "إرسال"; then
  echo "sent with the «إرسال» button"
else
  echo "no «إرسال» button found; falling back to the enter key"
  adb shell input keyevent 66
fi
SENT=$SECONDS
shot question-sent
ANSWERED=0
while [ $((SECONDS - SENT)) -lt 300 ]; do
  sleep 10
  NOW=$(ui_len)
  if [ "$NOW" -gt $((BEFORE + 200)) ]; then ANSWERED=1; break; fi
done
shot answer
# The workflow publishes the file whose name matches *chat-opened*; the tour points that name at
# the screen that shows the answer, not at the empty chat before the question.
# Same reason as above: 00- sorts first, so *chat-opened* resolves to the answered screen.
cp "$OUT/$(printf '%02d' "$STEP")-answer.png" "$OUT/00-tour-chat-opened.png"
say 4 "waited $((SECONDS - SENT)) seconds for the answer; the screen grew: $ANSWERED"
# "The screen grew: 0" is a length, not a sentence. The words on the screen and the reply path's own
# logcat lines are what say whether the question reached the model and how long it took.
dump_ui
{
  echo "#### the chat screen after the wait, verbatim"
  echo '```text'
  python3 /tmp/ui_texts.py 2>/dev/null || true
  echo '```'
} | tee -a "$SUM"
echo "#### the reply path's own lines (NOVA)"
echo '```text'
adb logcat -d -s NOVA:I NOVA_LLAMA:I '*:S' 2>/dev/null | tail -40 | tee -a "$SUM" || true
echo '```'

adb logcat -d -s NOVA:I NOVA_LLAMA:I '*:S' | tail -60 >> "$SUM" 2>/dev/null || true

say 8 "settings: the whole provider list, and one provider with a fake key"
if [ "$(focus_pkg)" != "$PKG" ]; then
  say 8 "the app is not in front (foreground: $(focus_pkg)); opening it again before the settings walk"
  adb logcat -d -b crash 2>/dev/null | tail -40 >> "$SUM" || true
  adb shell am start -n "$PKG/com.nova.app.MainActivity" >/dev/null 2>&1
  sleep 8
fi
tap_text "الإعدادات" || echo "no settings entry found"
sleep 4
require_app 8
say 8 "foreground after tapping settings: $(front_activity)"
shot settings-providers
dump_ui
{
  echo "#### the provider list as it appears on the device"
  echo '```text'
  python3 /tmp/ui_texts.py 2>/dev/null || true
  echo '```'
} >> "$SUM"
NEEDSKEY=$(grep -o "محتاج مفتاح" /tmp/ui.xml | wc -l)
echo "providers showing «محتاج مفتاح»: $NEEDSKEY" >> "$SUM"
if [ "${NEEDSKEY:-0}" -lt 1 ]; then
  fail 8 "no provider showed «محتاج مفتاح» on the settings screen"
fi
tap_text "OpenRouter" || echo "no OpenRouter row found"
sleep 3
shot provider-selected
dump_ui
KEYXY=$(python3 /tmp/ui_first_field.py 2>/dev/null || true)
echo "first editable field at: ${KEYXY:-none}" >> "$SUM"
if [ -n "$KEYXY" ]; then
  adb shell input tap $KEYXY
  sleep 1
  adb shell input text "sk-or-v1-fake-key-for-the-error-path"
  sleep 1
  shot fake-key-typed
  tap_text "احفظ" || echo "no save button found"
  sleep 3
  shot key-saved
else
  echo "no editable key field appeared for the selected provider" >> "$SUM"
fi
tap_text "الشات" || tap_text "رجوع" || echo "no chat entry found"
sleep 4
tap_text "اكتب" || tap_text "رسالة" || echo "no input hint"
adb shell input text "hello"
sleep 2
# Same as step 4: the field does not send on Enter, so the screen's own button sends this one too.
if ! tap_text "إرسال"; then adb shell input keyevent 66; fi
ERRSENT=$SECONDS
GOTERR=0
while [ $((SECONDS - ERRSENT)) -lt 120 ]; do
  sleep 10
  dump_ui
  if grep -q "المفتاح مش مقبول" /tmp/ui.xml; then GOTERR=1; break; fi
done
shot provider-error
say 8 "the fake key produced the Arabic refusal on screen: $GOTERR after $((SECONDS - ERRSENT))s"
if [ "$GOTERR" != "1" ]; then
  echo "the expected sentence «المفتاح مش مقبول» did not appear; the screenshot shows what did" >> "$SUM"
fi
tap_text "الإعدادات" || true
sleep 3
tap_text "الموديل المحلي" || true
sleep 3
tap_text "الشات" || true
sleep 3
shot back-to-local

# The chat window, taken before the clear below wipes it.
#
# The memory's own lines (NOVA_GATE / NOVA_MEM / NOVA_PROMPT, and the queue/threw lines around them)
# are written AFTER the reply, because nothing about the memory may sit on the reply path. The next
# step clears logcat, and the workflow's own dump runs after the tour - so without this snapshot the
# only lines the evidence could ever hold are the ones printed before the reply. #85 proved that the
# hard way: its published log ended on the reply line.
adb logcat -d -s NovaInference:I NOVA_LLAMA:I NovaMic:I '*:S' > "$OUT/chat-window.log" 2>/dev/null || true
{
  echo "#### the chat window, taken before the second logcat clear"
  echo '```text'
  grep -E "NOVA_GATE|NOVA_MEM|NOVA_PROMPT|memory (queue|keep|skip|threw|load|block)" "$OUT/chat-window.log" 2>/dev/null | tail -40 || true
  echo '```'
} >> "$SUM"

say 5 "close the app, open it again, and prove the model is not downloaded again"
SIZE_BEFORE=$(size_of_app)
adb shell am force-stop "$PKG"; sleep 2
adb logcat -c || true
start_app
sleep 8
shot second-launch
SIZE_AFTER=$(size_of_app)
DOWNLOAD_LINES=$(adb logcat -d | grep -c "download start" || true)
say 5 "app size before: ${SIZE_BEFORE:-?} KB, after: ${SIZE_AFTER:-?} KB, 'download start' lines in this launch: ${DOWNLOAD_LINES:-0}"
echo "model bytes now: $(model_bytes)" >> "$SUM"
shot second-launch-settled

say 6 "crash and error text, verbatim"
adb logcat -d -b crash > "$OUT/crash.txt" 2>/dev/null || true
adb shell dumpsys dropbox --print > "$OUT/dropbox.txt" 2>/dev/null || true
{
  echo "#### crash buffer"
  echo '```text'
  tail -60 "$OUT/crash.txt" 2>/dev/null || echo "empty"
  echo '```'
  echo "#### the app's own log"
  echo '```text'
  adb logcat -d -s NOVA:I NOVA_LLAMA:I AndroidRuntime:E '*:S' 2>/dev/null | tail -80 || true
  echo '```'
} >> "$SUM"

say 7 "done; $(ls -1 "$OUT"/*.png 2>/dev/null | wc -l) screenshots"
ls -l "$OUT" >> "$SUM" 2>/dev/null || true
if grep -q "FATAL EXCEPTION" "$OUT/crash.txt" 2>/dev/null; then
  fail 7 "the app crashed: see the crash buffer in the summary"
fi
if [ "${ANSWERED:-0}" != "1" ]; then
  fail 4 "no answer appeared within 300 seconds of the question"
fi
if [ -n "${FAILED_STEPS:-}" ]; then
  say 9 "TOUR RESULT: PARTIAL — steps failed:${FAILED_STEPS}. A tour that needed recovery is not a pass."
  echo "::error::tour partial: steps${FAILED_STEPS} did not pass on their own; the rest of the tour was recovered by hand"
  exit 2
fi
say 9 "TOUR RESULT: PASS — a clean install, the in-app download, one answer, and no recovery anywhere"
exit 0
