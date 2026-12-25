#!/bin/bash
# Runs the phone tests, each class on a clean app (or only the class that is named), and brings their pictures home.
adb shell wm size 1080x2340; adb shell wm density 440; adb shell settings put global hide_error_dialogs 1; adb shell settings put secure show_ime_with_hard_keyboard 1
adb install -r app/build/outputs/apk/debug/app-x86_64-debug.apk && adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
mkdir -p out; bad=0
for c in ${1:-PhoneTest ReadingPhoneTest}; do
  adb shell pm clear com.imjeex.masar
  adb shell am instrument -w -r -e class com.imjeex.masar.$c com.imjeex.masar.test/androidx.test.runner.AndroidJUnitRunner > out/$c.txt 2>&1
  adb pull /sdcard/Android/data/com.imjeex.masar/files/shots out/ || true; grep -q "OK (" out/$c.txt || bad=1
done
adb logcat -d -s AndroidRuntime:E TestRunner:* > out/logcat.txt || true
exit $bad
