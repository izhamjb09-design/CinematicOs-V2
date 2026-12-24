#!/bin/bash
# Opens the main screens on an emulator with test data and prints small screenshots into the log.
P=com.cinematic.os
shot(){ sleep "${2:-3}"; adb exec-out screencap -p > /tmp/s.png; convert /tmp/s.png -resize 900x -quality 60 /tmp/s.jpg; echo "SHOT a${API}_$1 $(base64 -w0 /tmp/s.jpg)"; }
tap(){ adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb exec-out cat /sdcard/u.xml > /tmp/u.xml
  xy=$(python3 - "$1" <<'PY'
import re,sys
for n in re.findall(r'<node[^>]*>',open('/tmp/u.xml',errors='ignore').read()):
    if re.search(r'(text|content-desc)="%s"'%re.escape(sys.argv[1]),n):
        a=list(map(int,re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',n).groups())); print((a[0]+a[2])//2,(a[1]+a[3])//2); break
PY
); if [ -z "$xy" ]; then echo "MISSING $1"; else adb shell input tap $xy; fi; }
logs(){ adb logcat -d -s AndroidRuntime:E DEBUG:F chromium:E libc:F | tail -60 | cut -c1-300; adb logcat -d | grep -E "START u0|has died|crash" | tail -15 | cut -c1-300; }
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell svc wifi disable; adb shell svc data disable
adb shell settings put system accelerometer_rotation 0; adb shell settings put system user_rotation 0
adb shell settings put secure immersive_mode_confirmations confirmed
adb logcat -c
adb shell cmd notification allow_listener $P/$P.MediaListener
adb shell "cmd notification post -S bigtext -t 'Mesej ujian' t1 'Ini notifikasi ujian'"
adb shell am start -W -n $P/.MainActivity; sleep 6; adb shell am force-stop $P
adb shell run-as $P mkdir -p cache/feeds
for f in .github/test/feeds/*; do adb push "$f" /data/local/tmp/f >/dev/null; adb shell "run-as $P cp /data/local/tmp/f cache/feeds/$(basename $f)"; done
adb shell am start -W -n $P/.MainActivity
if [ "$QUICK" = true ]; then sleep 8; tap Aplikasi; shot cards; tap Muzik; shot music; logs; adb shell pidof $P && echo ALIVE || echo DEAD; exit 0; fi
shot home 8
adb shell wm size; adb shell input swipe 300 5 300 900 300; shot notif; adb shell input keyevent BACK; sleep 1
adb shell input swipe 2200 5 2200 900 300; shot control; adb shell input keyevent BACK; sleep 1
tap "Tambah ke dok"; sleep 2; for a in Camera Clock Contacts Email Files Gallery Phone; do tap $a; done; shot dock_picker; tap Selesai; shot dock
tap "Pilih aplikasi"; shot picker; adb shell input keyevent BACK
tap Filem; shot movies; tap Muzik; shot music
adb shell input swipe 600 1300 600 500 300; shot music2
tap Permainan; shot games; tap Aplikasi; shot apps
# Same screens with the real internet
for a in .github/test/stub/build/outputs/apk/*/debug/*.apk; do adb install -r "$a"; done
adb shell am force-stop $P; adb shell run-as $P rm -rf cache/feeds
adb shell svc wifi enable; adb shell svc data enable; sleep 15
adb shell am start -W -n $P/.MainActivity; shot live_home 25
tap Aplikasi; shot cards; tap Tetapan; sleep 2; tap Ikon; shot icon_settings; tap Bulat; tap Besar; shot icon_round; tap Tutup; shot cards_round
tap Filem; shot live_movies 20; tap iQIYI; shot site_iqiyi 30; logs; adb shell am start -W -n $P/.MainActivity; sleep 3; tap Filem; sleep 3; tap Viu; shot site_viu 30; logs
adb shell am start -W -n $P/.MainActivity; sleep 3
tap Muzik; shot live_music 15; adb shell input swipe 1200 1500 1200 500 300; shot live_music2 10; tap Permainan; shot live_games 20
logs
adb shell pidof $P && echo ALIVE || echo DEAD
