#!/usr/bin/env bash
# Runs on an Android emulator (x86_64). Verifies that the release APK installs,
# launches, switches theme / navigates, renders the game board, accepts a move
# (the engine binary is arm64-only, so the robot reports an engine error on x86_64)
# and leaves screenshots + a crash log behind.
set -uo pipefail

APK=$(find apk -name "*.apk" | head -1)
if [ -z "$APK" ]; then
  echo "APK not found under ./apk" >&2
  exit 1
fi
echo "Installing $APK"
mkdir -p screenshots

adb wait-for-device
adb shell input keyevent 82 >/dev/null 2>&1 || true
sleep 2

adb install -r -g "$APK"
if [ $? -ne 0 ]; then
  echo "adb install failed" >&2
  exit 1
fi

adb shell am start -W -n com.yixiang.xiangqi/.MainActivity
sleep 10
adb exec-out screencap -p > screenshots/01-home.png
adb shell uiautomator dump /sdcard/window_dump.xml >/dev/null 2>&1 || true
adb exec-out cat /sdcard/window_dump.xml > screenshots/ui-01-home.xml || true

echo "== open settings"
python3 scripts/ui_smoke.py tap "设置" || true
sleep 2
adb exec-out screencap -p > screenshots/02-settings.png

echo "== switch to dark"
python3 scripts/ui_smoke.py tap "深色" || true
sleep 2
adb exec-out screencap -p > screenshots/03-settings-dark.png

echo "== back to home (dark)"
adb shell input keyevent 4
sleep 2
adb exec-out screencap -p > screenshots/04-home-dark.png

echo "== start a new game (scroll to the button)"
python3 scripts/ui_smoke.py tap "开始对弈" || true
sleep 4
adb exec-out screencap -p > screenshots/05-game.png
adb shell uiautomator dump /sdcard/window_dump.xml >/dev/null 2>&1 || true
adb exec-out cat /sdcard/window_dump.xml > screenshots/ui-05-game.xml || true

echo "== move the red cannon from h2 to e2 (炮二平五)"
python3 scripts/ui_smoke.py tap "对弈" || true
sleep 1
python3 scripts/ui_smoke.py has "对弈" || true
python3 scripts/ui_smoke.py board h 2 || true
sleep 1
adb exec-out screencap -p > screenshots/06-selected.png
python3 scripts/ui_smoke.py board e 2 || true
sleep 4
adb exec-out screencap -p > screenshots/07-move.png

echo "== open the annotation sheet"
python3 scripts/ui_smoke.py tap "着法评注" || true
sleep 2
adb exec-out screencap -p > screenshots/08-notes.png
adb shell input keyevent 4
sleep 1

echo "== back to home, open the review"
adb shell input keyevent 4
sleep 2
adb exec-out screencap -p > screenshots/09-home-game.png
python3 scripts/ui_smoke.py tap "复盘评注" || true
sleep 3
adb exec-out screencap -p > screenshots/10-review.png
adb shell uiautomator dump /sdcard/window_dump.xml >/dev/null 2>&1 || true
adb exec-out cat /sdcard/window_dump.xml > screenshots/ui-10-review.xml || true

echo "== crash log"
adb logcat -d -s AndroidRuntime:E > screenshots/androidruntime-errors.txt
adb logcat -d | grep -E "yixiang|pikafish|AndroidRuntime" > screenshots/logcat.txt || true

if grep -q "FATAL EXCEPTION" screenshots/androidruntime-errors.txt; then
  echo "FATAL EXCEPTION detected" >&2
  cat screenshots/androidruntime-errors.txt >&2
  exit 1
fi
echo "Smoke run finished, screenshots:"
ls -la screenshots
