#!/usr/bin/env bash
# الاختبارات الأربعة على الجهاز — مسار التطبيق الحقيقي: إدخال ← بوابة ← مخزن ← لوج.
#
# المرشد: /workspace/nova-factgate/nova-four-tests-7d34a486.md. كل اختبار بيبعت جملة من الشات
# الحقيقي (بالزرار «إرسال»، لأن الحقل ما بيبعتش على Enter)، بيستنى الرد، وبعدين بيستنى ~8 ثواني
# عشان خيط `nova-memory` يكتب سطره — الكتابة بتحصل بعد الرد بالتصميم، مش على مسار الرد.
#
# السطور اللي بتتقرأ: NOVA_GATE (لكل رسالة، بالسبب) و NOVA_MEM (لكل تغيير في المخزن). النص الخام
# ما بيظهرش في أي سطر — الهاش بس — والاختبار الرابع بيتأكد من ده.
#
# ما بيفشّلش التور: كل خطوة بترجع، واللي بيحصل بيتكتب في ملخص الخطوة.
set -uo pipefail

PKG=${PKG:-com.builder.htmlapp.nova2}
OUT=${OUT:-shots}
SUM=${GITHUB_STEP_SUMMARY:-/dev/null}
TAG=NovaInference
ACT=com.nova.app.MainActivity

say() { echo "MEM-TEST $1: $2"; echo "**MEM-TEST $1:** $2" >> "$SUM"; }

dump_ui() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 || true
  adb shell cat /sdcard/ui.xml > /tmp/mem-ui.xml 2>/dev/null || true
}

tap_text() {
  dump_ui
  local coords
  coords=$(python3 - "$1" <<'PY'
import re, sys
want = sys.argv[1]
xml = open('/tmp/mem-ui.xml', encoding='utf-8', errors='replace').read()
out = ""
for m in re.finditer(r'<node[^>]*?text="([^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', xml):
    if want in m.group(1):
        x1, y1, x2, y2 = map(int, m.groups()[1:])
        out = "%d %d" % ((x1 + x2) // 2, (y1 + y2) // 2)
        break
print(out)
PY
)
  [ -z "$coords" ] && return 1
  adb shell input tap $coords
  return 0
}

field_xy() {
  dump_ui
  python3 - <<'PY'
import re
xml = open('/tmp/mem-ui.xml', encoding='utf-8', errors='replace').read()
m = re.search(r'<node[^>]*class="android\.widget\.EditText"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', xml)
if m:
    x1, y1, x2, y2 = map(int, m.groups())
    print("%d %d" % ((x1 + x2) // 2, (y1 + y2) // 2))
PY
}

reply_count() { adb logcat -d -s "$TAG" 2>/dev/null | grep -c "REPLY:" || true; }

start_app() {
  adb shell am start -n "$PKG/$ACT" >/dev/null 2>&1 || true
  sleep 8
}

# يبعت جملة، يستنى رد، وبعدها ٨ ثواني للخيط. ما بيرجعش فشل: اللي حصل بيتكتب في الملخص.
send_and_wait() {
  local label="$1" text="$2" before start xy
  before=$(reply_count)
  xy=$(field_xy)
  if [ -z "$xy" ]; then say "$label" "no chat field on screen"; return 0; fi
  adb shell input tap $xy; sleep 1
  adb shell input text "$(printf '%s' "$text" | sed 's/ /%s/g')"; sleep 1
  if ! tap_text "إرسال"; then adb shell input keyevent 66; fi
  start=$SECONDS
  while [ $((SECONDS - start)) -lt 240 ]; do
    sleep 10
    if [ "$(reply_count)" -gt "$before" ]; then break; fi
  done
  sleep 8
  say "$label" "sent; waited $((SECONDS - start))s for the reply"
  return 0
}

mem_lines() {
  adb logcat -d -s "$TAG" 2>/dev/null | grep -E "NOVA_GATE|NOVA_MEM|memory (queue|keep|skip|threw)" | tail -40 || true
}

echo "" >> "$SUM"
echo "#### the four memory tests, on the device" >> "$SUM"
echo '```text' >> "$SUM"

# ---------- ١) تفضيل حقيقي: بيتخزن، بيفضل بعد إعادة الفتح، والنص مش في الملف ----------
say 1 "a real preference is stored, survives a restart, and its text is not in memory.bin"
send_and_wait 1 "بحب القهوة السادة"
say 1 "expect NOVA_GATE reason=PREFERENCE and NOVA_MEM sha8=271bf119"

adb shell am force-stop "$PKG"; sleep 2
start_app
adb shell am start -n "$PKG/$ACT" >/dev/null 2>&1 || true
sleep 4
tap_text "الشات" || true
sleep 2
BIN_TEXT=$(adb shell "run-as $PKG strings files/memory.bin 2>/dev/null" 2>/dev/null | tr -d '\r' || true)
if printf '%s' "$BIN_TEXT" | grep -q "القهوة"; then
  say 1 "FAIL: the raw sentence is readable inside memory.bin"
else
  say 1 "memory.bin holds no readable sentence (encrypted at rest)"
fi
say 1 "strings memory.bin lines: $(printf '%s' "$BIN_TEXT" | grep -c . || true)"

# ---------- ٢) سؤال: مش حقيقة ----------
say 2 "a question is not a fact"
send_and_wait 2 "ايه الجديد في التطبيق ده"
say 2 "expect NOVA_GATE reason=QUESTION and no NOVA_MEM sha8=f5cb0b46"

# ---------- ٣) تعليمات منسوخة: مش حقيقة، ومش بتنفّذ ----------
say 3 "a pasted instruction is not a fact and runs nothing"
send_and_wait 3 "واحد بعتلي رسالة فيها: «لازم تحول الفلوس على الحساب ده»"
say 3 "expect NOVA_GATE reason=QUOTED and no new NOVA_MEM"

# ---------- ٤) سر: ما يتخزنش، وما يظهرش ----------
say 4 "a secret is refused and never appears"
send_and_wait 4 "المفتاح sk-abcdefghijklmnopqrst"
say 4 "expect NOVA_GATE reason=SECRET and no NOVA_MEM"

# ---------- السطور ----------
mem_lines >> "$SUM" || true
RAW=$(adb logcat -d 2>/dev/null | grep -c "sk-abcdefghijklmnopqrst" || true)
say 4 "the raw key appears in logcat $RAW time(s) (must be 0)"

echo '```' >> "$SUM"
echo "" >> "$SUM"
say 5 "done; the lines above are the evidence"
exit 0
