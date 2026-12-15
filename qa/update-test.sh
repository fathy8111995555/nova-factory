#!/usr/bin/env bash
# Update-install test body. Run inside the Android emulator runner.
# Env: QA_OLD, QA_NEW (absolute APK paths), QA_PKG (package id).
set -euo pipefail

PKG="${QA_PKG:-com.fathyoman.aiagent}"
OLD="${QA_OLD:?QA_OLD is not set}"
NEW="${QA_NEW:?QA_NEW is not set}"

echo "old apk: $OLD"
echo "new apk: $NEW"
ls -l "$OLD" "$NEW"
[ -s "$OLD" ] || { echo "::error::old APK is missing"; exit 1; }
[ -s "$NEW" ] || { echo "::error::new APK is missing"; exit 1; }

adb root || true
adb wait-for-device
adb shell 'while [ "$(getprop sys.boot_completed)" != "1" ]; do sleep 2; done'

echo "== install old build =="
adb install -r "$OLD"
adb shell pm path "$PKG"

echo "== open the app once so it creates its data dir =="
adb shell am start -W -n "$PKG/com.builder.htmlapp.MainActivity" || adb shell monkey -p "$PKG" -c android.intent.category.LAUNCHER 1
sleep 15
adb shell "ls -la /data/data/$PKG | head -20" || true

echo "== write a sentinel into the app's private data =="
adb shell "mkdir -p /data/data/$PKG/shared_prefs"
adb shell "printf '%s' '<map><string name=\"qa_sentinel\">keep-me-42</string></map>' > /data/data/$PKG/shared_prefs/qa_sentinel.xml"
adb shell "ls -d /data/data/$PKG/app_webview" || echo "note: no app_webview dir yet"
SENT_BEFORE=$(adb shell "cat /data/data/$PKG/shared_prefs/qa_sentinel.xml" | tr -d '\r')
echo "sentinel before: $SENT_BEFORE"
[ "$SENT_BEFORE" = '<map><string name="qa_sentinel">keep-me-42</string></map>' ] || { echo "::error::could not write the sentinel"; exit 1; }
VC_BEFORE=$(adb shell dumpsys package "$PKG" | sed -n 's/.*versionCode=\([0-9]*\).*/\1/p' | head -1)
echo "installed versionCode before: $VC_BEFORE"

echo "== update in place =="
set +e
OUT=$(adb install -r "$NEW" 2>&1)
RC=$?
set -e
echo "$OUT"
if [ $RC -ne 0 ]; then echo "::error::adb install -r exited $RC"; exit 1; fi
if echo "$OUT" | grep -qE 'INSTALL_FAILED|Failure'; then echo "::error::install -r failed"; exit 1; fi

echo "== did the data survive? =="
SENT_AFTER=$(adb shell "cat /data/data/$PKG/shared_prefs/qa_sentinel.xml" | tr -d '\r')
echo "sentinel after: $SENT_AFTER"
[ "$SENT_AFTER" = "$SENT_BEFORE" ] || { echo "::error::app data was wiped by the update"; exit 1; }
adb shell "ls -d /data/data/$PKG/app_webview" || { echo "::error::WebView storage (where the keys live) is gone after the update"; exit 1; }

VC_AFTER=$(adb shell dumpsys package "$PKG" | sed -n 's/.*versionCode=\([0-9]*\).*/\1/p' | head -1)
echo "installed versionCode after: $VC_AFTER"
[ "$VC_AFTER" != "$VC_BEFORE" ] || { echo "::error::versionCode did not change, the update did not install"; exit 1; }

echo "== still exactly one package =="
COUNT=$(adb shell pm list packages | grep -c "package:$PKG" || true)
echo "packages matching $PKG: $COUNT"
[ "$COUNT" = "1" ] || { echo "::error::expected exactly one $PKG, found $COUNT"; exit 1; }

echo "== the app still launches and does not crash =="
adb logcat -c
adb shell am start -W -n "$PKG/com.builder.htmlapp.MainActivity" || adb shell monkey -p "$PKG" -c android.intent.category.LAUNCHER 1
sleep 20
adb shell "pidof $PKG" || { echo "::error::app process is not running after the update"; exit 1; }
if adb logcat -d | grep -E "FATAL EXCEPTION|ANR in $PKG"; then echo "::error::app crashed after the update"; exit 1; fi
adb logcat -d | tail -30

echo "UPDATE TEST PASSED"
