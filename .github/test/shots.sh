#!/bin/bash
# Opens the main screens on an emulator with test data and prints small screenshots into the log.
P=com.cinematic.os
shot(){ sleep "${2:-3}"; adb exec-out screencap -p > /tmp/s.png; convert /tmp/s.png -resize 900x -quality 60 /tmp/s.jpg; echo "SHOT $1 $(base64 -w0 /tmp/s.jpg)"; }
tap(){ adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb exec-out cat /sdcard/u.xml > /tmp/u.xml
  xy=$(python3 - "$1" <<'PY'
import re,sys
for n in re.findall(r'<node[^>]*>',open('/tmp/u.xml',errors='ignore').read()):
    if re.search(r'(text|content-desc)="%s"'%re.escape(sys.argv[1]),n):
        a=list(map(int,re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',n).groups())); print((a[0]+a[2])//2,(a[1]+a[3])//2); break
PY
); if [ -z "$xy" ]; then echo "MISSING $1"; else adb shell input tap $xy; fi; }
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell svc wifi disable; adb shell svc data disable
adb shell settings put system accelerometer_rotation 0; adb shell settings put system user_rotation 0
adb shell settings put secure immersive_mode_confirmations confirmed
adb logcat -c
adb shell am start -W -n $P/.MainActivity; sleep 6; adb shell am force-stop $P
adb shell run-as $P mkdir -p cache/feeds
for f in .github/test/feeds/*; do adb push "$f" /data/local/tmp/f >/dev/null; adb shell "run-as $P cp /data/local/tmp/f cache/feeds/$(basename $f)"; done
adb shell am start -W -n $P/.MainActivity
shot home 8
tap "Pilih aplikasi"; shot picker; adb shell input keyevent BACK
tap Filem; shot movies; tap Muzik; shot music
adb shell input swipe 600 1300 600 500 300; shot music2
tap Permainan; shot games; tap Aplikasi; shot apps
adb logcat -d | grep -E "FATAL|AndroidRuntime" | head -40
adb shell pidof $P && echo ALIVE || echo DEAD
