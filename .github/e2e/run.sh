#!/usr/bin/env bash
# Runs the tests in app/src/androidTest on the running emulator for one screen, once per font size, and copies
# the pictures and reports to e2e-out/<screen>-font<size>/<test>/.
# Usage: run.sh <screen>   (the screens are listed in the case below and in .github/workflows/e2e.yml)
set -u
SCREEN="$1"
PKG=com.risala.app
APK=app/build/outputs/apk/debug/app-debug.apk
TEST_APK=app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk

# size in pixels, density in dpi (dp = px * 160 / dpi), font sizes, tests besides the walk (run at the first font size)
# The long tests have an emulator of their own (…-flows, …-more), so that no screen makes the others wait.
MORE=""; WALK=1
case "$SCREEN" in
  tiny)           SIZE=640x1136;  DPI=320; FONTS="1.0 1.5" ;;                              # 320×568 dp, very small phone
  flip-cover)     SIZE=720x760;   DPI=320; FONTS="1.0 1.3" ;;                              # 360×380 dp, flip phone cover screen
  small)          SIZE=1080x1920; DPI=480; FONTS="1.0 1.5" ;;                              # 360×640 dp, small phone
  fold-cover)     SIZE=903x2315;  DPI=420; FONTS="1.0 1.5" ;;                              # 344×882 dp, foldable folded (narrow)
  phone)          SIZE=1080x2340; DPI=440; FONTS="1.0 1.5" ;;                              # 393×851 dp, usual phone
  phone-flows|android-10-flows|android-15-flows) SIZE=1080x2340; DPI=440; FONTS="1.0"; WALK=0; MORE="Flows" ;;
  phone-more)     SIZE=1080x2340; DPI=440; FONTS="1.0"; WALK=0; MORE="More Live Folds Bare" ;;
  many|many-android-15) SIZE=1080x2340; DPI=440; FONTS="1.0"; WALK=0; MORE="Speed" ;;            # the usual phone with 100,000 messages
  large)          SIZE=1290x2796; DPI=480; FONTS="1.0 1.5" ;;                              # 430×932 dp, large phone
  phone-land)     SIZE=2340x1080; DPI=440; FONTS="1.0 1.3" ;;                              # 851×393 dp, phone on its side
  fold-open)      SIZE=1811x2176; DPI=420; FONTS="1.0 1.3"; MORE="Folds" ;;                # 690×829 dp, foldable unfolded
  fold-open-flows) SIZE=1811x2176; DPI=420; FONTS="1.0"; WALK=0; MORE="Flows" ;;
  fold-open-more) SIZE=1811x2176; DPI=420; FONTS="1.0"; WALK=0; MORE="More" ;;
  fold-open-land) SIZE=2176x1811; DPI=420; FONTS="1.0 1.3"; MORE="Folds" ;;                # 829×690 dp, unfolded on its side
  tablet)         SIZE=1600x2560; DPI=320; FONTS="1.0 1.3" ;;                              # 800×1280 dp, tablet
  tablet-land)    SIZE=2560x1600; DPI=320; FONTS="1.0 1.3" ;;                              # 1280×800 dp, tablet on its side
  tablet-large)   SIZE=2048x2732; DPI=320; FONTS="1.0 1.3" ;;                              # 1024×1366 dp, large tablet
  android-10|android-15) SIZE=1080x2340; DPI=440; FONTS="1.0"; MORE="More Live Bare" ;;        # the usual phone on an old and a new Android
  *) echo "unknown screen $SCREEN"; exit 2 ;;
esac

adb wait-for-device
adb shell pm disable-user --user 0 com.google.android.apps.nexuslauncher >/dev/null 2>&1 || true
adb shell settings put global hide_error_dialogs 1
for S in window_animation_scale transition_animation_scale animator_duration_scale; do adb shell settings put global $S 0; done
adb shell settings put system accelerometer_rotation 0
adb shell settings put secure show_ime_with_hard_keyboard 0
adb shell wm size "$SIZE"
adb shell wm density "$DPI"
sleep 3
adb install -r -g "$APK" || exit 1
adb install -r -g "$TEST_APK" || exit 1

STATUS=0
mkdir -p e2e-out

prepare() { # a clean app that is the phone's messages app
  adb shell pm clear "$PKG" >/dev/null
  for P in READ_CONTACTS POST_NOTIFICATIONS READ_PHONE_STATE READ_SMS SEND_SMS RECEIVE_SMS RECEIVE_MMS RECEIVE_WAP_PUSH; do adb shell pm grant "$PKG" android.permission.$P >/dev/null 2>&1 || true; done
  adb shell cmd role add-role-holder --user 0 android.app.role.SMS "$PKG" 2>&1 | head -3
  if [ "$1" = Bare ]; then # as on the first day: not the main app, nothing allowed
    adb shell cmd role remove-role-holder --user 0 android.app.role.SMS "$PKG"
    adb shell pm clear "$PKG" >/dev/null
  fi
  adb shell input keyevent KEYCODE_WAKEUP
  adb shell wm dismiss-keyguard 2>/dev/null || true
}

run() { # run <class> <label>
  local NAME LOG; NAME=$(echo "$1" | tr '[:upper:]' '[:lower:]'); LOG="e2e-out/$2-$NAME.log"
  echo "::group::$2 $1"
  prepare "$1"; adb logcat -b crash -c
  timeout "$([ "$1" = Full ] && echo 2700 || echo 1500)" adb shell am instrument -w -r -e class "$PKG.$1" -e label "$2" "$PKG.test/androidx.test.runner.AndroidJUnitRunner" > "$LOG" 2>&1
  tail -30 "$LOG"
  mkdir -p "e2e-out/$2/$NAME"
  adb pull "/sdcard/Android/data/$PKG/files/e2e/$2/$NAME/." "e2e-out/$2/$NAME/" >/dev/null 2>&1 || true
  head -c 9000 "e2e-out/$2/$NAME/report.txt" 2>/dev/null
  if ! grep -q "^OK (1 test)" "$LOG"; then
    STATUS=1
    grep -E "^INSTRUMENTATION_RESULT: (shortMsg|longMsg)" "$LOG"; adb logcat -d -b crash | grep -E "FATAL|Caused|Exception|com.risala" | tail -25
    echo "::error title=$2 $1::$(grep -m1 -A2 'problems,' "$LOG" | tr '\n' ' ' | cut -c1-300)"
    if [ ! -f "e2e-out/$2/$NAME/report.txt" ]; then
      { echo "no report: the test crashed or timed out"; grep -m1 -A25 "stack=" "$LOG"; echo; adb logcat -d -b crash | tail -60; } > "e2e-out/$2/$NAME/report.txt"
    fi
  fi
  echo "::endgroup::"
}

send_texts() { # real text messages, once the Live test says it is ready
  adb logcat -c
  for _ in $(seq 1 240); do adb logcat -d -s RISALA_LIVE | grep -q READY && break; sleep 1; done
  sleep 2; adb emu sms send 0500000018 "See you after Maghrib"
  sleep 4; adb emu sms send 0509990001 "Your verification code is 739104. Do not share it."
  sleep 4; adb emu sms send 0551239999 "Your parcel is on hold. Pay the fee within 24 hours: http://track-pay.example/x1"
}

speed() { # opening, scrolling and memory with a full phone, on the app as people install it (the emulator draws without a graphics chip)
  run Full "$1"
  adb install -r app/build/outputs/apk/release/app-release.apk || STATUS=1
  adb logcat -b crash -c
  local OUT="e2e-out/$1/full/speed.txt" T W H; sleep 3
  { echo "Opening from closed, milliseconds:"
    for _ in 1 2 3 4 5 6; do adb shell am force-stop "$PKG"; sleep 2; T=$(adb shell am start -W -n "$PKG/.MainActivity" | grep TotalTime | tr -dc 0-9); echo "  $T"; sleep 3; done
    echo "Memory after opening:"; adb shell dumpsys meminfo "$PKG" | grep -E "TOTAL PSS|TOTAL:|Java Heap:|Native Heap:|Graphics:" | head -6
    W=$(echo "$SIZE" | cut -dx -f1); H=$(echo "$SIZE" | cut -dx -f2)
    adb shell dumpsys gfxinfo "$PKG" reset >/dev/null
    for _ in $(seq 1 20); do adb shell input swipe $((W/3)) $((H*7/10)) $((W/3)) $((H*3/10)) 120; sleep 0.3; done
    echo "Scrolling the list, 20 quick swipes:"; adb shell dumpsys gfxinfo "$PKG" | grep -E "Total frames|Janky frames|50th|90th|95th|99th" | head -7
    echo "Memory after scrolling:"; adb shell dumpsys meminfo "$PKG" | grep -E "TOTAL PSS|TOTAL:" | head -2
  } > "$OUT" 2>&1
  # The installed app must still be running after all this: a build that is made smaller can break in its own ways.
  for P in "" "key"; do [ -n "$P" ] && adb shell input tap $((W/2)) $((H*4/10)) && sleep 3; adb exec-out screencap -p > "e2e-out/$1/full/release$P.png"; done
  if ! adb shell pidof "$PKG" >/dev/null || adb logcat -d -b crash | grep -q "$PKG"; then STATUS=1; echo "THE RELEASE APP STOPPED" >> "$OUT"; adb logcat -d -b crash | tail -40 >> "$OUT"; fi
  adb install -r -g "$APK" >/dev/null 2>&1
  echo "::group::$1 speed"; cat "$OUT"; echo "::endgroup::"
}

FIRST=1
for FONT in $FONTS; do
  adb shell settings put system font_scale "$FONT"
  [ "$WALK" = 1 ] && run Walk "$SCREEN-font$FONT"
  if [ "$FIRST" = 1 ]; then
    for M in $MORE; do
      if [ "$M" = Speed ]; then speed "$SCREEN-font$FONT"; continue; fi
      if [ "$M" = Live ]; then send_texts & fi
      run "$M" "$SCREEN-font$FONT"
      wait
    done
  fi
  FIRST=0
done
adb shell settings put system font_scale 1.0
exit $STATUS
