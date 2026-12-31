#!/bin/bash
# Opens the main screens on an emulator with test data and prints small screenshots into the log.
P=com.cinematic.os
shot(){ sleep "${2:-3}"; adb shell input keyevent 59; [ -n "$FOCUS" ] && echo "WAKE $1 $(adb shell dumpsys power | grep -m1 mWakefulness=)"; adb exec-out screencap -p > /tmp/s.png; convert /tmp/s.png -resize 900x -quality 60 /tmp/s.jpg; echo "SHOT a${API}_$1 $(base64 -w0 /tmp/s.jpg)"; }
tap(){ adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb exec-out cat /sdcard/u.xml > /tmp/u.xml
  xy=$(python3 - "$1" "${2:-0}" <<'PY'
import re,sys
H=[]
for n in re.findall(r'<node[^>]*>',open('/tmp/u.xml',errors='ignore').read()):
    if re.search(r'(text|content-desc)="%s"'%re.escape(sys.argv[1]),n):
        a=list(map(int,re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',n).groups())); H.append(((a[0]+a[2])//2,(a[1]+a[3])//2))
k=int(sys.argv[2])
if len(H)>k: print(*H[k])
PY
); if [ -z "$xy" ]; then echo "MISSING $1"; else adb shell input tap $xy; fi; }
logs(){ adb logcat -b crash -d | grep -A6 "Process: $P" | sed "s/^/CRASH /" | cut -c1-300 | head -30; adb logcat -d -s AndroidRuntime:E DEBUG:F chromium:E libc:F | tail -60 | cut -c1-300; adb logcat -d | grep -E "START u0|has died|crash" | tail -15 | cut -c1-300; }
# On some starts this emulator gives apps only 16 MB for their data, which no tablet does. Android is started again with an ordinary limit
adb root >/dev/null; sleep 4; adb wait-for-device; adb shell setprop dalvik.vm.heapgrowthlimit 192m; adb shell setprop dalvik.vm.heapsize 512m; adb shell setprop sys.boot_completed 0; adb shell stop; sleep 3; adb shell start
for z in $(seq 1 60); do [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ] && break; sleep 3; done; sleep 12; adb unroot >/dev/null; sleep 4; adb wait-for-device; adb shell input keyevent 82; adb shell wm dismiss-keyguard; echo "LQ note Android started again after $z rounds"
adb install -r app/build/outputs/apk/release/app-release.apk
adb shell svc wifi disable; adb shell svc data disable
adb shell settings put system accelerometer_rotation 0; adb shell settings put system user_rotation 0
adb shell settings put secure immersive_mode_confirmations confirmed
adb shell settings put global hide_error_dialogs 1; adb shell svc power stayon true; adb shell settings put system screen_off_timeout 1800000
adb logcat -c
adb shell cmd notification allow_listener $P/$P.MediaListener
adb shell "cmd notification post -S bigtext -t 'Mesej ujian' t1 'Ini notifikasi ujian'"
adb shell am start -W -n $P/.MainActivity; sleep 6; adb shell am force-stop $P
adb shell run-as $P mkdir -p cache/feeds
for f in .github/test/feeds/*; do adb push "$f" /data/local/tmp/f >/dev/null; adb shell "run-as $P cp /data/local/tmp/f cache/feeds/$(basename $f)"; done
adb shell am start -W -n $P/.MainActivity
hold(){ adb shell input swipe $1 $2 $1 $2 900; }
if [ "$QUICK" = true ]; then
for a in .github/test/stub/build/outputs/apk/*/debug/*.apk; do adb install -r "$a" >/dev/null; done
adb shell appops set $P WRITE_SETTINGS allow; adb shell svc wifi enable; adb shell svc data enable; sleep 12
adb shell am force-stop $P; adb shell run-as $P rm -rf cache/feeds; adb shell am start -W -n $P/.MainActivity; shot home 14
if [ "$FOCUS" = sites ]; then
tap Muzik; shot ytm 25; adb shell input swipe 1900 1300 1900 700 300; shot ytm2 6; adb shell input tap 1500 700; sleep 6; echo "SONG $(adb shell dumpsys activity activities | grep -m1 -iE 'ResumedActivity')"; adb logcat -d | grep -E "START u0" | tail -4 | cut -c1-260
adb shell am start -W -n $P/.MainActivity; sleep 3; tap Filem; sleep 3; tap iQIYI; shot iqiyi 25; tap Viu; shot viu 25; logs; adb shell pidof $P && echo ALIVE || echo DEAD; exit 0; fi
# A silent key press counts as a touch, so the screensaver stays away
try(){ for t in 1 2 3 4 5; do adb shell input keyevent 59; r=$(tap "$1" "${2:-0}"); [ -z "$r" ] && return; sleep 2; done; echo "$r"; }
if [ "$FOCUS" = stream ]; then
shot s_home 3; try Filem; shot s_viu 16; shot s_viu2 14; try iQIYI 1; shot s_iq 14; try "Buka iQIYI"; sleep 3; echo "TUBE0 $(adb shell dumpsys activity activities | grep -m1 -E 'topResumedActivity|mResumedActivity' | cut -c1-200)"; adb shell am start -n $P/.MainActivity >/dev/null; sleep 4; try YouTube 1; shot s_yt 16; try "Buka suara"; shot s_sound 3; try "Trailer seterusnya"; shot s_next 14; try "Trailer sebelumnya"; shot s_prev 6
try "Butiran lanjut"; shot s_info 3; adb shell input keyevent BACK; sleep 1; try "Tonton sekarang"; shot s_pick 3; try TubeUji; sleep 4
echo "TUBE1 $(adb shell dumpsys activity activities | grep -m3 -E 'youtube|topResumedActivity|mResumedActivity' | tr '\n' ' ' | cut -c1-500)"; adb shell am start -n $P/.MainActivity >/dev/null; sleep 4; shot s_tube 2; try "Tonton sekarang"; sleep 4
echo "TUBE2 $(adb shell dumpsys activity activities | grep -m3 -E 'youtube|topResumedActivity|mResumedActivity' | tr '\n' ' ' | cut -c1-500)"; adb shell am start -n $P/.MainActivity >/dev/null; sleep 3
adb shell input swipe 1200 1500 1200 700 900; shot s_low1 8; adb shell input swipe 1200 1500 1200 800 900; shot s_low2 6; try "Drama Korea"; shot s_kor 8; try Anime; shot s_anime 6
adb shell cmd uimode night yes >/dev/null; try Tetapan; sleep 2; try "Trailer filem"; shot s_set 2; adb shell input keyevent BACK; adb shell input keyevent BACK; sleep 1
adb shell settings put system user_rotation 1; shot s_port 10; adb shell settings put system user_rotation 0; sleep 4
adb shell svc wifi disable; adb shell svc data disable; adb shell am force-stop $P; adb shell am start -W -n $P/.MainActivity >/dev/null; sleep 5; try Filem; shot s_off 12; adb shell svc wifi enable; adb shell svc data enable
adb shell dumpsys package com.google.android.webview | grep -m1 versionName; adb logcat -d -s CineTrailer:I | cut -c1-260 | head -60
logs; adb shell pidof $P && echo ALIVE || echo DEAD; exit 0; fi
case "$FOCUS" in liquid*|v6*|v7*|v8*|v9*) LQ=1;; *) LQ=;; esac
# "liquid": Control Center and notification panel against the tablet's real state. "liquidset": settings, restart, portrait, older pages
if [ -n "$LQ" ]; then
G=com.gbox.android; O=.github/test/stub/build/outputs/apk
back(){ adb shell am start -n $P/.MainActivity >/dev/null; sleep 3; }
box(){ adb shell am start -f 0x10008000 -n $1/test.Box --es $2 $3 >/dev/null; sleep 5; }
look(){ for t in 1 2 3 4 5; do adb shell rm -f /sdcard/u.xml; adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb exec-out cat /sdcard/u.xml > /tmp/u.xml 2>/dev/null; grep -q "<node" /tmp/u.xml && return; sleep 1; done; echo "LQ dump failed"; }
say(){ [ "$1" = 0 ] && echo "LQ PASS $2" || echo "LQ FAIL $2"; }
has(){ grep -qE "$2" /tmp/u.xml; say $? "$1"; }
hasnt(){ grep -qE "$2" /tmp/u.xml; [ $? = 1 ]; say $? "$1"; }
is(){ [ "$2" = "$3" ]; say $? "$1 (got '$2', wanted '$3')"; }
near(){ python3 -c "import sys; sys.exit(0 if abs(float('$2' or -99)-float('$3'))<=float('$4') else 1)" 2>/dev/null; say $? "$1 (got '$2', wanted about '$3')"; }
# Middle of the nth thing whose text or description matches; with "box" its four edges
pos(){ python3 - "$1" "${2:-0}" "$3" <<'PY'
import re,sys,html
H=[]
for n in re.findall(r'<node[^>]*>',open('/tmp/u.xml',errors='ignore').read()):
    t=[html.unescape(x) for x in re.findall(r' (?:text|content-desc)="([^"]*)"',n)]
    if any(x and re.fullmatch(sys.argv[1],x,re.S) for x in t):
        a=list(map(int,re.search(r'bounds="\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]"',n).groups())); 
        # What lies outside the visible part has no size
        if a[2]>a[0] and a[3]>a[1]: H.append(a if sys.argv[3] else [(a[0]+a[2])//2,(a[1]+a[3])//2])
k=int(sys.argv[2])
if len(H)>k: print(*H[k])
PY
}
press(){ look; local xy=$(pos "$1" "${2:-0}"); [ -z "$xy" ] && { echo "LQ MISSING $1"; return 1; }; adb shell input tap $xy; sleep "${3:-2}"; }
down(){ adb shell input swipe $1 30 $1 450 300; sleep 3; }
tab(){ press "$1" 0 2; }
# A film of the screen for some seconds while nothing is touched
rec(){ adb shell "screenrecord --size 640x400 --bit-rate 1200000 --time-limit $2 /sdcard/$1.mp4"; sleep 1; adb exec-out cat /sdcard/$1.mp4 > /tmp/v.mp4; base64 -w 60000 /tmp/v.mp4 | nl -ba | while read n d; do echo "VID a${API}_$1 $n $d"; done; echo "LQ note film $1 $(stat -c %s /tmp/v.mp4) bytes"; }
# What the launcher costs during some seconds: processor time in hundredths of a second, pictures drawn, memory
cost(){ local id=$(adb shell pidof $P | tr -d '\r'); adb shell dumpsys gfxinfo $P reset >/dev/null; adb logcat -c; local a=$(adb shell cat /proc/$id/stat | awk '{print $14+$15}'); sleep $2; local b=$(adb shell cat /proc/$id/stat | awk '{print $14+$15}')
  local g=$(adb shell dumpsys gfxinfo $P | tr -d '\r' | grep -m2 -E "Total frames|Janky frames" | sed 's/.*: //' | tr '\n' ' '); echo "LQ COST $1 ${2}s cpu=$((b-a)) frames=$g pss=$(adb shell dumpsys meminfo $P | grep -m1 -E 'TOTAL' | awk '{print $2}')kB collections=$(adb logcat -d | grep -cE "GC freed.*[KM]B")"; }
# A short film of the screen while posters are slid: two steps on, a half slide let go, one step back
film(){ adb shell "screenrecord --size 640x400 --bit-rate 1500000 --time-limit 12 /sdcard/$1.mp4" & sleep 2; adb shell input swipe 1000 300 650 305 250; sleep 2; adb shell input swipe 1000 300 650 305 250; sleep 2; adb shell input swipe 900 300 840 302 300; sleep 1; adb shell input swipe 700 300 1100 305 250; wait $!; sleep 1; adb exec-out cat /sdcard/$1.mp4 > /tmp/v.mp4; base64 -w 60000 /tmp/v.mp4 | nl -ba | while read n d; do echo "VID a${API}_$1 $n $d"; done; echo "LQ note film $1 $(stat -c %s /tmp/v.mp4) bytes"; }
# A row of the settings page on the right: scrolls until it is there, then presses it. "no" only looks for it
seek(){ for z in 1 2 3 4 5 6 7 8 9; do look; xy=$(pos "$1"); if [ -n "$xy" ] && [ "${xy#* }" -lt 700 ]; then sleep 1; look; [ "$(pos "$1")" = "$xy" ] || continue; [ "$2" = no ] || { adb shell input tap $xy; sleep 2; }; return; fi; adb shell input swipe 1180 620 1180 300 450; sleep 2; done; echo "LQ MISSING $1"; }
# A category in the list on the left
side(){ adb shell input swipe 200 250 200 720 200; sleep 1; for z in 1 2 3 4 5; do look; xy=$(python3 - "$1" <<'PP'
import re,sys,html
for n in re.findall(r'<node[^>]*>',open('/tmp/u.xml',errors='ignore').read()):
    if any(html.unescape(x)==sys.argv[1] for x in re.findall(r' text="([^"]*)"',n)):
        a=list(map(int,re.search(r'bounds="\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]"',n).groups()))
        if a[0]<330 and a[3]>a[1]: print((a[0]+a[2])//2,(a[1]+a[3])//2); break
PP
); if [ -n "$xy" ] && [ "${xy#* }" -lt 700 ]; then sleep 1; adb shell input tap $xy; sleep 2; return; fi; adb shell input swipe 200 620 200 350 450; sleep 3; done; echo "LQ MISSING $1"; }
cc(){ back; look; grep -q 'Semua kelantangan' /tmp/u.xml || { down 1100; look; }; }
shut(){ for z in 1 2 3 4; do look; grep -qE "Semua kelantangan|Tetapan notifikasi|Cari tetapan|Ubah suai Control|Sedang dimainkan|Lagi sambungan" /tmp/u.xml || return; adb shell input keyevent BACK; sleep 1; done; }
top(){ sleep 3; adb shell dumpsys activity activities | grep -m1 -E 'topResumedActivity|mResumedActivity' | grep -oE '[a-z.A-Z0-9]+/[$a-z.A-Z0-9_]+'; }
get(){ adb shell settings get $1 $2 | tr -d '\r'; }
vol(){ adb shell dumpsys audio | tr -d '\r' | python3 -c "
import sys,re
t=sys.stdin.read(); n={'3':'STREAM_MUSIC','4':'STREAM_ALARM','5':'STREAM_NOTIFICATION','2':'STREAM_RING'}['$1']
m=re.search(r'- '+n+r':(.*?)(?:\n- STREAM|\Z)',t,re.S); b=m.group(1) if m else ''
c=re.search(r'streamVolume:(\d+)',b) or re.search(r'\(speaker\): (\d+)',b) or re.search(r'\(default\): (\d+)',b); print(c.group(1) if c else '')"; }
# Presses a slider at a part of its width
at(){ look; local b=($(pos "$1( [0-9]+%)?" 0 box)); [ -z "${b[3]}" ] && { echo "LQ MISSING $1"; return; }; adb shell input tap $(( b[0] + (b[2]-b[0])*$2/100 )) $(( (b[1]+b[3])/2 )); sleep 2; }
adb shell cmd package set-home-activity $P/.MainActivity; adb shell cmd notification allow_listener $P/$P.MediaListener; adb shell cmd notification allow_dnd $P >/dev/null 2>&1
adb install -r $O/gbox/debug/*.apk >/dev/null; adb shell am force-stop $P; adb shell wm size 1280x800; adb shell wm density 160; sleep 3; back; sleep 4; tab Aplikasi; look; echo "LQ note $(adb shell wm size | tr "\n" " ") tab $(grep -c "Segar semula" /tmp/u.xml)"
if [ "$FOCUS" = liquid ]; then
echo "LQ 1 open and close"; look; hasnt "closed at first" "Semua kelantangan"; down 1100; look; has "right swipe opens the Control Center" "Semua kelantangan"; hasnt "right swipe opens no notifications" "Tetapan notifikasi"; shot lq_cc 1
adb shell input keyevent BACK; sleep 2; look; hasnt "back closes it" "Semua kelantangan"
down 1100; look; has "opens again" "Semua kelantangan"; adb shell input tap 250 500; sleep 2; look; hasnt "a press beside it closes it" "Semua kelantangan"
for n in 1 2 3 4 5; do down 1100; look; grep -q "Semua kelantangan" /tmp/u.xml; say $? "right swipe, try $n"; shut; done
for T in Utama Filem Muzik Permainan; do tab $T; sleep 3; down 1100; look; has "right swipe on $T" "Semua kelantangan"; shut; down 200; look; has "left swipe on $T" "Tetapan notifikasi"; shut; done; tab Aplikasi
echo "LQ 3 gestures that must not open anything"; for g in "200 350 200 550 250" "1100 30 1100 50 200" "200 30 750 75 300" "950 350 350 360 250"; do adb shell input swipe $g; sleep 2; look; hasnt "swipe $g" "Semua kelantangan|Tetapan notifikasi"; done; back; tab Aplikasi
echo "LQ 4 tiles show the real state"
adb shell svc wifi disable; sleep 4; cc; has "Wi-Fi off" "Wi-Fi, Mati"; adb shell svc wifi enable; sleep 6; look; has "Wi-Fi on, seen while open" "Wi-Fi, Hidup"; echo "LQ note bluetooth_on=$(get global bluetooth_on) $(grep -oE 'Bluetooth, [A-Za-z ]+' /tmp/u.xml | head -1)"
A=$(get system accelerometer_rotation); press "Auto putar.*"; is "auto-rotate changed in Android" "$(get system accelerometer_rotation)" $((1-A)); look; has "auto-rotate tile follows" "Auto putar, Hidup"; press "Auto putar.*"; is "a second press switches it off" "$(get system accelerometer_rotation)" 0; adb shell settings put system accelerometer_rotation 1; sleep 3; look; has "seen when switched on outside" "Auto putar, Hidup"; adb shell settings put system accelerometer_rotation 0; adb shell settings put system user_rotation 0; sleep 3; look; has "auto-rotate tile follows a change from outside" "Auto putar, Mati"
Z=$(get global zen_mode); press "Jangan Ganggu.*"; Y=$(get global zen_mode); [ "$Y" != "$Z" ]; say $? "Do Not Disturb changed in Android ($Z to $Y)"; look; has "Do Not Disturb tile follows" "Jangan Ganggu, Hidup"; press "Jangan Ganggu.*"; is "Do Not Disturb off again" "$(get global zen_mode)" 0
adb shell cmd battery unplug >/dev/null; adb shell settings put global low_power 1; sleep 3; look; has "battery saver tile follows" "Penjimat bateri, Hidup"; shot lq_saver 0; adb shell settings put global low_power 0; sleep 3; look; echo "LQ note after saver off: panel $(grep -c "Semua kelantangan" /tmp/u.xml) $(top)"; adb shell cmd battery reset; sleep 3; look; echo "LQ note after charger: panel $(grep -c "Semua kelantangan" /tmp/u.xml) $(top)"; shot lq_after 0; cc
adb shell settings put secure location_mode 0; sleep 3; look; echo "LQ note after location: panel $(grep -c "Semua kelantangan" /tmp/u.xml) $(top)"; shot lq_loc 0; has "location off" "Lokasi, Mati"; adb shell settings put secure location_mode 3; sleep 3; look; has "location on" "Lokasi, Hidup"
echo "LQ note $(grep -oE '(Lampu suluh|Tangkap skrin|Hotspot|Rakam skrin|Mod pesawat|Siaran skrin)[^"]*' /tmp/u.xml | sort -u | tr '\n' '|')"
if grep -q "Lampu suluh, Mati" /tmp/u.xml; then press "Lampu suluh.*"; look; has "flashlight on" "Lampu suluh, Hidup"; press "Lampu suluh.*"; else has "no flashlight is said" "Lampu suluh, Tiada pada tablet ini"; fi
press "Mod pesawat.*"; echo "LQ airplane opens $(top)"; cc; press "Lokasi.*"; echo "LQ location opens $(top)"; cc; press "Hotspot.*"; echo "LQ hotspot opens $(top)"; cc; press "Penjimat bateri.*"; echo "LQ battery saver opens $(top)"; cc; press "Wi-Fi, .*"; echo "LQ wifi opens $(top)"; shot lq_wifi 0; adb shell input keyevent BACK; sleep 1
cc; b=($(pos "Lokasi.*")); hold ${b[0]} ${b[1]}; echo "LQ holding location opens $(top)"; cc; b=($(pos "Auto putar.*")); hold ${b[0]} ${b[1]}; sleep 2; look; has "holding auto-rotate opens its settings page" "Skrin tablet"; shot lq_hold 0; shut
cc; press "Tangkap skrin.*" 0 5; echo "LQ screenshots saved: $(adb shell ls /sdcard/Pictures/CinematicOS/ 2>/dev/null | grep -c png)"
cc; press "Rakam skrin.*"; echo "LQ recording asks $(top)"; shot lq_rec 0; adb shell input keyevent BACK; sleep 1
echo "LQ 5 brightness"; cc; adb shell settings put system screen_brightness_mode 0; at Kecerahan 80; near "brightness 80%" "$(get system screen_brightness)" 204 26; at Kecerahan 30; near "brightness 30%" "$(get system screen_brightness)" 76 26; look; b=($(pos "Kecerahan [0-9]+%")); adb shell input swipe ${b[0]} ${b[1]} $((b[0]+90)) ${b[1]} 700; sleep 1; B=$(get system screen_brightness); [ "$B" -gt 90 ]; say $? "brightness follows a drag ($B)"
adb shell settings put system screen_brightness 200; sleep 2; look; has "slider follows a change from outside" "Kecerahan 7[6-9]%"
press "Kecerahan automatik.*"; is "automatic brightness on" "$(get system screen_brightness_mode)" 1; look; has "key shows it" "Kecerahan automatik Hidup"; press "Kecerahan automatik.*"; is "automatic brightness off" "$(get system screen_brightness_mode)" 0; at Kecerahan 60
adb shell appops set $P WRITE_SETTINGS deny; sleep 3; look; has "without permission it says so" "Hanya kecerahan launcher"; has "auto-rotate says so too" "Auto putar, Perlu izin"; B=$(get system screen_brightness); at Kecerahan 20; is "Android's brightness untouched" "$(get system screen_brightness)" "$B"; shot lq_noperm 0; adb shell appops set $P WRITE_SETTINGS allow; shut
echo "LQ 6 volume"; cc; at Kelantangan 90; V1=$(vol 3); at Kelantangan 20; V2=$(vol 3); echo "LQ note media volume 90%=$V1 20%=$V2"; [ "${V1:-0}" -gt "${V2:-99}" ]; say $? "media volume follows the slider"
press "Semua kelantangan"; shot lq_vol 1; for s in "Media 3" "Penggera 4" "Notifikasi 5" "Nada dering 2"; do n="${s% *}"; k="${s##* }"; at "$n [0-9]+%" 85; a=$(vol $k); at "$n [0-9]+%" 25; b=$(vol $k); echo "LQ note $n high=$a low=$b"; [ "${a:-0}" -gt "${b:-99}" ]; say $? "$n volume follows its slider"; done; shut
elif [ "$FOCUS" = liquidshade ]; then
echo "LQ 7 media"; cc; has "nothing playing is said" "Tiada lagu"; shut; box $G pin music; press Tambah; back; tab Aplikasi; press "YouTube Music" 0 4; back; tab Aplikasi
cc; has "song of the app" "Silent Night"; has "artist" "Bing Crosby"; shot lq_media 0; press "Jeda" 0 3; look; has "paused is shown" 'content-desc="Main"'; adb shell dumpsys media_session | grep -A14 "$G" | grep -m1 -oE "state=PlaybackState \{state=[0-9]" | sed "s/^/LQ after pause /"; press "Main" 0 3; adb shell dumpsys media_session | grep -A14 "$G" | grep -m1 -oE "state=PlaybackState \{state=[0-9]" | sed 's/^/LQ after play /'; shot lq_playing 1; press "Seterusnya" 0 4; look; echo "LQ note after next: $(grep -oE '(Giliran|Artis)[^"]*' /tmp/u.xml | head -2 | tr '\n' ' ')"; hasnt "next changes the song" 'text="Silent Night"'
b=($(pos "Seterusnya")); adb shell input tap $((b[0]-90)) $((b[1]-120)); sleep 2; look; has "media page" "Sedang dimainkan"; shot lq_mediapage 0; shut; shut
down 200; look; has "song in the notification panel" "Seterusnya"; shot lq_shademedia 0; shut
echo "LQ 8 notifications"; adb shell am force-stop $G; sleep 2; back; tab Aplikasi; for n in "Kawan A:t2:Mesej kedua" "Kawan B:t3:Mesej ketiga"; do IFS=: read a k m <<< "$n"; adb shell "cmd notification post -S bigtext -t '$a' $k '$m'" >/dev/null </dev/null; done; sleep 1
down 200; look; has "left swipe opens notifications" "Tetapan notifikasi"; hasnt "left swipe opens no Control Center" "Semua kelantangan"; has "clock and battery" "[0-9]+%"; has "group of one app" "[0-9]+ mesej"; shot lq_shade 0; press "[0-9]+ mesej"; look; has "unfolded" "Mesej ujian"; has "second" "Kawan A"; has "third" "Kawan B"; shot lq_open 0
press "Buka kandungan"; shot lq_expand 0; look; b=($(pos "Kawan B" 0 box)); echo "LQ note swipe away at ${b[*]}"; adb shell input swipe $(( b[0]+30 )) $(( (b[1]+b[3])/2 )) $(( b[0]+430 )) $(( (b[1]+b[3])/2 )) 250; sleep 2; look; hasnt "swiped away" 'text="Kawan B"'; is "gone in Android too" "$(adb shell dumpsys notification --noredact | grep -c 'android.title=String (Kawan B)')" 0
press "Padam semua"; look; is "cleared in Android" "$(adb shell dumpsys notification --noredact | grep -c 'android.title=String (Kawan A)')" 0; press Sejarah; look; has "history has them" "Kawan A"; shot lq_past 0; press Kembali
adb shell "cmd notification post -S bigtext -t 'Tiba-tiba' t9 'Datang semasa panel terbuka'" >/dev/null; sleep 2; look; has "a new one arrives while it is open" "Tiba-tiba"; b=($(pos "Tiba-tiba")); hold ${b[0]} ${b[1]}; sleep 1; look; has "menu of a message" "Sorok app ini dari panel"; press "Sorok app ini dari panel"; look; hasnt "app hidden from the panel" "Tiba-tiba"; shot lq_muted 0
press "Pusat Kawalan"; look; has "from there to the Control Center" "Semua kelantangan"; shut; shut
adb shell cmd notification disallow_listener $P/$P.MediaListener; sleep 2; down 200; look; has "without access it asks" "Notifikasi perlukan izin anda"; shot lq_noaccess 0; shut; adb shell cmd notification allow_listener $P/$P.MediaListener
elif [ "$FOCUS" = liquidset ]; then
CATS="Rangkaian dan internet|Peranti bersambung|Aplikasi|Notifikasi|Bateri|Storan|Paparan|Bunyi dan getaran|Personalisasi|Control Center|Privasi dan keselamatan|Sistem|Tentang CinematicOS"
echo "LQ 9 settings"; press Tetapan 0 3; shot ls_main 0; IFS='|'; for c in $CATS; do unset IFS; side "$c"; look; k=$(grep -oE "text=\"$c\"" /tmp/u.xml | wc -l); [ "$k" -ge 2 ]; say $? "page $c opens"; shot ls_$(echo "$c" | cut -d' ' -f1) 0; done; unset IFS
adb shell input swipe 200 300 200 700 300; press "Cari tetapan"; adb shell input text "kabur"; sleep 2; look; has "search finds it" "Hasil carian"; press "Kabur"; look; has "and opens the page" "Warna aksen"; shut; shut
echo "LQ 10 choices act at once and stay"; back; tab Aplikasi; press Tetapan 0 3; side Personalisasi; press "Aksen 3"; seek "Lapang"; seek "Cahaya"; shot ls_accent 0; side "Control Center"; press "5"; seek Kemas; seek "Butang di bar atas"; shot ls_cc 0; shut; shot ls_glow 0
look; has "bell button in the top bar" 'content-desc="Notifikasi"'; press "Pusat Kawalan"; look; has "button opens the Control Center" "Semua kelantangan"; shot ls_five 0
cat > /tmp/order.py <<'PY'
import re,html
N=["Wi-Fi","Bluetooth","Mod pesawat","Auto putar","Jangan Ganggu","Lampu suluh","Penjimat bateri","Lokasi","Hotspot","Rakam skrin","Tangkap skrin","Siaran skrin","Kamera","Notifikasi","Pemasa"]
H=[]
for n in re.findall(r'<node[^>]*>',open('/tmp/u.xml',errors='ignore').read()):
    t=html.unescape(re.search(r'content-desc="([^"]*)"',n).group(1))
    if t.split(",")[0] in N and "," in t:
        a=list(map(int,re.search(r'bounds="\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]"',n).groups())); H.append((a[1]//20,a[0],t.split(",")[0]))
print(" > ".join(d for _,_,d in sorted(H)))
PY
order(){ python3 /tmp/order.py; }
O1=$(order); echo "LQ note order before: $O1"; a=($(pos "Lokasi.*")); b=($(pos "Mod pesawat.*")); adb shell input draganddrop ${a[0]} ${a[1]} ${b[0]} ${b[1]} 1800; sleep 2; look; O2=$(order); echo "LQ note order after: $O2"; [ -n "$O2" ] && [ "$O1" != "$O2" ]; say $? "a tile can be dragged"; shot ls_dragged 0
adb shell am force-stop $P; sleep 1; back; sleep 4; tab Aplikasi; press "Pusat Kawalan"; look; O3=$(order); [ -n "$O3" ] && [ "$O3" = "$O2" ]; say $? "tile order after a restart: $O3"; shot ls_restart 0; shut
press Tetapan 0 3; side Personalisasi; seek "Garis"; shut; shot ls_line 0; adb shell am force-stop $P; back; sleep 4; shot ls_line2 0
press Tetapan 0 3; side "Control Center"; seek "Jubin"; press "Kecil"; press "Naikkan Bluetooth"; look; python3 -c "
u=open('/tmp/u.xml',errors='ignore').read(); j=u.find('text=\"Jubin\"'); print('LQ PASS moved up by the arrow' if 0<u.find('text=\"Bluetooth\"',j)<u.find('text=\"Wi-Fi\"',j) else 'LQ FAIL moved up by the arrow')"
shot ls_tiles2 0; press "Tangkap skrin" 1; shut; shut; back; press "Pusat Kawalan"; look; hasnt "a tile switched off is gone" "Tangkap skrin, "; shut
press Tetapan 0 3; side "Control Center"; seek "Pulihkan tetapan asal"; shot ls_reset 0; press Pulihkan; shut; back; look; hasnt "reset takes the buttons away" 'content-desc="Pusat Kawalan"'; down 1100; look; has "swipe after the reset" "Semua kelantangan"; echo "LQ note order after reset: $(order)"; shot ls_default 0
echo "LQ 11 compact panel"; look; echo "LQ note customise at $(pos "Ubah suai" 0 box)"; press "Ubah suai"; shot ls_edit 0; press Padat; press Tutup; shot ls_slim 0; look; has "compact panel" "Lagi sambungan"; press "Ubah suai"; press Luas; press Tutup; look; has "expanded again" "Semua kelantangan"; shut
echo "LQ 12 off means off"; press Tetapan 0 3; side "Control Center"; seek Kepekaan no; press Mati 1; shot ls_off 0; shut; down 1100; look; hasnt "swipe switched off" "Semua kelantangan"; has "then the buttons are there" 'content-desc="Pusat Kawalan"'
elif [ "$FOCUS" = v66films ]; then
echo "LQ 20 movies"; press Tetapan 0 3; side Aplikasi; seek "Poster dalam tab Filem"; press "Tukar sendiri"; shut; shut; back; tab Filem; sleep 14; shot f_1 0; look; for n in Viu iQIYI Netflix bilibili; do has "source $n" "text=\"$n\""; done; hasnt "no trailer words" 'text="[^"]*(Tonton sekarang|Buka suara|Butiran lanjut|[Tt]railer)'; hasnt "no arrows" 'content-desc="(Trailer sebelumnya|Trailer seterusnya|Sebelum|Seterusnya)"'; hasnt "YouTube is left out until it is added" 'text="YouTube"'; has "open button" 'text="Buka (Viu|iQIYI|Netflix|bilibili)"'; O=$(grep -oE 'text="Buka [^"]*"' /tmp/u.xml | head -1)
T(){ look; python3 -c "
import re,html
u=open('/tmp/u.xml',errors='ignore').read()
for n in re.findall(r'<node[^>]*>',u):
    t=html.unescape(re.search(r' text=\"([^\"]*)\"',n).group(1)); b=list(map(int,re.search(r'bounds=\"\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]\"',n).groups()))
    if len(t)>3 and b[0]<60 and 120<b[1]<560 and b[3]-b[1]>=34 and b[2]-b[0]>60 and not t.startswith('Buka'): print(t[:60]); break"; }
A=$(T); adb shell input swipe 1000 300 650 305 250; sleep 2; B=$(T); echo "LQ note poster: $A | $B"; [ -n "$A" ] && [ "$A" != "$B" ]; say $? "a slide goes to the next poster"; shot f_next 0; adb shell input swipe 700 300 1100 305 250; sleep 2; C=$(T); echo "LQ note back at $C"; [ "$A" = "$C" ]; say $? "a slide back returns to the first"; film films; look; has "the tab did not change" "$O"
(adb shell input swipe 1000 300 500 302 7000 &); sleep 2; shot f_drag 0; sleep 7
adb shell input swipe 900 300 905 150 300; sleep 1; look; has "scrolling up and down still works" "Aplikasi strim anda"; adb shell input swipe 900 300 905 600 300; sleep 1
sleep 14; D=$(T); echo "LQ note after waiting: $D"; press Netflix 0 14; shot f_netflix 0; look; has "Netflix has posters" "Buka Netflix"; press bilibili 0 12; shot f_bili 0
adb logcat -c; press "Buka bilibili"; echo "LQ opens $(top)"; adb shell input keyevent BACK; sleep 3; look; has "back from the app stays on Movies" "Buka bilibili"
look; has "a bare plus" 'content-desc="Tambah app"'; hasnt "no words beside it" 'text="Tambah app"'; hasnt "no heart and no settings button" 'content-desc="(Jadikan kegemaran|Tetapan poster)"'; R=($(pos "Tambah app" 0 box)); echo "LQ note app row at ${R[*]}"; [ "${R[3]:-999}" -lt 175 ]; say $? "the apps stand right below the tabs"; for n in 1 2 3 4 5 6 7 8 9; do look; grep -q 'text="Baharu minggu ini"' /tmp/u.xml && break; adb shell input swipe 700 650 700 250 500; sleep 2; done; shot f_cat 0; look; hasnt "no trailer category" 'Trailer terbaharu'; hasnt "nothing from iTunes" 'iTunes'; adb shell input swipe 700 600 700 300 500; sleep 5; shot f_week 0; look; hasnt "no trailer badges" 'text="(Trailer|Video)"'
press Tetapan 0 3; side Aplikasi; seek "Poster dalam tab Filem"; shot f_set 0; look; has "poster settings" "Tukar sendiri"; hasnt "nothing about trailers there" "[Tt]railer"; echo "LQ player pages loaded: $(adb logcat -d | grep -c -i 'youtube.com/iframe\|CineTrailer')"
elif [ "$FOCUS" = v66kids ]; then
echo "LQ 30 kids"
K(){ look; python3 -c "
import re,html
u=open('/tmp/u.xml',errors='ignore').read()
for n in re.findall(r'<node[^>]*>',u):
    t=html.unescape(re.search(r' text=\"([^\"]*)\"',n).group(1))
    if t.startswith('Gambar: saluran'): print(t); break"; }
tab Kids; sleep 13; shot k_1 0; adb shell input swipe 1000 300 650 305 250; sleep 2; A=$(K); shot k_2 0; adb shell input swipe 1000 300 650 305 250; sleep 2; B=$(K); adb shell input swipe 700 300 1100 305 250; sleep 2; C=$(K); echo "LQ note $A | $B | $C"; [ -n "$A" ] && [ "$A" != "$B" ]; say $? "a slide goes to the next programme"; [ "$A" = "$C" ]; say $? "a slide back returns"; look; hasnt "no arrows" 'content-desc="(Sebelum|Seterusnya)"'; film kids
adb shell input swipe 640 640 640 420 400; sleep 2
adb logcat -c; press "BabyBus" -1; echo "LQ a programme opens $(top) with $(adb logcat -d | grep 'START u0' | grep -oE 'dat=[^ ]*' | tail -1)"; adb shell input keyevent BACK; sleep 3; look; has "back stays on Kids" "Rancangan kanak-kanak"
adb uninstall com.google.android.apps.youtube.kids >/dev/null; back; box $G pin kids; press Tambah; back; tab Kids; sleep 10; adb logcat -c; press "BoBoiBoy" -1; echo "LQ in GBox a programme opens $(top)"; shot k_box 0; back; sleep 1; look; press Tetapan 0 3; adb shell input swipe 200 300 200 700 300; press "Cari tetapan"; adb shell input keyevent 279; sleep 2; look; has "its name was copied" 'text="BoBoiBoy"'; shot k_clip 0; adb shell input keyevent BACK; adb shell input keyevent BACK; adb shell input keyevent BACK; sleep 1
tab Kids; adb shell settings put system user_rotation 1; sleep 7; shot k_port 0; adb shell settings put system user_rotation 0; sleep 5; echo "LQ website starts: $(adb logcat -d | grep 'START u0' | grep -c 'dat=http')"
elif [ "$FOCUS" = v66music ]; then
Q(){ adb shell dumpsys media_session | tr -d '\r' | grep -A25 "com.google.android.apps.youtube.music" | grep -m1 -oE "$1"; }
echo "LQ 40 music"; tab Muzik; sleep 9; rec cover 12; cost "music tab" 30; shot m_1 0; look; has "cover, words and one control bar" 'content-desc="Jeda"'; has "title on the cover" "Giliran ujian 4"; hasnt "no popular songs" "Lagu popular|Lagi daripada"; hasnt "no song search" "Cari lagu"; hasnt "no large clock" "DISEMBER|JANUARI"; has "own words of the app" "Baris ujian pertama|Lampu malam"; echo "LQ note $(grep -oE 'text="[^"]{2,}"' /tmp/u.xml | tr '\n' ' ' | cut -c1-900)"
W=($(pos "Masa lagu" 0 box)); echo "LQ note ruler at ${W[*]}"; adb shell input tap $(( W[0] + (W[2]-W[0])*3/4 )) $(( (W[1]+W[3])/2 )); sleep 2; echo "LQ note after a press at three quarters: $(Q 'position=[0-9]+') $(Q 'description=[^,]*')"; look; shot m_seek 0; echo "LQ note time shown: $(grep -oE 'content-desc="[0-9]+:[0-9][0-9]"' /tmp/u.xml | head -1)"
press "Jeda"; look; has "paused" 'content-desc="Main"'; press "Main"; look; has "playing again" 'content-desc="Jeda"'
press "Lampu malam di jalan kota" 0 2; echo "LQ note after a press on a line: $(Q 'position=[0-9]+')"
press "Awalkan lirik"; look; has "timing changed" 'text="[+]0.5s"'; press "Lambatkan lirik"
has "next songs in the page" "Lagu seterusnya di"; adb shell input swipe 1240 640 1240 260 500; sleep 7; shot m_next 0; look; has "next song is listed" "Giliran ujian 6|Silent Night"; has "and says when it starts" "main dalam"; echo "LQ note $(grep -oE 'text="[^"]{2,}"' /tmp/u.xml | tr '\n' ' ' | cut -c1-900)"
press "Giliran ujian 7" 0 3; echo "LQ note a pressed song plays: $(Q 'description=[^,]*')"; adb shell input swipe 1240 260 1240 720 500; sleep 1; press "Sebelumnya"; press "Sebelumnya" 0 9; echo "LQ note $(Q 'description=[^,]*')"; shot m_words 0; look; echo "LQ note $(grep -oE 'text="[^"]{2,}"' /tmp/u.xml | tr '\n' ' ' | cut -c1-600)"
press "Lirik penuh skrin" 0 4; shot m_full 0; adb shell input keyevent BACK; sleep 2; look; has "back closes the full lyrics only" "Masa lagu"
press "YT Music"; shot m_choose 0; look; has "choice of the music app" "Auto: app yang sedang main"; press "Auto: app yang sedang main"
for N in Kapsul Gelombang Dail Kaset Minimal Neon Titik Pembaris; do press "Gaya bar ini: .*"; sleep 1; look; has "control style $N" "Gaya bar ini: $N"; has "$N: keys and time" 'content-desc="(Jeda|Main)"'; shot m_s_$N 0; Z=$(Q 'position=[0-9]+'); W=($(pos "Masa lagu" 0 box)); [ "$N" = Dail ] && adb shell input tap $(( (W[0]+W[2])/2 )) $(( W[3]-5 )) || adb shell input tap $(( W[0] + (W[2]-W[0])/2 )) $(( (W[1]+W[3])/2 )); sleep 1; echo "LQ note $N ${W[*]}: $Z then $(Q 'position=[0-9]+')"; done
adb shell settings put system user_rotation 1; sleep 7; shot m_port 0; adb shell settings put system user_rotation 0; sleep 5
elif [ "$FOCUS" = v66nav ]; then
# The name of the chosen tab: the words that lie inside the node marked as selected
on(){ python3 - <<'PP'
import re,html
N=[(n,list(map(int,re.search(r'bounds="\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]"',n).groups()))) for n in re.findall(r'<node[^>]*>',open('/tmp/u.xml',errors='ignore').read())]
for n,b in N:
    if 'selected="true"' in n and b[1]<90:
        for m,c in N:
            t=html.unescape(re.search(r' text="([^"]*)"',m).group(1))
            if t and c[0]>=b[0]-2 and c[2]<=b[2]+2 and c[1]>=b[1]-2 and c[3]<=b[3]+2: print(t); raise SystemExit
PP
}
echo "LQ 50 tabs"; for T in Filem Kids Muzik Permainan Aplikasi Utama; do tab $T; look; is "tab $T" "$(on)" "$T"; done; shot n_ikon 0
st(){ look; python3 - "$1" <<'PP'
import re,sys,html
for n in re.findall(r'<node[^>]*>',open('/tmp/u.xml',errors='ignore').read()):
    if 'selected="true"' in n: x=re.search(r'bounds="\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]"',n).groups(); print('sel',*x,end=' ; ')
PP
}
for Y in Kaca "Tulisan besar" Neon Ikon; do press Tetapan 0 3; side Personalisasi; seek "Gaya tab" no; adb shell input swipe 1180 620 1180 420 400; sleep 3; look; echo "LQ note $Y at $(pos "$Y" 0 box), title at $(pos "Gaya tab" 0 box)"; press "$Y" 0 2; N=$(echo $Y | cut -c1-6 | tr ' ' '_'); shot n_set_$N 0; shut; tab Filem; shot n_$N 0; tab Permainan; tab Utama; look; is "style $Y changes tabs" "$(on)" Utama; done
echo "LQ 51 store"; tab Permainan; sleep 5; shot n_store 0; look; has "both stores: one is chosen" "Dikesan sendiri"; has "and the other can be used" "Guna (AppGallery|Google Play)"; press "Guna AppGallery"; look; has "changed by hand" 'text="Buka AppGallery"'; adb logcat -c; press "Cari di AppGallery" 0 3; echo "LQ search goes to $(top) $(adb logcat -d | grep 'START u0' | grep -oE 'dat=[^ ]*' | tail -1)"; adb shell input keyevent BACK; sleep 1
for w in com.huawei.appmarket com.android.vending; do adb uninstall $w >/dev/null; adb shell am force-stop $P; back; tab Permainan; sleep 4; look; echo "LQ note without $w: $(grep -oE 'text="[^"]*(AppGallery|Google Play|gedung app)[^"]*"' /tmp/u.xml | sort -u | tr '\n' ' ')"; shot n_store_$(echo $w | cut -d. -f2) 0; done
echo "LQ 52 Home key"; G5(){ look; [ "$(on)" = "${2:-Utama}" ] && ! grep -qE "Cari tetapan|Semua kelantangan|Tetapan notifikasi|Lagi sambungan" /tmp/u.xml; say $? "$1 ($(on))"; }
home(){ adb shell input keyevent HOME; sleep ${1:-2}; }
tab Muzik; home; G5 "nothing open: Home leads to Utama"; tab Filem; press Tetapan 0 3; home; G5 "from the settings back to Filem" Filem; home; G5 "and once more to Utama"
tab Kids; down 1100; home; G5 "from the Control Center back to Kids" Kids; down 200; home; G5 "from the notifications back to Kids" Kids; tab Filem; sleep 6; press "Tambah app"; home; G5 "from the app list back to Filem" Filem
tab Aplikasi; press Contacts 0 4; echo "LQ note in $(top)"; home 3; G5 "from another app back to Aplikasi" Aplikasi; tab Permainan; tab Aplikasi; press Contacts 0 5; adb shell am kill $P; sleep 1; echo "LQ note launcher process while Contacts is open: $(adb shell pidof $P)"; home 6; G5 "also when the tablet had closed the launcher" Aplikasi; echo "LQ note in $(top)"; tab Muzik; press Tetapan 0 3; side Bateri; home; G5 "from a settings page back to Muzik" Muzik
echo "LQ 53 Back"; tab Muzik; adb shell input keyevent BACK; sleep 1; G5 "Back leads to Home"; adb shell input keyevent BACK; sleep 2; echo "LQ note Back on Home stays in $(top)"; tab Aplikasi; press Calendar 0 4; adb shell input keyevent BACK; sleep 3; look; is "Back from another app returns to the same tab" "$(on)" Aplikasi
echo "LQ 54 swipes from the side while the tablet's bar is hidden"; echo "LQ note navigation mode $(get secure navigation_mode)"
tab Muzik; adb shell input swipe 2 400 280 405 180; sleep 2; G5 "left edge, one swipe is Back"; tab Filem; adb shell input swipe 1278 400 1000 405 180; sleep 2; G5 "right edge, one swipe is Back"
tab Aplikasi; press Tetapan 0 3; side Bateri; press "Pusat Prestasi"; look; has "a page inside the settings" "Pengoptimuman automatik"; adb shell input swipe 2 400 280 405 180; sleep 2; look; hasnt "Back closes or goes up" "Suis utama"; shut; look; is "still on the same tab" "$(on)" Aplikasi
tab Filem; sleep 5; adb shell input swipe 60 300 420 305 200; sleep 2; G5 "a slide that starts further in is no Back" Filem; adb shell input swipe 3 400 30 402 150; sleep 1; G5 "a short pull is no Back" Filem; adb shell input swipe 4 300 10 600 250; sleep 1; G5 "a swipe down along the edge is no Back" Filem
echo "LQ 55 the tablet's own gestures"; adb shell cmd overlay enable-exclusive --category com.android.internal.systemui.navbar.gestural; sleep 8; echo "LQ note navigation mode $(get secure navigation_mode)"; back; sleep 3; shot n_gest 0
tab Muzik; adb shell input swipe 1278 400 1000 405 180; sleep 2; G5 "right edge is Back once"; adb shell input swipe 2 400 280 405 180; sleep 2; tab Filem; adb shell input swipe 2 400 280 405 180; sleep 2; G5 "left edge is Back once"
tab Aplikasi; press Tetapan 0 3; adb shell input swipe 2 400 280 405 180; sleep 2; look; hasnt "Back gesture closes the settings" "Cari tetapan"; shot n_back 0; shut
tab Permainan; adb shell input swipe 640 798 640 420 220; sleep 3; echo "LQ note START $(adb logcat -d | grep "START u0" | tail -2 | cut -c1-200)"; G5 "one swipe up is Home"; tab Aplikasi; press Contacts 0 4; echo "LQ note in $(top)"; adb shell input swipe 640 798 640 420 220; sleep 4; G5 "swipe up in another app leads back to the tab" Aplikasi; echo "LQ note in $(top)"
adb shell cmd overlay enable-exclusive --category com.android.internal.systemui.navbar.threebutton; sleep 5
elif [ "$FOCUS" = v87 ]; then
film2(){ adb exec-out cat /sdcard/$1.mp4 > /tmp/v.mp4; base64 -w 60000 /tmp/v.mp4 | nl -ba | while read n d; do echo "VID a${API}_$1 $n $d"; done; }
film(){ adb shell "screenrecord --size 640x400 --bit-rate 2500000 --time-limit $2 /sdcard/$1.mp4" & sleep 1; }
bk(){ adb shell input keyevent BACK; sleep 2; look; }
sw(){ adb shell input swipe $1 $2 $3 $4 ${5:-300}; sleep ${6:-2}; look; }
echo "LQ 220 stores"; adb shell cmd package set-home-activity $P/.MainActivity; adb uninstall com.android.vending; for a in film viu tube; do adb uninstall $(case $a in film) echo test.filem;; viu) echo com.vuclip.viu;; tube) echo test.tube;; esac); adb install -r -i com.huawei.appmarket $O/$a/debug/*.apk | tail -1; done; adb shell am force-stop $P; back; sleep 5
tab Permainan; sleep 3; look; has "play not connected" "Belum disambung"; shot a_no 0; press "Google Play, .*" 0 2; shot a_steps 0; has "steps" "x"; press "Buka GBox" 0 3; echo "LQ note front $(adb shell dumpsys activity activities | grep -m1 -i ResumedActivity | cut -c1-120)"
box $G pin PlayStore; sleep 2; shot a_pin 0; press "Tambah" 0 3; back; tab Permainan; sleep 3; look; has "play connected" "Google Play, Dalam GBox"; shot a_yes 0; adb logcat -c; press "Google Play, .*" 0 3; echo "LQ note front $(adb shell dumpsys activity activities | grep -m1 -i ResumedActivity | cut -c1-120)"; back; tab Permainan
adb shell input swipe 900 700 900 200 400; sleep 2; press "Tambah permainan" 0 3; for n in FilemUji Viu TubeUji Netflix; do press "$n" 0 1; done; shot b_pick 0; bk; tab Utama; tab Permainan; sleep 3; look; has "gallery game" "FilemUji, AppGallery"; hasnt "game from elsewhere has no poster" "Netflix, "; shot b_games 0
film melt 6; press "Viu, AppGallery|TubeUji, AppGallery" 0 1; wait; film2 melt; shot b_two 0; press "Halaman di AppGallery" 0 3; echo "LQ note front $(adb shell dumpsys activity activities | grep -m1 -i ResumedActivity | cut -c1-120)"; back; tab Permainan; press "Jadikan utama" 0 2; look; shot b_def 0; press "Google Play, .*|AppGallery, .*" 0 2; back
echo "LQ 221 movie button"; tab Filem; sleep 8; shot c_1 0; press "App seterusnya" 0 3; shot c_1b 0; press "Pilih app.*" 0 2; shot c_list 0; bk
for s in Ikon "Tulisan besar" Neon; do press Tetapan 0 3; press Personalisasi 0 2; press Personalisasi 1 2; press "Gaya tab, .*" 0 2; press "$s" 0 2; adb shell input keyevent BACK; sleep 1; press Tutup 0 2; tab Filem; adb shell input tap 160 34; sleep 2; look; shot "c_$(echo $s | tr -dc a-zA-Z)" 1; done
echo "LQ 222 names"; press Tetapan 0 3; press Personalisasi 0 2; press "Utama dan ikon" 0 2; shot d_look 0; press "Nama app, .*" 0 2; press "Dalam kad" 0 2; press "Bentuk kad, .*|Bentuk, .*" 0 2; shot d_form 0; press "1:1|4:3" 0 2; press Tutup 0 2; adb shell input keyevent HOME; sleep 2; look; press "Aplikasi" 0 4; shot d_names 0; adb shell settings put system font_scale 1.15; sleep 5; shot d_names2 0; adb shell settings put system font_scale 1.0; sleep 3
echo "LQ 223 cost"; tab Utama; adb shell dumpsys gfxinfo $P reset >/dev/null; for i in 1 2 3 4 5 6; do adb shell input swipe 1100 5 1100 430 500; sleep 1; adb shell input swipe 1000 700 1000 100 250; sleep 1; done; adb shell dumpsys gfxinfo $P | grep -E "Total frames|50th|90th|95th" | sed 's/^/LQ note panel /'; adb shell dumpsys gfxinfo $P reset >/dev/null; for i in 1 2 3; do sw 900 500 300 500 250 1; done; for i in 1 2 3; do sw 300 500 900 500 250 1; done; adb shell dumpsys gfxinfo $P | grep -E "Total frames|50th|90th|95th" | sed 's/^/LQ note tabs /'
sw 200 5 200 420 700; press "Padam semua" 0 1; shot e_undo 0; bk; press Tetapan 0 3; bk; hasnt "back still closes settings" "Personalisasi"
adb logcat -b crash -d | grep -A8 "Process: $P" | cut -c1-240 | head -20 | sed 's/^/LQ CRASH /'
elif [ "$FOCUS" = v87b ]; then
for s in Ikon "Tulisan besar" Neon; do press Tetapan 0 3; press Personalisasi 0 2; press "Personalisasi.*" 2 2; seek "Gaya tab, .*"; press "$s" 0 2; shot "s_$(echo $s | tr -dc a-zA-Z)" 0; for z in 1 2 3; do adb shell input keyevent BACK; sleep 1; look; grep -q "Cari tetapan" /tmp/u.xml || break; done; press Filem 0 6; shot "c_$(echo $s | tr -dc a-zA-Z)" 1; done
press "App seterusnya" 0 4; shot c_nx 0; press Muzik 0 3; press Utama 0 2; shot c_home 0
press Tetapan 0 3; press Personalisasi 0 2; press "Utama dan ikon" 0 2; press "Nama app, .*" 0 2; press "Dalam kad" 0 2; press "Bentuk kad, .*" 0 2; shot d_form 0; look; grep -o 'text="[^"]*4:3[^"]*"' /tmp/u.xml | head -2 | sed 's/^/LQ note /'; press ".*4:3.*" 0 2; for z in 1 2 3; do adb shell input keyevent BACK; sleep 1; look; grep -q "Cari tetapan" /tmp/u.xml || break; done; press Aplikasi 0 4; shot d_43 0
elif [ "$FOCUS" = v88 ]; then
gfx(){ adb shell dumpsys gfxinfo $P reset >/dev/null; eval "$2"; sleep 1; echo "LQ note scroll $1: $(adb shell dumpsys gfxinfo $P | grep -E 'Total frames|50th|90th|95th|99th' | grep -v gpu | tr -d '\r' | sed 's/^ *//; s/ percentile//; s/Total frames rendered/frames/' | tr '\n' ' ')"; }
fl(){ for i in 1 2 3; do adb shell input swipe 700 620 700 260 180; sleep 1; done; for i in 1 2 3; do adb shell input swipe 700 260 700 620 180; sleep 1; done; }
dr(){ adb shell input swipe 700 620 700 200 1500; sleep 1; adb shell input swipe 700 200 700 620 1500; sleep 1; }
tab Aplikasi; sleep 3; shot k_a1 0; fl; for r in 1 2; do gfx "apps fling" fl; gfx "apps drag" dr; done; adb shell input swipe 700 620 700 300 250; shot k_a2 1
tab Utama; sleep 2; fl; gfx "home fling" fl; tab Filem; sleep 8; fl; gfx "movies fling" fl; press Tetapan 0 3; press Notifikasi 0 2; fl; gfx "settings fling" fl; gfx "settings drag" dr; adb shell input swipe 700 620 700 400 250; shot k_s 1
adb shell cmd package compile -m speed-profile -f $P | tail -1; adb shell dumpsys package $P | grep -A3 "Dexopt state" | tail -2 | sed 's/^/LQ note /'; adb logcat -b crash -d | grep -A8 "Process: $P" | cut -c1-240 | head -20 | sed 's/^/LQ CRASH /'
elif [ "$FOCUS" = v91 ]; then
film2(){ adb exec-out cat /sdcard/$1.mp4 > /tmp/v.mp4; base64 -w 60000 /tmp/v.mp4 | nl -ba | while read n d; do echo "VID a${API}_$1 $n $d"; done; }
film(){ adb shell "screenrecord --size 960x600 --bit-rate 3000000 --time-limit $2 /sdcard/$1.mp4" & sleep 1; }
seek3(){ for z in 1 2 3 4 5 6 7 8; do look; xy=$(pos "$1"); [ -n "$xy" ] && { sleep 1; adb shell input tap $xy; sleep 2; return; }; adb shell input swipe 1000 650 1000 300 450; sleep 2; done; echo "LQ MISSING $1"; }
snd(){ adb logcat -d -s CineOpening | grep Cine | tail -${1:-1} | sed 's/^/LQ note sound /'; }
fresh(){ adb shell am force-stop $P; adb shell run-as $P rm -f shared_prefs/opening.xml; }
echo "LQ 320 after a start"; adb logcat -c; fresh; film fa 14; adb shell am start -W -n $P/.MainActivity >/dev/null; sleep 4; look; hasnt "no button" "Mulakan CinematicOS"; wait; film2 fa; snd; look; has "Home after it" "Utama"; shot home 0
echo "LQ 321 silent mode still sounds"; adb shell cmd notification set_dnd off 2>/dev/null; adb shell media volume --stream 2 --set 0 >/dev/null 2>&1; adb shell media volume --stream 5 --set 0 >/dev/null 2>&1
press Tetapan 0 3; press Personalisasi 0 2; press "Pembukaan" 0 3; shot op1 0; adb shell input swipe 1000 700 1000 250 500; sleep 2; shot op2 0; seek3 "Dengar: pembukaan"; snd; adb shell dumpsys media.audio_flinger | grep -iE "Standby: no|active tracks" | head -5 | sed 's/^/LQ note /'
adb shell input swipe 1000 250 1000 720 300; adb shell input swipe 1000 250 1000 720 300; sleep 2; seek3 "Skrin mati sekurang-kurangnya, .*"; press "1 minit" 0 2; for z in 1 2 3; do adb shell input keyevent BACK; sleep 1; done
adb shell svc power stayon false; echo "LQ 322 tablet lock only"; adb shell locksettings set-disabled false; adb shell input keyevent 223; sleep 75; film fb 9; adb shell input keyevent 224; wait; film2 fb; snd; adb shell dumpsys window | grep -m2 -E "mCurrentFocus|isStatusBarKeyguard|mShowingLockscreen" | sed 's/^/LQ note /'; look; has "Home by itself" "Utama"; shot fb_end 0
adb shell input keyevent 223; sleep 8; adb shell input keyevent 224; sleep 2; shot short1 0; adb shell dumpsys window | grep -m1 mCurrentFocus | sed 's/^/LQ note short /'; adb shell wm dismiss-keyguard; sleep 2
adb shell input keyevent 223; sleep 75; film fd 8; adb shell input keyevent 224; wait; film2 fd
echo "LQ 323 launcher lock on"; press Tetapan 0 3; press "Skrin kunci" 0 3; press "Papar bila skrin dihidupkan" 0 2; shot lk 0; for z in 1 2 3; do adb shell input keyevent BACK; sleep 1; done
adb shell input keyevent 223; sleep 8; adb shell input keyevent 224; sleep 3; look; has "short lock keeps the lock face" "Skrin kunci CinematicOS"; shot short2 0; adb shell input swipe 640 700 640 150 250; sleep 3; shot short3 0
adb shell input keyevent 223; sleep 75; film fc 9; adb shell input keyevent 224; wait; film2 fc; snd; look; hasnt "no lock face after a long lock" "Skrin kunci CinematicOS"; has "Home by itself 2" "Utama"; shot fc_end 0
echo "LQ 324 with a PIN"; adb shell locksettings set-pin 1234; adb shell input keyevent 223; sleep 75; adb shell input keyevent 224; sleep 3; shot pin 0; adb shell dumpsys window | grep -m1 mCurrentFocus | sed 's/^/LQ note pin /'; adb shell input text 1234; adb shell input keyevent 66; sleep 1; shot pin2 0; sleep 4; look; has "Home after the PIN" "Utama"; adb shell locksettings clear --old 1234; adb shell svc power stayon true
adb shell am force-stop $P; film rc 8; adb shell am start -n $P/.MainActivity >/dev/null; wait; film2 rc
adb logcat -b crash -d | grep -A8 "Process: $P" | cut -c1-240 | head -20 | sed 's/^/LQ CRASH /'
elif [ "$FOCUS" = v98 ]; then
film2(){ adb exec-out cat /sdcard/$1.mp4 > /tmp/v.mp4; base64 -w 60000 /tmp/v.mp4 | nl -ba | while read n d; do echo "VID a${API}_$1 $n $d"; done; }
film(){ adb shell "screenrecord --size 960x600 --bit-rate 4000000 --time-limit $2 /sdcard/$1.mp4" & sleep 1; }
adb shell input swipe 640 400 640 400 1300; sleep 20; adb shell input keyevent HOME; sleep 2
press Tetapan 0 3; press Personalisasi 0 2; press "Tema OS" 0 3; press "Nothing OS" 0 5; for z in 1 2 3 4; do adb shell input keyevent BACK; sleep 1; look; grep -q "Cari tetapan\|Personalisasi" /tmp/u.xml || break; done
tab Utama; sleep 8; film na 12; adb shell "cmd notification post -S bigtext -t 'Hanif' pop1 'Jom tengok filem malam ni pukul sembilan di rumah.'"; wait; film2 na
film nb 16; adb shell input swipe 1100 5 1100 430 700; sleep 3; adb shell input keyevent BACK; sleep 2; adb shell input swipe 200 5 200 430 700; sleep 3; adb shell input keyevent BACK; wait; film2 nb; look; has "Home after all" "Utama"
adb logcat -b crash -d | grep -A8 "Process: $P" | cut -c1-240 | head -20 | sed 's/^/LQ CRASH /'
elif [ "$FOCUS" = v99 ]; then
film2(){ adb exec-out cat /sdcard/$1.mp4 > /tmp/v.mp4; base64 -w 60000 /tmp/v.mp4 | nl -ba | while read n d; do echo "VID a${API}_$1 $n $d"; done; }
film(){ adb shell "screenrecord --size 960x600 --bit-rate 4000000 --time-limit $2 /sdcard/$1.mp4" & sleep 1; }
msg(){ adb shell "cmd notification post -S bigtext -t 'Hanif' $1 'Jom tengok filem malam ni pukul sembilan di rumah.'"; }
adb shell input swipe 640 400 640 400 1300; sleep 20; adb shell input keyevent HOME; sleep 2
press Tetapan 0 3; press Personalisasi 0 2; press "Tema OS" 0 3; press "Nothing OS" 0 5; for z in 1 2 3 4; do adb shell input keyevent BACK; sleep 1; look; grep -q "Cari tetapan\|Personalisasi" /tmp/u.xml || break; done
tab Muzik; sleep 6; look; grep -q 'content-desc="Jeda"' /tmp/u.xml || press "Main" 0 2; tab Utama; sleep 8; look; has "island is there" "Live Island"; shot pa 0
film pb 11; msg p1; wait; film2 pb
msg p2; sleep 3; shot pc 0; sleep 7
adb shell input tap 640 40; sleep 2; msg p3; sleep 3; shot pd 0; adb shell input keyevent BACK; sleep 1; shot pe 0; sleep 6
tab Muzik; sleep 3; look; press "Jeda" 0 2; tab Utama; sleep 7; look; hasnt "island is gone" "Live Island"; msg p4; sleep 3; shot pf 0
adb logcat -b crash -d | grep -A8 "Process: $P" | cut -c1-240 | head -20 | sed 's/^/LQ CRASH /'
elif [ "$FOCUS" = v96 ]; then
film2(){ adb exec-out cat /sdcard/$1.mp4 > /tmp/v.mp4; base64 -w 60000 /tmp/v.mp4 | nl -ba | while read n d; do echo "VID a${API}_$1 $n $d"; done; }
shot q0 0; adb shell run-as $P ls -la shared_prefs | grep -i open | sed 's/^/LQ note /'; adb shell input swipe 640 400 640 400 1300; sleep 20
for k in la lb lc; do adb shell am force-stop $P; adb shell run-as $P rm -f shared_prefs/opening.xml; sleep 1; adb shell run-as $P ls shared_prefs | tr '\n' ' ' | sed 's/^/LQ note /'; echo; adb shell "screenrecord --size 960x600 --bit-rate 4000000 --time-limit 22 /sdcard/$k.mp4" & sleep 1; adb shell am start -W -n $P/.MainActivity >/dev/null; sleep 7; adb shell input swipe 640 400 640 400 1300; wait; film2 $k; adb shell settings get global boot_count | sed 's/^/LQ note boots /'; done
adb logcat -d -s CineOpening | tail -6 | sed 's/^/LQ note /'
elif [ "$FOCUS" = v9a ] || [ "$FOCUS" = v9b ]; then
film2(){ adb exec-out cat /sdcard/$1.mp4 > /tmp/v.mp4; base64 -w 60000 /tmp/v.mp4 | nl -ba | while read n d; do echo "VID a${API}_$1 $n $d"; done; }
film(){ adb shell "screenrecord --size 960x600 --bit-rate 4000000 --time-limit $2 /sdcard/$1.mp4" & sleep 1; }
gfx(){ adb shell dumpsys gfxinfo $P | grep -E "Total frames|Janky frames:|percentile:" | tr '\n' ' ' | sed "s/^/LQ note gfx $1 /"; echo; }
fling(){ for r in 1 2 3; do adb shell dumpsys gfxinfo $P reset >/dev/null; for k in 1 2 3; do adb shell input swipe 1000 640 1000 200 110; sleep 1.4; done; for k in 1 2 3; do adb shell input swipe 1000 200 1000 640 110; sleep 1.4; done; gfx "$1 $r"; done; }
adb shell input swipe 640 400 640 400 1300; sleep 20; adb shell input keyevent HOME; sleep 3; adb shell appops set $P GET_USAGE_STATS allow
tab Aplikasi; sleep 6; fling apps; tab Filem; sleep 10; fling movies; tab Utama; sleep 4; fling home; press Tetapan 0 4; press Personalisasi 0 3; fling settings
adb shell dumpsys cpuinfo | grep -m1 $P | sed 's/^/LQ note cpu /'; adb shell dumpsys meminfo $P | grep -E "TOTAL" | head -1 | sed 's/^/LQ note mem /'
for z in 1 2 3; do adb shell input keyevent BACK; sleep 1; done
if [ "$FOCUS" = v9b ]; then
out(){ for z in 1 2 3 4; do adb shell input keyevent BACK; sleep 1; look; grep -q "Cari tetapan\|Personalisasi" /tmp/u.xml || break; done; }
seek3(){ for z in 1 2 3 4 5 6 7 8; do look; xy=$(pos "$1"); [ -n "$xy" ] && { sleep 1; adb shell input tap $xy; sleep 2; return; }; adb shell input swipe 150 650 150 300 450; sleep 2; done; echo "LQ MISSING $1"; }
wear(){ press Tetapan 0 3; if [ -z "$SKIN" ]; then press Personalisasi 0 2; press "Tema OS" 0 3; else seek3 "Tema OS"; fi; press "$1" 0 5; SKIN=1; out; }
for a in com.android.settings com.android.calculator2 com.android.contacts com.android.deskclock com.android.camera2 com.android.calendar; do adb shell monkey -p $a -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1; sleep 4; done; adb shell input keyevent HOME; sleep 4
rec(){ tab Utama; sleep 2; adb shell input keyevent HOME; sleep 3; shot $1 0; }
perf(){ press Tetapan 0 3; seek3 "Prestasi.*"; look; xy=$(pos "Pusat Prestasi.*"); [ -n "$xy" ] && adb shell input tap $xy; sleep 6; }
center(){ perf; shot $1 0; adb shell input swipe 1000 650 1000 200 500; shot ${1}b 2; adb shell input swipe 1000 650 1000 200 500; shot ${1}c 2; out; }
for k in "a:" "b:One UI 8" "c:Nothing OS" "d:iOS 27"; do n=${k%%:*}; [ -n "${k#*:}" ] && wear "${k#*:}"; rec r$n; adb shell input keyevent BACK; sleep 2; center p$n; done
tab Utama; sleep 2; film ra 14; adb shell input keyevent HOME; sleep 2; adb shell input swipe 500 420 800 420 160; sleep 1.5; adb shell input swipe 500 420 900 420 160; sleep 1.5; adb shell input swipe 900 420 400 420 160; sleep 1.5; adb shell input swipe 700 420 700 60 180; wait; film2 ra; shot r_swept 0
look; tail -c 1 /tmp/u.xml >/dev/null; adb shell input tap 700 420; sleep 4; adb shell dumpsys window | grep -m1 mCurrentFocus | sed 's/^/LQ note card opens /'; adb shell input keyevent HOME; sleep 3
tab Aplikasi; sleep 3; film sa 9; for k in 1 2 3; do adb shell input swipe 1000 640 1000 200 110; sleep 1; done; for k in 1 2; do adb shell input swipe 1000 200 1000 640 110; sleep 1; done; wait; film2 sa
adb shell dumpsys battery unplug; for l in 100 30 15; do adb shell dumpsys battery set level $l; sleep 3; tab Utama; shot b$l 2; center b${l}p; done; adb shell dumpsys battery set ac 1; sleep 3; center bch; perf; seek3 "Sejarah pengoptimuman"; shot log 1; adb shell dumpsys battery reset
adb shell dumpsys activity services $P | grep -E "ServiceRecord" | sed 's/^/LQ note service /' | head; fi
adb logcat -b crash -d | grep -A8 "Process: $P" | cut -c1-240 | head -20 | sed 's/^/LQ CRASH /'
elif [ "$FOCUS" = v9p ]; then
gfx(){ adb shell dumpsys gfxinfo $P | grep -E "Total frames|percentile:" | tr '\n' ' ' | sed "s/^/LQ note gfx $1 /"; echo; adb shell dumpsys gfxinfo $P framestats | grep -E "^[0-9]+,[0-9]{6,}" | tail -120 | awk -F, -v n="$1" '$1==0{u=($11-$6)/1e6; r=($14-$12)/1e6; if(u>=0&&u<5000){su+=u; sr+=r; c++}} END{printf "LQ note ui %s frames %d ui-mean %.1f render-mean %.1f\n",n,c,su/c,sr/c}'; }
fling(){ for r in 1 2; do adb shell dumpsys gfxinfo $P reset >/dev/null; for k in 1 2 3; do adb shell input swipe 1000 640 1000 200 110; sleep 1.4; done; for k in 1 2 3; do adb shell input swipe 1000 200 1000 640 110; sleep 1.4; done; gfx "$1 $r"; done; }
adb shell input swipe 640 400 640 400 1300; sleep 20; adb shell input keyevent HOME; sleep 3
for v in new old new2 old2; do case $v in old*) A=/tmp/old/app/build/outputs/apk/release/app-release.apk;; *) A=app/build/outputs/apk/release/app-release.apk;; esac
adb install -r $A | sed "s/^/LQ note $v /"; adb shell dumpsys package $P | grep -m1 versionName | sed "s/^/LQ note $v /"; adb shell cmd package compile -m speed -f $P | sed "s/^/LQ note $v /"; adb shell am start -W -n $P/.MainActivity >/dev/null; sleep 14; adb shell input keyevent HOME; sleep 3; adb shell input keyevent BACK; sleep 1
tab Aplikasi; sleep 6; shot ${v}_apps 0; fling $v-apps; tab Filem; sleep 10; fling $v-movies; tab Utama; sleep 3; press Tetapan 0 4; press Personalisasi 0 3; shot ${v}_set 0; fling $v-settings; for z in 1 2 3; do adb shell input keyevent BACK; sleep 1; done; done
adb logcat -b crash -d | grep -A8 "Process: $P" | cut -c1-240 | head -20 | sed 's/^/LQ CRASH /'
elif [ "$FOCUS" = v9c ]; then
out(){ for z in 1 2 3 4; do adb shell input keyevent BACK; sleep 1; look; grep -q "Cari tetapan\|Personalisasi" /tmp/u.xml || break; done; }
seek3(){ for z in 1 2 3 4 5 6 7 8; do look; xy=$(pos "$1"); [ -n "$xy" ] && { sleep 1; adb shell input tap $xy; sleep 2; return; }; adb shell input swipe ${2:-150} 650 ${2:-150} 300 450; sleep 2; done; echo "LQ MISSING $1"; }
adb shell input swipe 640 400 640 400 1300; sleep 20; adb shell input keyevent HOME; sleep 3; adb shell appops set $P GET_USAGE_STATS allow
for a in com.android.settings com.android.calculator2 com.android.contacts com.android.deskclock com.android.calendar; do adb shell monkey -p $a -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1; sleep 4; done; adb shell input keyevent HOME; sleep 4; tab Utama; sleep 2; adb shell input keyevent HOME; sleep 3; shot rx 0
adb shell "screenrecord --size 960x600 --bit-rate 4000000 --time-limit 12 /sdcard/rm.mp4" & sleep 1.5; adb shell input swipe 500 420 800 420 160; sleep 1.5; adb shell input swipe 500 420 900 420 160; sleep 1.5; adb shell input swipe 900 420 500 420 160; sleep 1.5; adb shell input swipe 700 420 700 60 180; sleep 1; wait; adb exec-out cat /sdcard/rm.mp4 > /tmp/v.mp4; base64 -w 60000 /tmp/v.mp4 | nl -ba | while read n d; do echo "VID a${API}_rm $n $d"; done; shot rx2 0; adb shell input tap 800 420; sleep 4; adb shell dumpsys window | grep -m1 mCurrentFocus | sed 's/^/LQ note card opens /'; adb shell input keyevent HOME; sleep 4; look; has "Home from an app does not open recents" "Tetapan"
adb shell input keyevent HOME; sleep 3; look; has "Home on Home opens them" "Kosongkan senarai"; adb shell input keyevent HOME; sleep 3; look; has "Home closes them" "Tetapan"
adb shell input keyevent HOME; sleep 3; press "Kosongkan senarai" 0 3; adb shell input keyevent HOME; sleep 3; shot rempty 0; adb shell input keyevent BACK; sleep 2
adb shell dumpsys battery unplug; for l in 80 30 15; do adb shell dumpsys battery set level $l; sleep 3; done; press Tetapan 0 3; seek3 "Prestasi.*"; look; xy=$(pos "Pusat Prestasi.*"); [ -n "$xy" ] && adb shell input tap $xy; sleep 6; shot pa2 0; seek3 "Sejarah pengoptimuman.*" 1000; sleep 1; shot log 1; adb shell dumpsys battery reset; out
adb logcat -b crash -d | grep -A8 "Process: $P" | cut -c1-240 | head -20 | sed 's/^/LQ CRASH /'
elif [ "$FOCUS" = v9d ]; then
film2(){ adb exec-out cat /sdcard/$1.mp4 > /tmp/v.mp4; base64 -w 60000 /tmp/v.mp4 | nl -ba | while read n d; do echo "VID a${API}_$1 $n $d"; done; }
film(){ adb shell "screenrecord --size 960x600 --bit-rate 4000000 --time-limit $2 /sdcard/$1.mp4" & sleep 1; }
foc(){ adb shell dumpsys window | grep -m1 mCurrentFocus | sed "s/^/LQ note $1 /"; }
adb shell input swipe 640 400 640 400 1300; sleep 20; adb shell input keyevent HOME; sleep 3; adb shell appops set $P GET_USAGE_STATS allow; adb shell cmd package set-home-activity $P/.MainActivity
tab Utama; sleep 1; adb shell input keyevent HOME; sleep 3; look; has "Home on Home stays Home" "Tetapan"
press Tetapan 0 3; press Personalisasi 0 2; press "Gerakan dan sentuhan" 0 3; for z in 1 2 3 4; do look; xy=$(pos "Gantikan app terkini tablet"); [ -n "$xy" ] && break; adb shell input swipe 1000 650 1000 300 500; sleep 2; done; shot set1 0; for z in 1 2 3; do adb shell input keyevent BACK; sleep 1; done
open3(){ for a in com.android.settings com.android.contacts com.android.deskclock com.android.calendar; do adb shell monkey -p $a -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1; sleep 4; done; }
adb shell settings put secure enabled_accessibility_services $P/$P.EdgeGuard; adb shell settings put secure accessibility_enabled 1; sleep 5
adb shell cmd overlay enable-exclusive --category com.android.internal.systemui.navbar.gestural; sleep 8; adb shell cmd overlay list | grep gestural | sed 's/^/LQ note /' | head -5
open3; foc before; film ta 9; adb shell input keyevent 187; sleep 5; foc key; wait; film2 ta; shot t_key 0
adb shell input keyevent HOME; sleep 2; open3; film tb 9; adb shell input swipe 640 798 640 480 1400; sleep 4; foc hold; wait; film2 tb; shot t_hold 0
adb shell monkey -p com.android.contacts -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1; sleep 4; adb shell input swipe 640 798 640 200 130; sleep 4; foc quick; shot t_quick 0
adb shell input keyevent 187; sleep 4; film tc 14; adb shell input swipe 700 420 700 200 200; sleep 2.5; adb shell input swipe 700 420 700 200 200; sleep 2.5; adb shell input tap 640 748; sleep 4; wait; film2 tc; shot t_clear 0
open3; adb shell am force-stop com.android.settings; adb shell input keyevent 187; sleep 4; shot t_stop 0
adb shell input tap 700 420; sleep 4; foc "card opens"
adb logcat -b crash -d | grep -A8 "Process: $P" | cut -c1-240 | head -20 | sed 's/^/LQ CRASH /'
elif [ "$FOCUS" = v9e ]; then
adb shell input swipe 640 400 640 400 1300; sleep 20; adb shell input keyevent HOME; sleep 3
upright(){ adb shell wm size $2; adb shell wm density $3; sleep 10; adb shell am start -W -n $P/.MainActivity >/dev/null; sleep 8; W=${2%x*}; H=${2#*x}; X=$((W/2)); shot $1_first 0; adb shell input swipe $X $((H/2)) $X $((H/2)) 1300; sleep 9; adb shell input keyevent HOME; sleep 3
for tt in Utama Filem Kids Muzik Permainan Aplikasi; do look; xy=$(pos "$tt"); [ -n "$xy" ] && adb shell input tap $xy || echo "LQ MISSING $1 $tt"; sleep 5; shot $1_$tt 0; done
look; xy=$(pos Utama); [ -n "$xy" ] && adb shell input tap $xy; sleep 3; adb shell input swipe $X $((H*7/10)) $X $((H*2/10)) 400; sleep 2; shot $1_Utama2 0; adb shell input swipe $X $((H*2/10)) $X $((H*9/10)) 200; sleep 2
adb shell input swipe $((W*8/10)) 5 $((W*8/10)) $((H/2)) 400; sleep 3; shot $1_cc 0; adb shell input keyevent BACK; sleep 2; adb shell input swipe $((W*2/10)) 5 $((W*2/10)) $((H/2)) 400; sleep 3; shot $1_note 0; adb shell input keyevent BACK; sleep 2; look; xy=$(pos Tetapan); [ -n "$xy" ] && adb shell input tap $xy; sleep 4; shot $1_set 0; adb shell input keyevent BACK; sleep 2
adb shell input swipe $X $((H-6)) $X $((H*6/10)) 1500; sleep 3; shot $1_rec 0; adb shell input keyevent BACK; sleep 2; }
upright tel 1080x2340 420; upright kecil 720x1560 320
adb logcat -b crash -d | grep -A8 "Process: $P" | cut -c1-240 | head -20 | sed 's/^/LQ CRASH /'
elif [ "$FOCUS" = v9f ]; then
film2(){ adb exec-out cat /sdcard/$1.mp4 > /tmp/v.mp4; base64 -w 60000 /tmp/v.mp4 | nl -ba | while read n d; do echo "VID a${API}_$1 $n $d"; done; }
film(){ adb shell "screenrecord --size 960x600 --bit-rate 4000000 --time-limit $2 /sdcard/$1.mp4" & sleep 1; }
homeis(){ echo "LQ note home $1 $(adb shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME | tail -1)"; }
foc(){ adb shell dumpsys window | grep -m1 mCurrentFocus | sed "s/^/LQ note $1 /"; }
adb shell input swipe 640 400 640 400 1300; sleep 20; adb shell input keyevent HOME; sleep 3; adb shell appops set $P GET_USAGE_STATS allow; adb root; sleep 5; adb wait-for-device; for z in 1 2 3; do adb shell cmd role add-role-holder --user 0 android.app.role.HOME $P 2>&1 | sed "s/^/LQ note role /"; adb shell cmd package set-home-activity $P/.MainActivity; sleep 3; done; homeis one
adb shell settings put secure enabled_accessibility_services $P/$P.EdgeGuard; adb shell settings put secure accessibility_enabled 1; sleep 5
adb shell cmd overlay enable-exclusive --category com.android.internal.systemui.navbar.gestural; sleep 12; homeis two; adb shell dumpsys accessibility | grep -m2 -E "Bound services|EdgeGuard" | cut -c1-160 | sed "s/^/LQ note /"
open3(){ for a in com.android.settings com.android.contacts com.android.deskclock com.android.calendar; do adb shell monkey -p $a -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1; sleep 4; done; }
holdup(){ adb shell "input motionevent DOWN 640 798; for y in 760 720 680 640 600 570 550 540; do input motionevent MOVE 640 \$y; done; sleep 1.2; input motionevent MOVE 640 539; input motionevent UP 640 539"; }
for z in 1 2; do adb shell am force-stop com.android.launcher3; sleep 5; adb shell input keyevent HOME; sleep 4; done; foc "home key"; adb shell dumpsys activity service TouchInteractionService 2>/dev/null | grep -iE "overview|homeIntent|isHome" | head -5 | cut -c1-200 | sed "s/^/LQ note /"; homeis four; open3; homeis five; foc app; film ua 14; holdup; sleep 5; foc "hold in an app"; wait; film2 ua; shot u_hold 0
adb shell input tap 700 420; sleep 4; foc "card opens"; adb shell input swipe 640 798 640 200 120; sleep 4; foc quick; shot u_quick 0
holdup; sleep 5; shot u_home_hold 0; adb shell input swipe 640 798 640 200 120; sleep 4; shot u_home_quick 0
open3; adb shell input keyevent 187; sleep 5; foc key; shot u_key 0; film ub 10; adb shell input tap 640 748; sleep 5; wait; film2 ub; shot u_after 0
open3; for r in 1 2 3; do holdup; sleep 4; shot u_rep$r 0; adb shell input tap 700 420; sleep 3; done
homeis three; adb logcat -d | grep -iE "role.*HOME|preferred.*home" | tail -8 | cut -c1-220 | sed "s/^/LQ note /"; adb logcat -d | grep -iE "Background activity start|Abort background" | grep cinematic | tail -3 | cut -c1-220 | sed 's/^/LQ note /'
adb logcat -b crash -d | grep -A8 "Process: $P" | cut -c1-240 | head -20 | sed 's/^/LQ CRASH /'
elif [ "$FOCUS" = v9n ]; then
film2(){ adb exec-out cat /sdcard/$1.mp4 > /tmp/v.mp4; base64 -w 60000 /tmp/v.mp4 | nl -ba | while read n d; do echo "VID a${API}_$1 $n $d"; done; }
film(){ adb shell "screenrecord --size 960x600 --bit-rate 4000000 --time-limit $2 /sdcard/$1.mp4" & sleep 1; }
seek3(){ for z in 1 2 3 4 5 6 7 8; do look; xy=$(pos "$1"); [ -n "$xy" ] && { sleep 1; adb shell input tap $xy; sleep 2; return; }; adb shell input swipe 150 650 150 300 450; sleep 2; done; echo "LQ MISSING $1"; }
there(){ look; [ -n "$(pos "$1")" ]; say $? "$2"; }
gone(){ look; [ -z "$(pos "$1")" ]; say $? "$2"; }
# Holds at the first name, moves to the second place and lets go there
drag(){ adb shell "input motionevent DOWN $1 $2; sleep .7; for k in 1 2 3 4 5 6 7 8; do input motionevent MOVE \$(( $1 + ($3-$1)*k/8 )) \$(( $2 + ($4-$2)*k/8 )); done; sleep $5; input motionevent MOVE $(( $3 + 1 )) $4; sleep .3; input motionevent UP $(( $3 + 1 )) $4"; sleep 2; }
adb shell input swipe 640 400 640 400 1300; sleep 20; adb shell input keyevent HOME; sleep 3; adb shell appops set $P GET_USAGE_STATS allow
adb root >/dev/null; sleep 4; adb wait-for-device; adb shell cmd role add-role-holder --user 0 android.app.role.HOME $P; adb shell cmd package set-home-activity $P/.MainActivity >/dev/null; sleep 2; adb shell am force-stop com.android.launcher3; sleep 4; adb shell input keyevent HOME; sleep 4
press Tetapan 0 3; press Personalisasi 0 2; press "Skrin Utama" 0 3; shot page0 0; press "Home Normal" 0 7; shot page1 0; for z in 1 2 3 4; do look; grep -q "Pustaka App\|Cari app\|Siap" /tmp/u.xml && [ -z "$(pos 'Pilihan Home')" ] && break; adb shell input keyevent BACK; sleep 1; done; sleep 2; shot home1 0
look; grep -o 'content-desc="[^"]*"' /tmp/u.xml | sort | uniq -c | head -60 | sed 's/^/LQ note seen /'
for k in 1 2 3; do adb shell input swipe 1100 400 200 400 200; sleep 2; shot pg$k 0; done; look; xy=$(pos "Dari A hingga Z"); [ -n "$xy" ] && { adb shell input tap $xy; sleep 2; shot az 0; adb shell input keyevent BACK; sleep 1; }
adb shell input keyevent HOME; sleep 3; there "Contacts" "Home key leads to the first page"
look; A=$(pos Contacts); B=$(pos Clock); film fd 16; drag $A $B 1.2; sleep 1; shot folder1 0; look; C=$(pos "Folder"); echo "LQ note folder at $C"; [ -n "$C" ] && adb shell input tap $C; sleep 2; shot folder2 0; wait; film2 fd; adb shell input keyevent BACK; sleep 1; adb shell input keyevent BACK; sleep 2; shot after 0
look; A=$(pos Calendar); D=$(pos Cinematic); film dd 12; drag $A $D 1; shot dock1 0; wait; film2 dd; gone "Siap" "still arranging after a drag, so Done is there"; adb shell input keyevent HOME; sleep 2; gone "Siap" "Home ends arranging"
look; A=$(pos Camera); [ -n "$A" ] && { adb shell input swipe $A $A 900; sleep 1; shot menu 0; press "Buang dari Home" 0 2; gone "Camera" "taken off Home"; }
shot home2 0; press Cinematic 0 5; shot cine 0; there "Filem" "Cinematic opens"; adb shell input keyevent HOME; sleep 3; there "Cinematic" "Home key leads back to Normal"
adb shell input swipe 1000 5 1000 500 400; sleep 3; shot cc 0; adb shell input keyevent BACK; sleep 2; adb shell input swipe 900 250 900 600 250; sleep 3; shot search 0; adb shell input keyevent BACK; sleep 1; adb shell input keyevent BACK; sleep 1
adb shell am force-stop $P; sleep 2; T=$(date +%s%N); adb shell am start -W -n $P/.MainActivity | grep -E "TotalTime|LaunchState" | sed 's/^/LQ note start /'; sleep 6; shot start 0; there "Cinematic" "still Normal after a restart, without a film"; there "Folder" "the folder was kept"
up2(){ adb shell wm size $2; adb shell wm density $3; sleep 8; adb shell input keyevent HOME; sleep 5; W=${2%x*}; H=${2#*x}; shot $1_1 0; for k in 2 3 4; do adb shell input swipe $((W*8/10)) $((H*6/10)) $((W/10)) $((H*6/10)) 180; sleep 2; shot $1_$k 0; done; adb shell input keyevent HOME; sleep 2; look; xy=$(pos Folder); [ -n "$xy" ] && adb shell input tap $xy; sleep 2; shot $1_f 0; adb shell input keyevent BACK; sleep 1; }
up2 tab 800x1280 160; up2 tel 1080x2340 420; up2 kecil 720x1560 320
adb logcat -b crash -d | grep -A8 "Process: $P" | cut -c1-240 | head -20 | sed 's/^/LQ CRASH /'
elif [ "$FOCUS" = v9q ]; then
film2(){ adb exec-out cat /sdcard/$1.mp4 > /tmp/v.mp4; base64 -w 60000 /tmp/v.mp4 | nl -ba | while read n d; do echo "VID a${API}_$1 $n $d"; done; }
film(){ adb shell "screenrecord --size 960x600 --bit-rate 4000000 --time-limit $2 /sdcard/$1.mp4" & sleep 1; }
seek3(){ for z in 1 2 3 4 5 6 7 8; do look; xy=$(pos "$1"); [ -n "$xy" ] && { sleep 1; adb shell input tap $xy; sleep 2; return; }; adb shell input swipe 150 650 150 300 450; sleep 2; done; echo "LQ MISSING $1"; }
there(){ look; [ -n "$(pos "$1")" ]; say $? "$2"; }
gone(){ look; [ -z "$(pos "$1")" ]; say $? "$2"; }
# Holds at the first name, moves to the second place and lets go there
drag(){ adb shell "input motionevent DOWN $1 $2; sleep .7; for k in 1 2 3 4 5 6 7 8; do input motionevent MOVE \$(( $1 + ($3-$1)*k/8 )) \$(( $2 + ($4-$2)*k/8 )); done; sleep $5; input motionevent MOVE $(( $3 + 1 )) $4; sleep .3; input motionevent UP $(( $3 + 1 )) $4"; sleep 2; }
adb shell input swipe 640 400 640 400 1300; sleep 20; adb shell input keyevent HOME; sleep 3; adb shell appops set $P GET_USAGE_STATS allow
adb root >/dev/null; sleep 4; adb wait-for-device; adb shell cmd role add-role-holder --user 0 android.app.role.HOME $P; adb shell cmd package set-home-activity $P/.MainActivity >/dev/null; sleep 2; adb shell am force-stop com.android.launcher3; sleep 4; adb shell input keyevent HOME; sleep 4
press Tetapan 0 3; press Personalisasi 0 2; press "Skrin Utama" 0 3; shot page0 0; press "Home Normal" 0 7; shot page1 0; for z in 1 2 3 4; do look; grep -q "Pustaka App\|Cari app\|Siap" /tmp/u.xml && [ -z "$(pos 'Pilihan Home')" ] && break; adb shell input keyevent BACK; sleep 1; done; sleep 2; shot home1 0
look; A=$(pos Contacts); B=$(pos Clock); film fd 16; drag $A $B 1.2; sleep 1; shot folder1 0; look; C=$(pos "Folder"); echo "LQ note folder at $C"; [ -n "$C" ] && adb shell input tap $C; sleep 2; shot folder2 0; wait; film2 fd; adb shell input keyevent BACK; sleep 1; adb shell input keyevent BACK; sleep 2; shot after 0
up2(){ adb shell wm size $2; adb shell wm density $3; sleep 8; adb shell input keyevent HOME; sleep 5; W=${2%x*}; H=${2#*x}; shot $1_1 0; for k in 2 3 4; do adb shell input swipe $((W*8/10)) $((H*6/10)) $((W/10)) $((H*6/10)) 180; sleep 2; shot $1_$k 0; done; adb shell input keyevent HOME; sleep 2; look; xy=$(pos Folder); [ -n "$xy" ] && adb shell input tap $xy; sleep 2; shot $1_f 0; adb shell input keyevent BACK; sleep 1; }
up2 tab 800x1280 160; up2 tel 1080x2340 420; up2 kecil 720x1560 320
adb logcat -b crash -d | grep -A8 "Process: $P" | cut -c1-240 | head -20 | sed 's/^/LQ CRASH /'
elif [ "$FOCUS" = v9pair ]; then
seek4(){ for z in 1 2 3 4 5 6 7 8 9 10 11 12; do look; xy=$(pos "$1"); [ -n "$xy" ] && { sleep 1; adb shell input tap $xy; sleep 2; return; }; adb shell input swipe ${2:-150} 650 ${2:-150} 300 450; sleep 2; done; echo "LQ MISSING $1"; }
alive(){ adb shell pidof $P >/dev/null && echo "LQ note alive $1" || echo "LQ FAIL gone $1"; }
adb shell input swipe 640 400 640 400 1300; sleep 20; adb shell input keyevent HOME; sleep 3
theme(){ if [ -n "$DESK" ]; then adb shell input tap ${DESK} 768; sleep 3; else press Tetapan 0 3; fi; seek4 "Tema OS" 200; press "$1" 0 6; adb shell input keyevent HOME; sleep 4; }
seek5(){ for z in 1 2 3 4 5 6 7 8 9; do look; xy=$(pos "$1"); [ -n "$xy" ] && { sleep 1; adb shell input tap $xy; sleep 2; return; }; adb shell input swipe 900 640 900 330 450; sleep 2; done; echo "LQ MISSING $1"; }
adb shell cmd notification post -t "Aiman" satu "Jadi tak" >/dev/null
theme "One UI 8"; press Tetapan 0 3; seek4 "Home Normal atau Cinematic" 200; press "Home Normal" 0 4; seek5 "Widget bertindan"; sleep 1; seek5 "Pasangan app dan pintasan"; look; echo "LQ note $(pos Contacts 0) $(pos Contacts 1) $(pos Contacts 2) $(pos Contacts 3)"; [ -z "$(pos "Pilih satu app dalam setiap baris")" ] && adb shell input swipe 900 300 900 640 450; sleep 1; look; python3 - > /tmp/two <<'PY'
import re
r=[]
for n in re.findall(r'<node[^>]*>',open('/tmp/u.xml',errors='ignore').read()):
    m=re.search(r'content-desc="(Contacts|Calendar)"',n)
    if m: a=list(map(int,re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',n).groups())); r.append((m[1],(a[0]+a[2])//2,(a[1]+a[3])//2))
c=[x for x in r if x[0]=='Contacts']; k=[x for x in r if x[0]=='Calendar']
print(*c[0][1:]); print(*k[-1][1:])
PY
while read -r xy <&3; do adb shell input tap $xy; sleep 1; done 3< /tmp/two; shot p1 0; press "Contacts . Calendar" 0 2; shot p2 0; adb shell input keyevent HOME; sleep 4; shot p3 0; press "Contacts . Calendar" 0 6; shot p4 0; adb shell dumpsys activity activities | grep -E "ResumedActivity|mode=split|windowingMode=multi" | cut -c1-140 | sort -u | head -8 | sed "s/^/LQ note /"; adb shell input keyevent HOME; sleep 4
adb shell settings put secure enabled_accessibility_services $P/$P.EdgeGuard; adb shell settings put secure accessibility_enabled 1; sleep 5; press "Contacts . Calendar" 0 8; shot p5 0; adb shell dumpsys activity activities | grep -E "ResumedActivity|mode=split|windowingMode=multi" | cut -c1-140 | sort -u | head -8 | sed "s/^/LQ note /"; alive pair; adb shell input keyevent HOME; sleep 5; shot p6 0; alive end
adb logcat -b crash -d | grep -A8 "Process: $P" | cut -c1-240 | head -20 | sed 's/^/LQ CRASH /'
elif [ "$FOCUS" = v9kaca ]; then
seek4(){ for z in 1 2 3 4 5 6 7 8 9 10 11 12; do look; xy=$(pos "$1"); [ -n "$xy" ] && { sleep 1; adb shell input tap $xy; sleep 2; return; }; adb shell input swipe ${2:-150} 650 ${2:-150} 300 450; sleep 2; done; echo "LQ MISSING $1"; }
alive(){ adb shell pidof $P >/dev/null && echo "LQ note alive $1" || echo "LQ FAIL gone $1"; }
adb shell input swipe 640 400 640 400 1300; sleep 20; adb shell input keyevent HOME; sleep 3
theme(){ if [ -n "$DESK" ]; then adb shell input tap ${DESK} 768; sleep 3; else press Tetapan 0 3; fi; seek4 "Tema OS" 200; press "$1" 0 6; adb shell input keyevent HOME; sleep 4; }
seek5(){ for z in 1 2 3 4 5 6 7 8 9; do look; xy=$(pos "$1"); [ -n "$xy" ] && { sleep 1; adb shell input tap $xy; sleep 2; return; }; adb shell input swipe 900 640 900 330 450; sleep 2; done; echo "LQ MISSING $1"; }
adb shell cmd notification post -t "Aiman" satu "Jadi tak" >/dev/null
theme "One UI 8"; press Tetapan 0 3; seek4 "Home Normal atau Cinematic" 200; press "Home Normal" 0 4; adb shell input keyevent HOME; sleep 3; theme "iOS 27"
full(){ adb exec-out screencap -p > /tmp/s.png; convert /tmp/s.png -quality 88 /tmp/s.jpg; echo "SHOT a${API}_$1 $(base64 -w0 /tmp/s.jpg)"; }
full k1; sleep 25; full k2; adb shell input motionevent DOWN 1000 560; for x in 960 900 840 780 720; do adb shell input motionevent MOVE $x 560; done; full k3; adb shell input motionevent UP 720 560; full k4; sleep 3; full k5
rec leret 4 & sleep 1; adb shell input swipe 1000 560 300 560 250; sleep 1; adb shell input swipe 300 560 1000 560 250; wait; cost diam 6; adb shell dumpsys gfxinfo $P reset >/dev/null; for k in 1 2 3; do adb shell input swipe 1000 560 300 560 250; sleep 1; adb shell input swipe 300 560 1000 560 250; sleep 1; done; adb shell dumpsys gfxinfo $P | grep -E "Total frames|50th|90th" | sed 's/^/LQ note leret /'; alive end
adb logcat -b crash -d | grep -A8 "Process: $P" | cut -c1-240 | head -20 | sed 's/^/LQ CRASH /'
elif [ "$FOCUS" = v9luar ]; then
seek4(){ for z in 1 2 3 4 5 6 7 8 9 10 11 12; do look; xy=$(pos "$1"); [ -n "$xy" ] && { sleep 1; adb shell input tap $xy; sleep 2; return; }; adb shell input swipe ${2:-150} 650 ${2:-150} 300 450; sleep 2; done; echo "LQ MISSING $1"; }
alive(){ adb shell pidof $P >/dev/null && echo "LQ note alive $1" || echo "LQ FAIL gone $1"; }
adb shell input swipe 640 400 640 400 1300; sleep 20; adb shell input keyevent HOME; sleep 3
theme(){ if [ -n "$DESK" ]; then adb shell input tap ${DESK} 768; sleep 3; else press Tetapan 0 3; fi; seek4 "Tema OS" 200; press "$1" 0 6; adb shell input keyevent HOME; sleep 4; }
seek5(){ for z in 1 2 3 4 5 6 7 8 9; do look; xy=$(pos "$1"); [ -n "$xy" ] && { sleep 1; adb shell input tap $xy; sleep 2; return; }; adb shell input swipe 900 640 900 330 450; sleep 2; done; echo "LQ MISSING $1"; }
adb shell cmd notification post -t "Aiman" satu "Jadi tak" >/dev/null
adb shell settings put secure enabled_accessibility_services $P/$P.EdgeGuard; adb shell settings put secure accessibility_enabled 1; sleep 6
who(){ adb shell dumpsys activity activities | grep -m1 -E "mResumedActivity|ResumedActivity" | sed "s/^ */LQ note $1 /"; }
adb shell cmd notification post -t "Aiman" satu "Jadi tak" >/dev/null
adb shell am start -a android.settings.SETTINGS >/dev/null; sleep 5; who app; shot app 0
adb shell input swipe 1100 4 1100 360 260; sleep 3; who kanan; shot kanan_ori 0; adb shell input tap 1105 245; sleep 2; shot kanan_tekan 0; adb shell input keyevent BACK; sleep 3; who balik; shot balik 0
adb shell input swipe 150 4 150 360 260; sleep 3; who kiri; shot kiri_ori 0; adb shell input keyevent BACK; sleep 2; who balik2
adb shell input swipe 1100 4 1100 30 200; sleep 2; who sikit; shot sikit 0
adb shell input motionevent DOWN 1100 4; for y in 30 60 90 120 150; do adb shell input motionevent MOVE 1100 $y; done; shot jari 0; adb shell input motionevent UP 1100 150; sleep 2; shot jari2 0; adb shell input keyevent BACK; sleep 2; shot tutup 0
for w in "iOS 27:ios" "Nothing OS:not" "One UI 8:one"; do adb shell input keyevent HOME; sleep 4; theme "${w%%:*}"; adb shell am start -a android.settings.SETTINGS >/dev/null; sleep 4; adb shell input swipe 1100 4 1100 360 260; sleep 3; shot kanan_${w##*:} 0; adb shell input keyevent BACK; sleep 2; adb shell input swipe 150 4 150 360 260; sleep 3; shot kiri_${w##*:} 0; adb shell input keyevent BACK; sleep 2; who ${w##*:}; done
adb shell input swipe 1100 4 1100 360 260; sleep 3; look; xy=$(pos "Tetapan|Settings" 0); echo "LQ note tetapan $xy"; [ -n "$xy" ] && adb shell input tap $xy; sleep 5; who ketetapan; shot ketetapan 0; adb shell input keyevent HOME; sleep 4; adb shell input swipe 1100 4 1100 360 260; sleep 3; shot rumah 0; who rumah; adb shell input keyevent BACK; sleep 2; alive luar
adb shell am start -a android.settings.SETTINGS >/dev/null; sleep 3; adb shell am force-stop $P 2>/dev/null; sleep 1; adb shell settings put secure accessibility_enabled 0; adb shell settings put secure enabled_accessibility_services $P/$P.EdgeGuard; adb shell settings put secure accessibility_enabled 1; sleep 7; adb shell input swipe 1100 4 1100 360 260; sleep 5; who sejuk; shot sejuk 0; adb shell input keyevent BACK; sleep 2
adb shell input keyevent 26; sleep 3; adb shell input keyevent 26; sleep 3; adb shell input swipe 1100 4 1100 360 260; sleep 2; who kunci; adb shell wm dismiss-keyguard; sleep 3; adb shell input swipe 1100 4 1100 360 260; sleep 3; who buka; alive end
adb logcat -b crash -d | grep -A12 "Process: $P" | cut -c1-240 | head -40 | sed 's/^/LQ CRASH /'
elif [ "$FOCUS" = v9rec ]; then
D=/data/data/$P/files/datastore/settings.preferences_pb
adb root >/dev/null; sleep 5; adb wait-for-device; adb shell cmd role add-role-holder android.app.role.HOME $P; adb shell svc power stayon false; adb shell settings put system screen_off_timeout 1800000
guard(){ adb shell settings put secure enabled_accessibility_services $P/$P.EdgeGuard; adb shell settings put secure accessibility_enabled 1; sleep 3; echo "LQ note guard $(adb shell dumpsys accessibility | grep -c "Service\[label=.*Cinematic")"; }
st(){ adb shell am force-stop $P; sleep 1; adb pull $D /tmp/s.pb >/dev/null; python3 .github/test/st.py /tmp/s.pb "$@"; adb push /tmp/s.pb /data/local/tmp/s.pb >/dev/null; adb shell "cat /data/local/tmp/s.pb > $D"; adb shell am start -W -n $P/.MainActivity >/dev/null; sleep 9; adb shell input tap 640 400; sleep 3; adb shell input keyevent HOME; sleep 3; guard; }
page(){ adb shell am start -a $P.PAGE -n $P/.MainActivity --es page $1 >/dev/null; sleep 4; }
away(){ adb shell am start -a android.settings.SETTINGS >/dev/null; sleep 4; }
alive(){ adb shell pidof $P >/dev/null && echo "LQ note alive $1" || echo "LQ FAIL gone $1"; }
home(){ adb shell input keyevent HOME; sleep 3; }
over(){ echo "LQ note over $1 $(adb shell dumpsys window windows | grep -E "Window #|mAttrs|isVisible" | grep -B1 -A1 -iE "2032|ACCESSIBILITY_OVERLAY" | tr '\n' ' ' | cut -c1-600)"; }
G='frost=1\nskin='; N='on=1'
adb shell dumpsys battery unplug; adb shell dumpsys battery set level 61
st "normal_home=on=0" "liquid_glass=${G}cinematic_original"
adb shell appops set $P GET_USAGE_STATS allow; pic(){ adb exec-out cat /sdcard/$1.png > /tmp/s.png; convert /tmp/s.png -resize 900x -quality 60 /tmp/s.jpg; echo "SHOT a${API}_$2 $(base64 -w0 /tmp/s.jpg)"; }
for r in 1 2 3; do away; adb shell "input keyevent 187; screencap -p /sdcard/q1.png; sleep 0.2; screencap -p /sdcard/q2.png; sleep 0.4; screencap -p /sdcard/q3.png; sleep 0.5; screencap -p /sdcard/q4.png"; sleep 2; shot rec${r}_akhir 0; for q in 1 2 3 4; do pic q$q rec${r}_$q; done; adb shell input keyevent BACK; sleep 2; shot rec${r}_balik 0; done
away; home; shot rumah 0; away; adb shell input swipe 1100 4 1100 360 260; sleep 3; shot panel 0; alive rec
adb logcat -b crash -d | grep -A12 "Process: $P" | cut -c1-240 | head -60 | sed 's/^/LQ CRASH /'; adb logcat -d | grep -E "CinematicOS *:" | tail -60 | cut -c1-200 | sed 's/^/LQ log /'
elif [ "$FOCUS" = v9buka ]; then
D=/data/data/$P/files/datastore/settings.preferences_pb
adb root >/dev/null; sleep 5; adb wait-for-device; adb shell cmd role add-role-holder android.app.role.HOME $P; adb shell svc power stayon false; adb shell settings put system screen_off_timeout 1800000
guard(){ adb shell settings put secure enabled_accessibility_services $P/$P.EdgeGuard; adb shell settings put secure accessibility_enabled 1; sleep 3; echo "LQ note guard $(adb shell dumpsys accessibility | grep -c "Service\[label=.*Cinematic")"; }
st(){ adb shell am force-stop $P; sleep 1; adb pull $D /tmp/s.pb >/dev/null; python3 .github/test/st.py /tmp/s.pb "$@"; adb push /tmp/s.pb /data/local/tmp/s.pb >/dev/null; adb shell "cat /data/local/tmp/s.pb > $D"; adb shell am start -W -n $P/.MainActivity >/dev/null; sleep 9; adb shell input tap 640 400; sleep 3; adb shell input keyevent HOME; sleep 3; guard; }
page(){ adb shell am start -a $P.PAGE -n $P/.MainActivity --es page $1 >/dev/null; sleep 4; }
away(){ adb shell am start -a android.settings.SETTINGS >/dev/null; sleep 4; }
alive(){ adb shell pidof $P >/dev/null && echo "LQ note alive $1" || echo "LQ FAIL gone $1"; }
home(){ adb shell input keyevent HOME; sleep 3; }
over(){ echo "LQ note over $1 $(adb shell dumpsys window windows | grep -E "Window #|mAttrs|isVisible" | grep -B1 -A1 -iE "2032|ACCESSIBILITY_OVERLAY" | tr '\n' ' ' | cut -c1-600)"; }
G='frost=1\nskin='; N='on=1'
adb shell dumpsys battery unplug; adb shell dumpsys battery set level 61
st "normal_home=on=0" "liquid_glass=${G}cinematic_original"
enter9(){ adb shell input swipe 640 400 640 400 1500; sleep 4; adb shell input keyevent HOME; sleep 3; }
word(){ adb shell input text "$(echo "$1" | sed 's/ /%s/g')"; sleep 1; adb shell input keyevent 66; }
ask9(){ adb shell input keyevent HOME; sleep 2; adb shell input tap ${BX:-640} ${BY:-740}; sleep 2; adb shell input tap 600 750; sleep 2; word "$2"; sleep 2; adb shell input keyevent 111; sleep 1; shot $1 0; }
pic(){ adb exec-out cat /sdcard/$1.png > /tmp/s.png; convert /tmp/s.png -resize 900x -quality 60 /tmp/s.jpg; echo "SHOT a${API}_$2 $(base64 -w0 /tmp/s.jpg)"; }
adb shell appops set $P GET_USAGE_STATS allow
guard(){ :; }; adb shell settings put secure enabled_accessibility_services '""'
wel(){ st "normal_home=on=0" "$1" "$2"; enter9; page opening; for q in 1 2 3 4; do look; grep -q 'Main welcome back' /tmp/u.xml && break; adb shell input swipe 900 650 900 250 300; sleep 1; done; press9 'Main welcome back'; sleep 2; shot $3 0; }
press9(){ xy=$(python3 -c "
import re
for n in re.findall(r'<node[^>]*>',open('/tmp/u.xml',errors='ignore').read()):
    if '$1' in n:
        a=list(map(int,re.search(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]',n).groups())); print((a[0]+a[2])//2,(a[1]+a[3])//2); break"); echo "LQ note press $1 $xy"; adb shell input tap $xy; }
L='themed=1;on=1\nclock='; W="liquid_glass=${G}cinematic_original"
wel "$W" "lock_screen=${L}STACKED;font=Montserrat;weight=700;place=1" w_dua; adb shell input swipe 640 640 640 640 1500; sleep 1; shot w_lepas 0; sleep 4; shot w_masuk 0
wel "$W" "lock_screen=${L}DIGITAL;place=1" w_biasa; wel "$W" "lock_screen=${L}FOUR;size=130;place=1" w_empat; wel "$W" "lock_screen=${L}STACKED;size=150;place=1" w_besar; wel "$W" "lock_screen=${L}STACKED;place=4" w_tengah; wel "$W" "lock_screen=${L}DIGITAL;place=6" w_bawah
wel "liquid_glass=${G}ios_27" "lock_screen=${L}STACKED;place=1" w_ios
adb shell wm size 800x1280; wel "$W" "lock_screen=${L}STACKED;place=1" w_tegak; alive w
adb logcat -b crash -d | grep -A12 "Process: $P" | cut -c1-240 | head -60 | sed 's/^/LQ CRASH /'; adb logcat -d | grep -E "CinematicOS *:" | tail -60 | cut -c1-200 | sed 's/^/LQ log /'
elif [ "$FOCUS" = v9suara ]; then
D=/data/data/$P/files/datastore/settings.preferences_pb
adb root >/dev/null; sleep 5; adb wait-for-device; adb shell cmd role add-role-holder android.app.role.HOME $P; adb shell svc power stayon false; adb shell settings put system screen_off_timeout 1800000
guard(){ adb shell settings put secure enabled_accessibility_services $P/$P.EdgeGuard; adb shell settings put secure accessibility_enabled 1; sleep 3; echo "LQ note guard $(adb shell dumpsys accessibility | grep -c "Service\[label=.*Cinematic")"; }
st(){ adb shell am force-stop $P; sleep 1; adb pull $D /tmp/s.pb >/dev/null; python3 .github/test/st.py /tmp/s.pb "$@"; adb push /tmp/s.pb /data/local/tmp/s.pb >/dev/null; adb shell "cat /data/local/tmp/s.pb > $D"; adb shell am start -W -n $P/.MainActivity >/dev/null; sleep 9; adb shell input tap 640 400; sleep 3; adb shell input keyevent HOME; sleep 3; guard; }
page(){ adb shell am start -a $P.PAGE -n $P/.MainActivity --es page $1 >/dev/null; sleep 4; }
away(){ adb shell am start -a android.settings.SETTINGS >/dev/null; sleep 4; }
alive(){ adb shell pidof $P >/dev/null && echo "LQ note alive $1" || echo "LQ FAIL gone $1"; }
home(){ adb shell input keyevent HOME; sleep 3; }
over(){ echo "LQ note over $1 $(adb shell dumpsys window windows | grep -E "Window #|mAttrs|isVisible" | grep -B1 -A1 -iE "2032|ACCESSIBILITY_OVERLAY" | tr '\n' ' ' | cut -c1-600)"; }
G='frost=1\nskin='; N='on=1'
adb shell dumpsys battery unplug; adb shell dumpsys battery set level 61
st "normal_home=on=0" "liquid_glass=${G}cinematic_original"
enter9(){ adb shell input swipe 640 400 640 400 1500; sleep 4; adb shell input keyevent HOME; sleep 3; }
word(){ adb shell input text "$(echo "$1" | sed 's/ /%s/g')"; sleep 1; adb shell input keyevent 66; }
ask9(){ adb shell input keyevent HOME; sleep 2; adb shell input tap ${BX:-640} ${BY:-740}; sleep 2; adb shell input tap 600 750; sleep 2; word "$2"; sleep 2; adb shell input keyevent 111; sleep 1; shot $1 0; }
pic(){ adb exec-out cat /sdcard/$1.png > /tmp/s.png; convert /tmp/s.png -resize 900x -quality 60 /tmp/s.jpg; echo "SHOT a${API}_$2 $(base64 -w0 /tmp/s.jpg)"; }
adb shell appops set $P GET_USAGE_STATS allow
adb shell pm grant $P android.permission.RECORD_AUDIO
hear(){ adb push /tmp/say/$1.wav /data/local/tmp/v.wav >/dev/null; U=$(adb shell stat -c %u /data/data/$P | tr -d '\r'); adb shell "cp /data/local/tmp/v.wav /data/data/$P/cache/zane.wav; chown $U:$U /data/data/$P/cache/zane.wav; restorecon /data/data/$P/cache/zane.wav"; }
Q="normal_home=on=0"; W="liquid_glass=${G}cinematic_original"; mem(){ echo "LQ note memory $1 $(adb shell dumpsys meminfo $P | grep -m1 'TOTAL PSS' | tr -s ' ') cpu $(adb shell top -b -n 1 -d 5 | grep cinematic | head -1 | tr -s ' ' | cut -c1-120)"; }
st "$Q" "$W"; enter9; adb shell input tap 640 740; sleep 2; adb shell input tap 985 750; sleep 2; shot s_tanya 0; adb shell input keyevent BACK; sleep 1
st "$Q" "$W" "zane=e\t1\nc\t0"; enter9; for k in b d; do hear $k; adb shell input tap 640 740; sleep 1; shot s_${k}0 0; sleep 7; shot s_$k 0; adb shell input keyevent HOME; sleep 14; done; mem tekan
st "$Q" "$W" "zane=e\t1\nc\t1\nn\tkau"
for k in a c f e; do adb shell am force-stop $P; sleep 1; hear $k; adb logcat -c; adb shell am start -W -n $P/.MainActivity >/dev/null; sleep 9; adb shell input swipe 640 400 640 400 1500; sleep 9; shot n_${k}1 0; sleep 4; shot n_${k}2 0; sleep 14; done; mem panggil; sleep 5; mem panggil2
adb shell am start -a android.settings.SETTINGS >/dev/null; sleep 4; echo "LQ note mic away $(adb shell dumpsys audio | grep -A12 -i 'RecordActivityMonitor' | tr '\n' ' ' | cut -c1-400)"; home
st "$Q" "$W" "zane=e\t0\nv\tlewis"; enter9; adb shell input tap 640 740; sleep 3; for x in "aircond%s23" "bateri%sberapa" "pukul%sberapa" "tema%snothing" "buka%scalendar"; do adb shell input tap 600 750; sleep 1; adb shell input text $x; sleep 1; adb shell input keyevent 66; sleep 5; done; shot p_kalendar 0; home
page zane; shot s_tetapan 0; adb shell input swipe 900 650 900 300 300; sleep 2; shot s_tetapan2 0; alive s; adb logcat -d | grep -i "zane says\|zane voice\|CinematicOS: listening" | tail -12 | cut -c1-220 | sed 's/^/LQ note /'
adb logcat -b crash -d | grep -A12 "Process: $P" | cut -c1-240 | head -60 | sed 's/^/LQ CRASH /'; adb logcat -d | grep -E "CinematicOS *:" | tail -60 | cut -c1-200 | sed 's/^/LQ log /'
elif [ "$FOCUS" = v9zane ]; then
D=/data/data/$P/files/datastore/settings.preferences_pb
adb root >/dev/null; sleep 5; adb wait-for-device; adb shell cmd role add-role-holder android.app.role.HOME $P; adb shell svc power stayon false; adb shell settings put system screen_off_timeout 1800000
guard(){ adb shell settings put secure enabled_accessibility_services $P/$P.EdgeGuard; adb shell settings put secure accessibility_enabled 1; sleep 3; echo "LQ note guard $(adb shell dumpsys accessibility | grep -c "Service\[label=.*Cinematic")"; }
st(){ adb shell am force-stop $P; sleep 1; adb pull $D /tmp/s.pb >/dev/null; python3 .github/test/st.py /tmp/s.pb "$@"; adb push /tmp/s.pb /data/local/tmp/s.pb >/dev/null; adb shell "cat /data/local/tmp/s.pb > $D"; adb shell am start -W -n $P/.MainActivity >/dev/null; sleep 9; adb shell input tap 640 400; sleep 3; adb shell input keyevent HOME; sleep 3; guard; }
page(){ adb shell am start -a $P.PAGE -n $P/.MainActivity --es page $1 >/dev/null; sleep 4; }
away(){ adb shell am start -a android.settings.SETTINGS >/dev/null; sleep 4; }
alive(){ adb shell pidof $P >/dev/null && echo "LQ note alive $1" || echo "LQ FAIL gone $1"; }
home(){ adb shell input keyevent HOME; sleep 3; }
over(){ echo "LQ note over $1 $(adb shell dumpsys window windows | grep -E "Window #|mAttrs|isVisible" | grep -B1 -A1 -iE "2032|ACCESSIBILITY_OVERLAY" | tr '\n' ' ' | cut -c1-600)"; }
G='frost=1\nskin='; N='on=1'
adb shell dumpsys battery unplug; adb shell dumpsys battery set level 61
st "normal_home=on=0" "liquid_glass=${G}cinematic_original"
enter9(){ adb shell input swipe 640 400 640 400 1500; sleep 4; adb shell input keyevent HOME; sleep 3; }
word(){ adb shell input text "$(echo "$1" | sed 's/ /%s/g')"; sleep 1; adb shell input keyevent 66; }
ask9(){ adb shell input keyevent HOME; sleep 2; adb shell input tap ${BX:-640} ${BY:-740}; sleep 2; adb shell input tap 600 750; sleep 2; word "$2"; sleep 2; adb shell input keyevent 111; sleep 1; shot $1 0; }
pic(){ adb exec-out cat /sdcard/$1.png > /tmp/s.png; convert /tmp/s.png -resize 900x -quality 60 /tmp/s.jpg; echo "SHOT a${API}_$2 $(base64 -w0 /tmp/s.jpg)"; }
adb shell appops set $P GET_USAGE_STATS allow
T=$(adb shell getevent -pl 2>/dev/null | tr -d '\r' | awk '/add device/{d=$NF} /name:.*multi_touch_1"/{print d; exit}'); echo "LQ note touch $T"; adb shell getevent -pl $T | tr -d '\r' | sed 's/^/LQ note /' | head -30
ev(){ adb shell "for a in $*; do sendevent $T \$(echo \$a | tr _ ' '); done"; }
one(){ ev 3_47_0 3_57_11 3_53_$1 3_54_$2 3_58_1024 3_48_30 0_0_0; sleep 0.1; ev 3_47_0 3_58_0 3_57_4294967295 0_0_0; sleep 2; }
two(){ ev 3_47_0 3_57_11 3_53_$1 3_54_$2 3_58_1024 3_48_30 3_47_1 3_57_12 3_53_$3 3_54_$4 3_58_1024 3_48_30 0_0_0; sleep 0.4; echo "LQ note down $(adb shell dumpsys input | grep -iE 'pointerCount|TouchingPointers|touching' | head -4 | tr '\n' ' ' | cut -c1-300)"; sleep 1; ev 3_47_0 3_58_0 3_57_4294967295 3_47_1 3_58_0 3_57_4294967295 0_0_0; sleep 2; }
enter9; one 16384 30300; shot x_satu 0; home; sleep 1; two 13000 13000 19000 13000; shot x_dua 0; sleep 13; adb shell input tap 1158 35; sleep 3; adb shell input text zane; sleep 2; shot x_cari 0; adb shell input keyevent BACK; adb shell input keyevent BACK
st "normal_home=on=1" "liquid_glass=${G}cinematic_original"; enter9; home; home; two 13000 25000 19000 25000; shot x_normal 0; adb shell input text "bateri%sberapa"; adb shell input tap 985 750; sleep 2; shot x_normal2 0; alive x
adb logcat -b crash -d | grep -A12 "Process: $P" | cut -c1-240 | head -60 | sed 's/^/LQ CRASH /'; adb logcat -d | grep -E "CinematicOS *:" | tail -60 | cut -c1-200 | sed 's/^/LQ log /'
elif [ "$FOCUS" = v9tetap ]; then
D=/data/data/$P/files/datastore/settings.preferences_pb
adb root >/dev/null; sleep 5; adb wait-for-device; adb shell cmd role add-role-holder android.app.role.HOME $P; adb shell svc power stayon false; adb shell settings put system screen_off_timeout 1800000
guard(){ adb shell settings put secure enabled_accessibility_services $P/$P.EdgeGuard; adb shell settings put secure accessibility_enabled 1; sleep 3; echo "LQ note guard $(adb shell dumpsys accessibility | grep -c "Service\[label=.*Cinematic")"; }
st(){ adb shell am force-stop $P; sleep 1; adb pull $D /tmp/s.pb >/dev/null; python3 .github/test/st.py /tmp/s.pb "$@"; adb push /tmp/s.pb /data/local/tmp/s.pb >/dev/null; adb shell "cat /data/local/tmp/s.pb > $D"; adb shell am start -W -n $P/.MainActivity >/dev/null; sleep 9; adb shell input tap 640 400; sleep 3; adb shell input keyevent HOME; sleep 3; guard; }
page(){ adb shell am start -a $P.PAGE -n $P/.MainActivity --es page $1 >/dev/null; sleep 4; }
away(){ adb shell am start -a android.settings.SETTINGS >/dev/null; sleep 4; }
alive(){ adb shell pidof $P >/dev/null && echo "LQ note alive $1" || echo "LQ FAIL gone $1"; }
home(){ adb shell input keyevent HOME; sleep 3; }
over(){ echo "LQ note over $1 $(adb shell dumpsys window windows | grep -E "Window #|mAttrs|isVisible" | grep -B1 -A1 -iE "2032|ACCESSIBILITY_OVERLAY" | tr '\n' ' ' | cut -c1-600)"; }
G='frost=1\nskin='; N='on=1'
adb shell dumpsys battery unplug; adb shell dumpsys battery set level 61
st "normal_home=on=0" "liquid_glass=${G}cinematic_original"
sh9(){ adb shell log -t CinematicOS "== $1 $(adb shell dumpsys statusbar | grep -m1 -i 'mExpandedVisible' | tr -d ' ')"; }
adb shell am start -a android.settings.SETTINGS >/dev/null; sleep 4; for r in 1 2 3 4; do sh9 a$r; adb shell input swipe 1100 4 1100 360 260; sleep 3; sh9 b$r; [ $r -lt 4 ] && shot k$r 0; adb shell input keyevent BACK; sleep 2; sh9 c$r; adb shell input swipe 150 4 150 360 260; sleep 3; sh9 d$r; [ $r -lt 4 ] && shot n$r 0; adb shell input keyevent BACK; sleep 2; sh9 e$r; done; shot set_akhir 0
adb shell am start -a android.settings.WIFI_SETTINGS >/dev/null; sleep 4; adb shell input swipe 150 4 150 360 200; sleep 3; sh9 wifi; shot wifi_kiri 0; adb shell input keyevent BACK; sleep 2; shot wifi 0; for w in 1 2; do adb shell input swipe 1100 4 1100 360 900; sleep 3; sh9 slow$w; adb shell input keyevent BACK; sleep 2; done; shot perlahan 0; alive bar
adb logcat -b crash -d | grep -A12 "Process: $P" | cut -c1-240 | head -60 | sed 's/^/LQ CRASH /'; adb logcat -d | grep -E "CinematicOS *:" | tail -60 | cut -c1-200 | sed 's/^/LQ log /'
elif [ "$FOCUS" = v9akhir ]; then
D=/data/data/$P/files/datastore/settings.preferences_pb
adb root >/dev/null; sleep 5; adb wait-for-device; adb shell cmd role add-role-holder android.app.role.HOME $P; adb shell svc power stayon false; adb shell settings put system screen_off_timeout 1800000
guard(){ adb shell settings put secure enabled_accessibility_services $P/$P.EdgeGuard; adb shell settings put secure accessibility_enabled 1; sleep 3; echo "LQ note guard $(adb shell dumpsys accessibility | grep -c "Service\[label=.*Cinematic")"; }
st(){ adb shell am force-stop $P; sleep 1; adb pull $D /tmp/s.pb >/dev/null; python3 .github/test/st.py /tmp/s.pb "$@"; adb push /tmp/s.pb /data/local/tmp/s.pb >/dev/null; adb shell "cat /data/local/tmp/s.pb > $D"; adb shell am start -W -n $P/.MainActivity >/dev/null; sleep 9; adb shell input tap 640 400; sleep 3; adb shell input keyevent HOME; sleep 3; guard; }
page(){ adb shell am start -a $P.PAGE -n $P/.MainActivity --es page $1 >/dev/null; sleep 4; }
away(){ adb shell am start -a android.settings.SETTINGS >/dev/null; sleep 4; }
alive(){ adb shell pidof $P >/dev/null && echo "LQ note alive $1" || echo "LQ FAIL gone $1"; }
home(){ adb shell input keyevent HOME; sleep 3; }
over(){ echo "LQ note over $1 $(adb shell dumpsys window windows | grep -E "Window #|mAttrs|isVisible" | grep -B1 -A1 -iE "2032|ACCESSIBILITY_OVERLAY" | tr '\n' ' ' | cut -c1-600)"; }
G='frost=1\nskin='; N='on=1'
adb shell dumpsys battery unplug; adb shell dumpsys battery set level 61
st "liquid_glass=${G}samsung_one_ui_8" "normal_home=$N"
pic(){ adb exec-out cat /sdcard/$1.png > /tmp/s.png; convert /tmp/s.png -resize 900x -quality 60 /tmp/s.jpg; echo "SHOT a${API}_$2 $(base64 -w0 /tmp/s.jpg)"; }
pow(){ echo "LQ note power $1 $(adb shell dumpsys power | grep -m1 mWakefulness=)"; }
adb shell dumpsys battery set ac 1; sleep 9; away; adb shell input tap 640 30; sleep 2; shot buka 0; adb shell input tap 1000 700; sleep 2; shot tutup 0; adb shell dumpsys battery unplug; sleep 1; home
adb shell input keyevent 223; sleep 5; pow mula; adb shell dumpsys battery set ac 1; sleep 5.5; pow gelang; adb shell screencap -p /sdcard/r1.png; pic r1 padam1; sleep 9; pow habis; adb shell dumpsys battery unplug; adb shell input keyevent 224; sleep 3; home; alive padam
adb shell locksettings set-pin 1234; adb shell input keyevent 223; sleep 8; adb shell dumpsys battery set ac 1; sleep 5.5; pow kunci; adb shell screencap -p /sdcard/r1.png; pic r1 kunci1; adb shell dumpsys battery unplug; sleep 4; pow cabut; adb shell input keyevent 224; sleep 2; adb shell input keyevent 82; sleep 2; adb shell input text 1234; adb shell input keyevent 66; sleep 3; adb shell locksettings clear --old 1234; home; alive kunci
for q in "cinematic_original ori" "samsung_one_ui_8 one" "ios_27 ios"; do set -- $q; st "normal_home=on=0" "liquid_glass=${G}$1"; page appearance; shot set_$2 0; adb shell input swipe 1100 4 1100 360 260; sleep 3; shot set_$2_kanan 0; adb shell input keyevent BACK; sleep 2; shot set_$2_balik 0; adb shell input swipe 150 4 150 360 260; sleep 3; shot set_$2_kiri 0; adb shell input keyevent BACK; alive set_$2; done
st "normal_home=on=0" "liquid_glass=${G}cinematic_original"; adb shell input tap 278 37; sleep 5; shot muz1 1; st "theme_kits=cinematic_original sg=2	sh=-29952"; adb shell input tap 278 37; sleep 5; shot muz2 1; st "theme_kits=samsung_one_ui_8 hu=-1489048	ca=30" "liquid_glass=${G}samsung_one_ui_8"; adb shell input tap 278 37; sleep 5; shot muz3 1; st "theme_kits=samsung_one_ui_8 hu=-1489048	sg=2	sh=-16711936" "liquid_glass=${G}nothing_os"; adb shell input tap 278 37; sleep 5; shot muz4 1; alive muzik
adb logcat -b crash -d | grep -A12 "Process: $P" | cut -c1-240 | head -60 | sed 's/^/LQ CRASH /'; adb logcat -d | grep -E "CinematicOS *:" | tail -60 | cut -c1-200 | sed 's/^/LQ log /'
elif [ "$FOCUS" = v9cas ]; then
D=/data/data/$P/files/datastore/settings.preferences_pb
adb root >/dev/null; sleep 5; adb wait-for-device; adb shell cmd role add-role-holder android.app.role.HOME $P; adb shell svc power stayon false; adb shell settings put system screen_off_timeout 1800000
guard(){ adb shell settings put secure enabled_accessibility_services $P/$P.EdgeGuard; adb shell settings put secure accessibility_enabled 1; sleep 3; echo "LQ note guard $(adb shell dumpsys accessibility | grep -c "Service\[label=.*Cinematic")"; }
st(){ adb shell am force-stop $P; sleep 1; adb pull $D /tmp/s.pb >/dev/null; python3 .github/test/st.py /tmp/s.pb "$@"; adb push /tmp/s.pb /data/local/tmp/s.pb >/dev/null; adb shell "cat /data/local/tmp/s.pb > $D"; adb shell am start -W -n $P/.MainActivity >/dev/null; sleep 9; adb shell input tap 640 400; sleep 3; adb shell input keyevent HOME; sleep 3; guard; }
page(){ adb shell am start -a $P.PAGE -n $P/.MainActivity --es page $1 >/dev/null; sleep 4; }
away(){ adb shell am start -a android.settings.SETTINGS >/dev/null; sleep 4; }
alive(){ adb shell pidof $P >/dev/null && echo "LQ note alive $1" || echo "LQ FAIL gone $1"; }
home(){ adb shell input keyevent HOME; sleep 3; }
over(){ echo "LQ note over $1 $(adb shell dumpsys window windows | grep -E "Window #|mAttrs|isVisible" | grep -B1 -A1 -iE "2032|ACCESSIBILITY_OVERLAY" | tr '\n' ' ' | cut -c1-600)"; }
G='frost=1\nskin='; N='on=1'
adb shell dumpsys battery unplug; adb shell dumpsys battery set level 61
st "liquid_glass=${G}samsung_one_ui_8" "normal_home=$N"; shot home1 0; page charge; shot cas_tetapan 0; adb shell input swipe 900 650 900 200 400; shot cas_tetapan2 1; home
adb shell dumpsys battery set ac 1; sleep 2; shot cas_home 0; away; over app; shot cas_app 0; adb shell input tap 640 34; sleep 2; shot cas_app2 0; adb shell input tap 1000 700; sleep 2; shot cas_app3 0; alive app
adb shell cmd notification post -t "Aiman" lima "Jadi tak malam ni" >/dev/null; sleep 2; shot nota_app 0; adb shell input swipe 1100 4 1100 360 260; sleep 2; shot panel_app 0; adb shell input keyevent BACK; sleep 2
home; adb shell dumpsys battery unplug; sleep 1; adb shell input keyevent 223; sleep 4; adb shell dumpsys battery set ac 1; sleep 4.6; adb shell screencap -p /sdcard/r1.png; sleep 1.5; adb shell screencap -p /sdcard/r2.png; sleep 6; adb shell screencap -p /sdcard/r3.png
pic(){ adb exec-out cat /sdcard/$1.png > /tmp/s.png; convert /tmp/s.png -resize 900x -quality 60 /tmp/s.jpg; echo "SHOT a${API}_$2 $(base64 -w0 /tmp/s.jpg)"; }; pic r1 padam1; pic r2 padam2; pic r3 padam3; echo "LQ note power $(adb shell dumpsys power | grep -m1 mWakefulness=)"
adb shell dumpsys battery unplug; adb shell locksettings set-pin 1234; adb shell input keyevent 223; sleep 3; adb shell input keyevent 224; sleep 3; adb shell dumpsys battery set ac 1; sleep 5; adb shell screencap -p /sdcard/r1.png; adb shell dumpsys battery unplug; sleep 0.3; adb shell screencap -p /sdcard/r2.png; sleep 2; adb shell screencap -p /sdcard/r3.png; pic r1 kunci1; pic r2 kunci2; pic r3 kunci3; over kunci
adb shell input keyevent 82; sleep 2; adb shell input text 1234; adb shell input keyevent 66; sleep 3; adb shell locksettings clear --old 1234; home; alive kunci
st "charge_look=1,2,-12609287,-6660878,135,70,80,100,0,5"; adb shell input keyevent 223; sleep 3; adb shell dumpsys battery set ac 1; sleep 2.5; adb shell screencap -p /sdcard/r1.png; pic r1 gradien; adb shell input keyevent 224; sleep 4; home
for w in "samsung_one_ui_8 one -1489048 45" "nothing_os not -29952 40" "ios_27 ios -6920232 45" "cinematic_original ori 0 0"; do set -- $w; st "liquid_glass=${G}$1" "theme_kits=$1 hu=$3	ca=$4	sg=2	sh=-29952"; shot $2_home 0; page hue; shot $2_warna 0; page cc; home; away; shot $2_app 0; home; look; adb shell input swipe 1100 5 1100 300 300; sleep 3; shot $2_cc 0; adb shell input keyevent BACK; alive $2; done
st "normal_home=on=0" "theme_kits=" "liquid_glass=${G}cinematic_original"; adb shell input tap 455 60; shot tab1 3; tap Muzik; shot muzik_ori 4; page hue; adb shell input swipe 900 650 900 100 400; shot hue2 1
adb logcat -b crash -d | grep -A12 "Process: $P" | cut -c1-240 | head -60 | sed 's/^/LQ CRASH /'; adb logcat -d | grep -E "CinematicOS *:" | tail -60 | cut -c1-200 | sed 's/^/LQ log /'
elif [ "$FOCUS" = v9sua ]; then
D=/data/data/$P/files/datastore/settings.preferences_pb
adb root >/dev/null; sleep 5; adb wait-for-device; adb shell cmd role add-role-holder android.app.role.HOME $P; adb shell svc power stayon false; adb shell settings put system screen_off_timeout 1800000
guard(){ adb shell settings put secure enabled_accessibility_services $P/$P.EdgeGuard; adb shell settings put secure accessibility_enabled 1; sleep 3; echo "LQ note guard $(adb shell dumpsys accessibility | grep -c "Service\[label=.*Cinematic")"; }
st(){ adb shell am force-stop $P; sleep 1; adb pull $D /tmp/s.pb >/dev/null; python3 .github/test/st.py /tmp/s.pb "$@"; adb push /tmp/s.pb /data/local/tmp/s.pb >/dev/null; adb shell "cat /data/local/tmp/s.pb > $D"; adb shell am start -W -n $P/.MainActivity >/dev/null; sleep 9; adb shell input tap 640 400; sleep 3; adb shell input keyevent HOME; sleep 3; guard; }
page(){ adb shell am start -a $P.PAGE -n $P/.MainActivity --es page $1 >/dev/null; sleep 4; }
away(){ adb shell am start -a android.settings.SETTINGS >/dev/null; sleep 4; }
alive(){ adb shell pidof $P >/dev/null && echo "LQ note alive $1" || echo "LQ FAIL gone $1"; }
home(){ adb shell input keyevent HOME; sleep 3; }
over(){ echo "LQ note over $1 $(adb shell dumpsys window windows | grep -E "Window #|mAttrs|isVisible" | grep -B1 -A1 -iE "2032|ACCESSIBILITY_OVERLAY" | tr '\n' ' ' | cut -c1-600)"; }
G='frost=1\nskin='; N='on=1'
adb shell dumpsys battery unplug; adb shell dumpsys battery set level 61
st "liquid_glass=${G}ios_27" "normal_home=$N"; shot asal 0; page scenes; shot sua_page 0; adb shell input tap 1080 260; sleep 6; home; shot sua_filem 0; alive filem; adb pull $D /tmp/s.pb >/dev/null; echo "LQ note scenes $(strings /tmp/s.pb | grep -A1 -m1 scenes | tr '\n' ' ' | cut -c1-80)"
adb shell input swipe 700 640 700 640 900; sleep 2; shot sua_edit 0; home
for w in game study work fun daily; do case $w in game) xy="600 470";; study) xy="1080 470";; work) xy="600 640";; fun) xy="1080 640";; daily) xy="600 260";; esac; page scenes; adb shell input tap $xy; sleep 6; home; shot sua_$w 0; alive $w; done
st "theme_kits=ios_27 wd=clock|own|0||d%253Danalog" "liquid_glass=${G}ios_27\nskins=ios_27.wall:hill_day" ; shot hill 0
st "theme_kits=" "liquid_glass=${G}cinematic_original\nwall=hill_day"; shot hill_ori 0; adb shell input tap 110 330; sleep 2; shot besar1 0; adb shell input keyevent BACK; sleep 2; adb shell input tap 290 330; sleep 2; shot besar2 0; adb shell input keyevent BACK; sleep 2; shot besar0 0; alive besar
page wallpapers; shot dinding 0; adb shell input swipe 900 650 900 250 400; shot dinding2 1; home; st "theme_kits=cinematic_original mo=5	fc=1	c=0"; shot jam 0; st "theme_kits=cinematic_original mo=1"; shot hangat 0
page ostheme; shot tema 0; adb shell input swipe 900 650 900 250 400; shot tema2 1; home; page island; shot pulau 0; home; alive tetapan
st "normal_home=on=1;w=1" "theme_kits="; away; home; adb shell input tap 33 768; sleep 3; shot mula 0; adb shell input keyevent BACK; sleep 2; alive desk
adb shell wm size 1080x2340; adb shell wm density 440; sleep 10; home; shot tel 0; page scenes; shot tel_sua 0; page charge; shot tel_cas 0; adb shell dumpsys battery set ac 1; away; shot tel_app 0; alive tel
adb logcat -b crash -d | grep -A12 "Process: $P" | cut -c1-240 | head -60 | sed 's/^/LQ CRASH /'; adb logcat -d | grep -E "CinematicOS *:" | tail -60 | cut -c1-200 | sed 's/^/LQ log /'
elif [ "$FOCUS" = v9dua ]; then
seek4(){ for z in 1 2 3 4 5 6 7 8 9 10 11 12; do look; xy=$(pos "$1"); [ -n "$xy" ] && { sleep 1; adb shell input tap $xy; sleep 2; return; }; adb shell input swipe ${2:-150} 650 ${2:-150} 300 450; sleep 2; done; echo "LQ MISSING $1"; }
alive(){ adb shell pidof $P >/dev/null && echo "LQ note alive $1" || echo "LQ FAIL gone $1"; }
adb shell input swipe 640 400 640 400 1300; sleep 20; adb shell input keyevent HOME; sleep 3
theme(){ if [ -n "$DESK" ]; then adb shell input tap ${DESK} 768; sleep 3; else press Tetapan 0 3; fi; seek4 "Tema OS" 200; press "$1" 0 6; adb shell input keyevent HOME; sleep 4; }
seek5(){ for z in 1 2 3 4 5 6 7 8 9; do look; xy=$(pos "$1"); [ -n "$xy" ] && { sleep 1; adb shell input tap $xy; sleep 2; return; }; adb shell input swipe 900 640 900 330 450; sleep 2; done; echo "LQ MISSING $1"; }
adb shell cmd notification post -t "Aiman" satu "Jadi tak" >/dev/null
adb shell settings put secure enabled_accessibility_services $P/$P.EdgeGuard; adb shell settings put secure accessibility_enabled 1; adb shell cmd role add-role-holder android.app.role.HOME $P; sleep 5
who(){ adb shell dumpsys activity activities | grep -m1 -E "ResumedActivity" | sed "s/^ */LQ note $1 /" | cut -c1-120; }
for n in "Aiman:satu:Jadi tak esok" "Mak:dua:Dah makan ke belum" "Pejabat:tiga:Mesyuarat pukul 10"; do IFS=: read a t x <<< "$n"; adb shell "cmd notification post -t '$a' $t '$x'" >/dev/null; done
theme "One UI 8"; press Tetapan 0 3; seek4 "Home Normal atau Cinematic" 200; press "Home Normal" 0 4; adb shell input keyevent HOME; sleep 2; press Tetapan 0 3; seek4 "Skrin kunci" 200; press "Papar bila skrin dihidupkan" 0 2; seek5 "Lihat animasi muka"; adb shell "sleep 0.7; screencap -p /sdcard/r.png"; adb exec-out cat /sdcard/r.png > /tmp/s.png; convert /tmp/s.png -resize 900x -quality 70 /tmp/s.jpg; echo "SHOT a${API}_muka $(base64 -w0 /tmp/s.jpg)"; adb shell input keyevent HOME; sleep 3; alive mula
strip(){ echo "LQ note strip $1 $(adb shell dumpsys window windows | grep -c "ty=ACCESSIBILITY_OVERLAY")"; }
strip rumah; for r in 1 2 3 4; do adb shell input keyevent HOME; sleep 3; adb shell am start -a android.settings.SETTINGS >/dev/null; sleep 3; strip app$r; if [ $r -lt 3 ]; then adb shell input swipe 1100 4 1100 360 260; else adb shell input swipe 150 4 150 300 900; fi; sleep 3; strip panel$r; shot luar$r 0; adb shell input keyevent BACK; sleep 2; who luar$r; done
adb shell input keyevent HOME; sleep 3; adb shell am start -a android.settings.SETTINGS >/dev/null; sleep 4; (adb shell input swipe 1100 4 1100 150 3500 &) ; sleep 2.6; shot jari 0; sleep 3; shot jari2 0; adb shell input keyevent HOME; sleep 4
for w in "One UI 8:one" "Nothing OS:not" "iOS 27:ios" "CinematicOS Original:ori"; do k=${w##*:}; [ $k = one ] || theme "${w%%:*}"
press Tetapan 0 3; [ $k = ori ] || { seek4 "Tema OS" 200; seek5 "Bar atas dan jam"; shot ${k}_bar 0; adb shell input keyevent HOME; sleep 2; press Tetapan 0 3; }; [ $k = ori ] && { seek4 "Personalisasi" 200; seek5 "Skrin Utama"; } || seek4 "Home Normal atau Cinematic" 200; press "Home Cinematic" 0 4; adb shell input keyevent HOME; sleep 3; tab Muzik; sleep 5; shot ${k}_muzik 0; alive muzik_$k; tab Utama; sleep 2
press Tetapan 0 3; [ $k = ori ] && { seek4 "Personalisasi" 200; seek5 "Skrin Utama"; } || seek4 "Home Normal atau Cinematic" 200; press "Home Normal" 0 4; adb shell input keyevent HOME; sleep 3
[ $k = ori ] && { shot ori_home 0; adb shell input motionevent DOWN 640 690; for y in 640 590 540 500; do adb shell input motionevent MOVE 640 $y; done; shot ori_separuh 0; adb shell input motionevent MOVE 640 300; adb shell input motionevent UP 640 300; sleep 3; shot ori_laci 0; adb shell input keyevent HOME; sleep 3; }
adb shell wm size 1080x2340; adb shell wm density 440; sleep 10; for z in 1 2; do adb shell input keyevent 26; sleep 3; done; sleep 3; shot tel_${k}_kunci 0; adb shell "input swipe 540 1895 540 1895 900 & sleep 0.75; screencap -p /sdcard/r.png"; adb exec-out cat /sdcard/r.png > /tmp/s.png; convert /tmp/s.png -resize 900x -quality 70 /tmp/s.jpg; echo "SHOT a${API}_tel_${k}_jari $(base64 -w0 /tmp/s.jpg)"; sleep 4; who tel_$k; adb shell wm size 1280x800; adb shell wm density 160; sleep 8; adb shell input keyevent HOME; sleep 4; alive $k; done
adb logcat -b crash -d | grep -A12 "Process: $P" | cut -c1-240 | head -40 | sed 's/^/LQ CRASH /'
elif [ "$FOCUS" = v9seb ]; then
seek4(){ for z in 1 2 3 4 5 6 7 8 9 10 11 12; do look; xy=$(pos "$1"); [ -n "$xy" ] && { sleep 1; adb shell input tap $xy; sleep 2; return; }; adb shell input swipe ${2:-150} 650 ${2:-150} 300 450; sleep 2; done; echo "LQ MISSING $1"; }
alive(){ adb shell pidof $P >/dev/null && echo "LQ note alive $1" || echo "LQ FAIL gone $1"; }
adb shell input swipe 640 400 640 400 1300; sleep 20; adb shell input keyevent HOME; sleep 3
theme(){ if [ -n "$DESK" ]; then adb shell input tap ${DESK} 768; sleep 3; else press Tetapan 0 3; fi; seek4 "Tema OS" 200; press "$1" 0 6; adb shell input keyevent HOME; sleep 4; }
seek5(){ for z in 1 2 3 4 5 6 7 8 9; do look; xy=$(pos "$1"); [ -n "$xy" ] && { sleep 1; adb shell input tap $xy; sleep 2; return; }; adb shell input swipe 900 640 900 330 450; sleep 2; done; echo "LQ MISSING $1"; }
adb shell cmd notification post -t "Aiman" satu "Jadi tak" >/dev/null
adb shell settings put secure enabled_accessibility_services $P/$P.EdgeGuard; adb shell settings put secure accessibility_enabled 1; adb shell cmd role add-role-holder android.app.role.HOME $P; sleep 5
who(){ adb shell dumpsys activity activities | grep -m1 -E "ResumedActivity" | sed "s/^ */LQ note $1 /" | cut -c1-120; }
for n in "Aiman:satu:Jadi tak esok" "Mak:dua:Dah makan ke belum" "Pejabat:tiga:Mesyuarat pukul 10"; do IFS=: read a t x <<< "$n"; adb shell "cmd notification post -t '$a' $t '$x'" >/dev/null; done
theme "One UI 8"; press Tetapan 0 3; seek4 "Home Normal atau Cinematic" 200; press "Home Normal" 0 4; adb shell input keyevent HOME; sleep 2; press Tetapan 0 3; seek4 "Skrin kunci" 200; press "Papar bila skrin dihidupkan" 0 2; seek5 "Lihat animasi muka"; adb shell "sleep 0.7; screencap -p /sdcard/r.png"; adb exec-out cat /sdcard/r.png > /tmp/s.png; convert /tmp/s.png -resize 900x -quality 70 /tmp/s.jpg; echo "SHOT a${API}_muka $(base64 -w0 /tmp/s.jpg)"; adb shell input keyevent HOME; sleep 3; alive mula
for w in "One UI 8:one" "Nothing OS:not" "iOS 27:ios" "CinematicOS Original:ori"; do k=${w##*:}; [ $k = one ] || theme "${w%%:*}"; shot ${k}_home 0
[ $k = ios ] || { adb shell input motionevent DOWN 640 690; for y in 640 590 540 500; do adb shell input motionevent MOVE 640 $y; done; shot ${k}_separuh 0; adb shell input motionevent MOVE 640 300; adb shell input motionevent UP 640 300; }
[ $k = ios ] && { adb shell input swipe 1000 560 300 560 250; sleep 1; adb shell input swipe 1000 560 300 560 250; }; sleep 3; shot ${k}_laci 0; adb shell input keyevent HOME; sleep 3; alive $k
adb shell input keyevent 26; sleep 3; adb shell input keyevent 26; sleep 5; who kunci_$k; shot ${k}_kunci 0; look; xy=$(pos "Pejabat|Mak|Aiman" 0); echo "LQ note nota $xy"; adb shell input tap 640 610; sleep 2; shot ${k}_senarai 0; adb shell input tap 640 200; sleep 2; adb shell input motionevent DOWN 200 600; for y in 520 440 360 300; do adb shell input motionevent MOVE 200 $y; done; shot ${k}_buka 0; adb shell input motionevent MOVE 200 100; adb shell input motionevent UP 200 100; sleep 4; who buka_$k; adb shell input keyevent HOME; sleep 3
adb shell am start -a android.settings.SETTINGS >/dev/null; sleep 4; adb shell input swipe 1100 4 1100 360 260; sleep 3; shot ${k}_kanan 0; adb shell input keyevent BACK; sleep 2; adb shell input swipe 150 4 150 360 260; sleep 3; shot ${k}_kiri 0; adb shell input keyevent BACK; sleep 2; who luar_$k; adb shell input keyevent HOME; sleep 4; alive luar_$k; done
adb shell am start -a android.settings.SETTINGS >/dev/null; sleep 3; adb shell input motionevent DOWN 1100 4; for y in 30 60 90 120 150; do adb shell input motionevent MOVE 1100 $y; done; shot jari 0; adb shell input motionevent UP 1100 150; sleep 2; adb shell input keyevent HOME; sleep 4
adb shell wm size 1080x2340; adb shell wm density 440; sleep 12; for w in 1 2; do adb shell input keyevent 26; sleep 3; done; sleep 3; shot tel_kunci 0; adb shell input motionevent DOWN 540 1895; sleep 0.3; shot tel_jari 0; adb shell input motionevent UP 540 1895; sleep 4; who tel; adb shell input keyevent HOME; sleep 4; shot tel_home 0; alive end
adb logcat -b crash -d | grep -A12 "Process: $P" | cut -c1-240 | head -40 | sed 's/^/LQ CRASH /'
elif [ "$FOCUS" = v9x ]; then
seek4(){ for z in 1 2 3 4 5 6 7 8 9 10 11 12; do look; xy=$(pos "$1"); [ -n "$xy" ] && { sleep 1; adb shell input tap $xy; sleep 2; return; }; adb shell input swipe ${2:-150} 650 ${2:-150} 300 450; sleep 2; done; echo "LQ MISSING $1"; }
alive(){ adb shell pidof $P >/dev/null && echo "LQ note alive $1" || echo "LQ FAIL gone $1"; }
adb shell input swipe 640 400 640 400 1300; sleep 20; adb shell input keyevent HOME; sleep 3
theme(){ if [ -n "$DESK" ]; then adb shell input tap ${DESK} 768; sleep 3; else press Tetapan 0 3; fi; seek4 "Tema OS" 200; press "$1" 0 6; adb shell input keyevent HOME; sleep 4; }
seek5(){ for z in 1 2 3 4 5 6 7 8 9; do look; xy=$(pos "$1"); [ -n "$xy" ] && { sleep 1; adb shell input tap $xy; sleep 2; return; }; adb shell input swipe 900 640 900 330 450; sleep 2; done; echo "LQ MISSING $1"; }
adb shell cmd notification post -t "Aiman" satu "Jadi tak" >/dev/null
theme "One UI 8"; press Tetapan 0 3; seek4 "Home Normal atau Cinematic" 200; press "Home Normal" 0 4; seek5 "Pasangan app dan pintasan"; look; xy=$(pos "Contacts"); adb shell input tap $xy; sleep 1; look; xy=$(pos "Calendar" 1); adb shell input tap $xy; sleep 2; shot pasang3 0; look; xy=$(pos "(Tambah|Buat).*"); adb shell input tap $xy; sleep 2; seek5 "contoh.com"; adb shell input text astro.com.my; sleep 1; adb shell input keyevent BACK; sleep 1; look; xy=$(pos "Tambah ke Home" 0); [ -n "$xy" ] && adb shell input tap $xy; sleep 2; shot pasang4 0
adb shell input keyevent HOME; sleep 4; look; grep -oE 'text="[^"]*(\+|astro)[^"]*"' /tmp/u.xml | sed 's/^/LQ note entry /'; press "Contacts.*Calendar" 0 6; shot pasang5 0; adb shell dumpsys activity activities | grep -m3 -E "ResumedActivity" | sed 's/^/LQ note /'; adb shell input keyevent HOME; sleep 4
press Tetapan 0 3; seek4 "Home Normal atau Cinematic" 200; seek5 "Baris"; look; press "Automatik" 1 2; shot baris 0; press "1" 0 2; adb shell input keyevent HOME; sleep 4; shot baris2 0; adb shell input swipe 640 640 640 640 900; sleep 2; look; pos "Semua halaman" >/dev/null || adb shell input swipe 250 640 250 640 900; sleep 2; shot edit2 0; press "Semua halaman" 0 3; shot semua 0; press "›" 0 3; shot semua2 0; adb shell input keyevent HOME; sleep 4; shot baris3 0; alive pages
press Tetapan 0 3; seek4 "Tema OS" 200; seek5 "Eksport tema ke fail"; sleep 5; shot eksport 0; look; xy=$(pos "(SAVE|Save|SIMPAN|Simpan)"); [ -n "$xy" ] && adb shell input tap $xy; sleep 5; shot eksport2 0; adb shell "find /sdcard/ -name 'cinematicos-tema*' | head -2; cat /sdcard/Download/cinematicos-tema.json | cut -c1-200" | sed 's/^/LQ note file /'
seek5 "Import tema dari fail"; sleep 5; shot import 0; press "cinematicos-tema.json" 0 5; shot import2 0; adb shell input keyevent HOME; sleep 3; alive file
theme "Nothing OS"; shot not2 0; theme "CinematicOS Original"; adb shell wm size 1080x2340; adb shell wm density 440; sleep 12; adb shell input keyevent HOME; sleep 6; shot tel_ori 0; adb shell input swipe 540 1300 540 1300 900; sleep 2; shot tel_edit 0; adb shell input keyevent HOME; sleep 3; adb shell wm size 1800x2560; adb shell wm density 320; sleep 10; adb shell input keyevent HOME; sleep 5; shot tegak 0; alive end
adb logcat -b crash -d | grep -A8 "Process: $P" | cut -c1-240 | head -20 | sed 's/^/LQ CRASH /'
elif [ "$FOCUS" = v9v ]; then
seek4(){ for z in 1 2 3 4 5 6 7 8 9 10 11 12; do look; xy=$(pos "$1"); [ -n "$xy" ] && { sleep 1; adb shell input tap $xy; sleep 2; return; }; adb shell input swipe ${2:-150} 650 ${2:-150} 300 450; sleep 2; done; echo "LQ MISSING $1"; }
alive(){ adb shell pidof $P >/dev/null && echo "LQ note alive $1" || echo "LQ FAIL gone $1"; }
adb shell input swipe 640 400 640 400 1300; sleep 20; adb shell input keyevent HOME; sleep 3
theme(){ if [ -n "$DESK" ]; then adb shell input tap ${DESK} 768; sleep 3; else press Tetapan 0 3; fi; seek4 "Tema OS" 200; press "$1" 0 6; adb shell input keyevent HOME; sleep 4; }
seek5(){ for z in 1 2 3 4 5 6 7 8 9; do look; xy=$(pos "$1"); [ -n "$xy" ] && { sleep 1; adb shell input tap $xy; sleep 2; return; }; adb shell input swipe 900 640 900 330 450; sleep 2; done; echo "LQ MISSING $1"; }
adb shell cmd notification post -t "Aiman" satu "Jadi tak" >/dev/null
theme "One UI 8"; press Tetapan 0 3; seek4 "Home Normal atau Cinematic" 200; shot pilih 0; press Desktop 0 5; shot pilih2 0; seek5 "Nama ruang kerja"; adb shell input text Kerja; sleep 1; press "Tambah" 0 2; adb shell input keyevent BACK; sleep 1; shot ruang 0; seek5 "Pasangan app dan pintasan"; shot pasang 0; look; xy=$(pos "Contacts"); adb shell input tap $xy; sleep 1; adb shell input tap 640 420; sleep 2; shot pasang2 0; seek5 "Wi-Fi"; adb shell input keyevent HOME; sleep 4; DESK=553; shot desk_one 0; alive desk
adb shell input tap 33 768; sleep 3; shot start_one 0; adb shell input keyevent BACK; sleep 2; adb shell input tap 152 768; sleep 4; shot desk_kerja 0; adb shell input tap 152 768; sleep 4; shot desk_balik 0; alive works
for w in "Nothing OS:not" "iOS 27:ios" "CinematicOS Original:ori"; do theme "${w%%:*}"; shot desk_${w##*:} 0; done; adb shell input tap 33 768; sleep 3; shot start_ori 0; press "Home Normal" 0 4; DESK=; shot normal_ori 0
adb shell cmd notification post -t "Dua" dua "x" >/dev/null
for k in 1 2 3 4; do adb shell "input tap 640 520; sleep 0.$((k*12-10)); screencap -p /sdcard/r.png"; adb exec-out cat /sdcard/r.png > /tmp/s.png; convert /tmp/s.png -resize 900x -quality 70 /tmp/s.jpg; echo "SHOT a${API}_riak$k $(base64 -w0 /tmp/s.jpg)"; sleep 1; done; cost diam 6; adb shell dumpsys gfxinfo $P reset >/dev/null; for k in 1 2 3 4 5 6; do adb shell input tap $((400+k*70)) 520; sleep 1; done; adb shell dumpsys gfxinfo $P | grep -E "Total frames|Janky frames:|50th|90th" | sed 's/^/LQ note riak /'
theme "iOS 27"; adb shell input motionevent DOWN 400 740; for x in 440 480 520 560 600; do adb shell input motionevent MOVE $x 740; done; shot besar 0; adb shell input motionevent UP 600 740; sleep 2; press Tetapan 0 3; seek4 "Home Normal atau Cinematic" 200; seek5 "Baris"; sleep 1; press "2" 0 2; shot grid 0; adb shell input keyevent HOME; sleep 4
adb shell input swipe 700 640 700 640 900; sleep 2; shot edit 0; press "Semua halaman" 0 3; shot semua 0; adb shell input keyevent HOME; sleep 3
press Tetapan 0 3; seek4 "Dok" 200; press "Bawah" 0 2; press "Kiri" 0 2; adb shell input keyevent HOME; sleep 4; shot dok_kiri 0
theme "Nothing OS"; shot not_home 0; theme "One UI 8"; shot one_home 0; adb shell input swipe 1100 5 1100 300 300; sleep 3; shot one_quick 0; adb shell input keyevent BACK; sleep 2
press Tetapan 0 3; seek4 "Tentang CinematicOS" 200; shot tentang 1; adb shell input swipe 900 650 900 200 400; shot tentang2 1; adb shell input keyevent HOME; sleep 2; alive end
adb logcat -b crash -d | grep -A8 "Process: $P" | cut -c1-240 | head -20 | sed 's/^/LQ CRASH /'
elif [ "$FOCUS" = v9z ]; then
seek4(){ for z in 1 2 3 4 5 6 7 8 9 10 11 12; do look; xy=$(pos "$1"); [ -n "$xy" ] && { sleep 1; adb shell input tap $xy; sleep 2; return; }; adb shell input swipe ${2:-150} 650 ${2:-150} 300 450; sleep 2; done; echo "LQ MISSING $1"; }
alive(){ adb shell pidof $P >/dev/null && echo "LQ note alive $1" || echo "LQ FAIL gone $1"; }
adb shell input swipe 640 400 640 400 1300; sleep 20; adb shell input keyevent HOME; sleep 3
theme(){ press Tetapan 0 3; seek4 "Tema OS" 200; press "$1" 0 6; adb shell input keyevent HOME; sleep 4; }
adb shell cmd notification post -t "Aiman" satu "Jadi tak" >/dev/null; adb shell cmd notification post -t "Mesyuarat" dua "2 petang" >/dev/null
press Tetapan 0 3; seek4 "Home Normal atau Cinematic|Skrin Utama" 200; press "Home Normal" 0 6; adb shell input keyevent HOME; sleep 4; alive normal; shot o_home 0
for z in "One UI 8:one" "Nothing OS:not" "iOS 27:ios" "CinematicOS Original:ori"; do n=${z%%:*}; k=${z##*:}; theme "$n"; shot ${k}_home 0; alive $k
adb shell input swipe 1100 5 1100 300 300; sleep 3; shot ${k}_quick 0; [ $k = one ] && { press "Semua kelantangan" 0 2; shot one_vol 0; adb shell input keyevent BACK; sleep 1; }; adb shell input keyevent BACK; sleep 2; adb shell input swipe 100 5 100 300 300; sleep 3; shot ${k}_note 0; adb shell input keyevent BACK; sleep 2
if [ $k = one ] || [ $k = not ]; then press "Semua app" 0 3; shot ${k}_laci 0; adb shell input keyevent HOME; sleep 2; fi
press Calendar 0 4; adb shell input keyevent HOME; sleep 4
adb shell input motionevent DOWN 640 795; for y in 740 680 620 560; do adb shell input motionevent MOVE 640 $y; done; sleep 1; adb shell input motionevent UP 640 560; sleep 3; shot ${k}_recent 0; adb shell input keyevent HOME; sleep 2; done
theme "Nothing OS"; press Tetapan 0 3; seek4 "Studio Ikon" 200; shot ikon 1; adb shell input swipe 900 650 900 200 400; adb shell input swipe 900 650 900 200 400; shot ikon2 1; look; xy=$(pos "Netflix"); [ -n "$xy" ] && adb shell input tap $xy; sleep 3; shot ikon3 0; press "game" 0 3; shot ikon4 0; press Dok 0 2; seek4 "Dok" 200; press "Kiri" 0 2; shot dok 0; adb shell input keyevent HOME; sleep 3; shot not_left 0
theme "One UI 8"; shot one_after 0; press Tetapan 0 3; seek4 "Kertas dinding dan gaya" 200; shot kertas 1; theme "Nothing OS"; shot not_again 0
for q in 1 2 3; do for n in "One UI 8" "iOS 27" "Nothing OS" "CinematicOS Original"; do press Tetapan 0 2; seek4 "Tema OS" 200; press "$n" 0 2; done; done; alive switching; adb shell dumpsys meminfo $P | grep -m1 TOTAL | sed 's/^/LQ note /'
theme "One UI 8"; press Tetapan 0 3; seek4 "Tema OS" 200; seek4 "Cerah atau gelap" 900; press "Cerah" 0 4; adb shell input keyevent HOME; sleep 4; shot one_light 0
adb shell wm size 1080x2340; adb shell wm density 440; sleep 12; adb shell input keyevent HOME; sleep 6; shot tel_one 0; adb shell input swipe 980 5 980 900 300; sleep 3; shot tel_quick 0; adb shell input keyevent BACK; sleep 2; adb shell wm size 1280x800; adb shell wm density 160; sleep 10; adb shell input keyevent HOME; sleep 4; theme "Nothing OS"; adb shell wm size 1080x2340; adb shell wm density 440; sleep 12; adb shell input keyevent HOME; sleep 6; shot tel_not 0; alive end
adb logcat -b crash -d | grep -A8 "Process: $P" | cut -c1-240 | head -20 | sed 's/^/LQ CRASH /'
elif [ "$FOCUS" = v9y ]; then
seek4(){ for z in 1 2 3 4 5 6 7 8 9 10 11 12; do look; xy=$(pos "$1"); [ -n "$xy" ] && { sleep 1; adb shell input tap $xy; sleep 2; return; }; adb shell input swipe ${2:-150} 650 ${2:-150} 300 450; sleep 2; done; echo "LQ MISSING $1"; }
alive(){ adb shell pidof $P >/dev/null && echo "LQ note alive $1" || echo "LQ FAIL gone $1"; }
adb shell input swipe 640 400 640 400 1300; sleep 20; adb shell input keyevent HOME; sleep 3
press Tetapan 0 3; seek4 "Tema OS" 200; press "One UI 8" 0 6; shot set_theme 0; seek4 "Home Normal atau Cinematic" 200; press "Home Normal" 0 6; adb shell input keyevent HOME; sleep 5; alive home; shot home 0
press Calendar 0 4; adb shell input keyevent HOME; sleep 4
adb shell input motionevent DOWN 640 795; for y in 740 680 620 560; do adb shell input motionevent MOVE 640 $y; done; sleep 1; adb shell input motionevent UP 640 560; sleep 3; shot recent 0; adb shell input keyevent HOME; sleep 2
press Tetapan 0 3; seek4 "Tema OS" 200; press "iOS 27" 0 7; adb shell input keyevent HOME; sleep 5; shot ios_tab 0; adb shell input swipe 1100 5 1100 300 300; sleep 3; shot ios_q 0; adb shell input keyevent BACK; sleep 2; adb shell input swipe 100 5 100 300 300; sleep 3; shot ios_n 0; adb shell input keyevent BACK; sleep 2; alive ios
adb shell cmd overlay enable-exclusive --category com.android.internal.display.cutout.emulation.hole; adb shell wm size 1080x2340; adb shell wm density 440; sleep 14; adb shell input keyevent HOME; sleep 8; shot ios_tel 0
adb shell wm size 1280x800; adb shell wm density 160; sleep 10; adb shell input keyevent HOME; sleep 4; press Tetapan 0 3; seek4 "Tema OS" 200; press "One UI 8" 0 7; adb shell input keyevent HOME; sleep 5
adb shell wm size 720x1480; adb shell wm density 320; sleep 10; adb shell input keyevent HOME; sleep 6; shot kecil 0
adb shell settings put system accelerometer_rotation 0; adb shell settings put system user_rotation 1; sleep 9; adb shell input keyevent HOME; sleep 5; shot lintang 0; adb shell settings put system user_rotation 0; sleep 9; adb shell input keyevent HOME; sleep 4
adb shell input tap 359 1386; sleep 6; shot cine_tel 0; adb shell input swipe 600 5 600 500 300; sleep 3; shot cine_q 0; adb shell input keyevent BACK; sleep 2; adb shell input keyevent HOME; sleep 5; adb shell input tap 482 1386; sleep 5; shot set_tel 0; alive end
adb logcat -b crash -d | grep -A8 "Process: $P" | cut -c1-240 | head -20 | sed 's/^/LQ CRASH /'
elif [ "$FOCUS" = v9w ]; then
seek4(){ for z in 1 2 3 4 5 6 7 8 9 10 11 12; do look; xy=$(pos "$1"); [ -n "$xy" ] && { sleep 1; adb shell input tap $xy; sleep 2; return; }; adb shell input swipe ${2:-150} 650 ${2:-150} 300 450; sleep 2; done; echo "LQ MISSING $1"; }
alive(){ adb shell pidof $P >/dev/null && echo "LQ note alive $1" || echo "LQ FAIL gone $1"; }
adb shell input swipe 640 400 640 400 1300; sleep 20; adb shell input keyevent HOME; sleep 3
press Tetapan 0 3; seek4 "Tema OS" 200; press "One UI 8" 0 6; shot set_theme 0; seek4 "Home Normal atau Cinematic" 200; press "Home Normal" 0 6; adb shell input keyevent HOME; sleep 5; alive home; shot home 0
adb shell input swipe 700 500 700 200 260; sleep 3; shot drawer 0; adb shell input keyevent BACK; sleep 2
adb shell input swipe 1100 5 1100 300 300; sleep 3; shot quick 0; press "Tunjuk semua butang" 0 2; shot quick2 0; adb shell input keyevent BACK; sleep 2
press Calendar 0 4; adb shell input keyevent HOME; sleep 4; press Files 0 4; adb shell input keyevent HOME; sleep 4
adb shell input motionevent DOWN 640 795; for y in 740 680 620 560; do adb shell input motionevent MOVE 640 $y; done; sleep 1; adb shell input motionevent UP 640 560; sleep 3; shot recent 0; look; has "close all is there" "Tutup semua"; adb shell input swipe 400 330 900 330 300; sleep 2; shot recent2 0; press "Tutup semua" 0 4; alive recent
adb shell input keyevent HOME; sleep 2; press Cinematic 0 5; shot cine_tab 0; adb shell input keyevent HOME; sleep 3
C=com.android.internal.display.cutout.emulation
adb shell cmd overlay enable-exclusive --category $C.hole; sleep 10
for z in "1080x2340 440 tel" "720x1480 320 kecil"; do set -- $z; adb shell wm size $1; adb shell wm density $2; sleep 9; adb shell input keyevent HOME; sleep 6; look; shot $3 0; adb shell dumpsys window displays | grep -oE "DisplayCutout\{insets=Rect\([^)]*\)[^}]{0,120}" | head -1 | sed "s/^/LQ note $3 /"; done
adb shell cmd overlay enable-exclusive --category $C.corner; sleep 12; adb shell input keyevent HOME; sleep 5; shot kiri 0; adb shell dumpsys window displays | grep -oE "DisplayCutout\{insets=Rect\([^)]*\)[^}]{0,120}" | head -1 | sed "s/^/LQ note corner /"
adb shell settings put system accelerometer_rotation 0; adb shell settings put system user_rotation 1; sleep 9; adb shell input keyevent HOME; sleep 5; shot lintang 0; adb shell settings put system user_rotation 0; sleep 9; adb shell input keyevent HOME; sleep 4
press Cinematic 0 5; shot cine_tel 0; press Tetapan 0 4; shot set_tel 0; adb shell input keyevent HOME; sleep 3
press Tetapan 0 4; seek4 "Tema OS" 300; press "iOS 27" 0 7; adb shell input keyevent HOME; sleep 5; shot ios_tel 0; adb shell cmd overlay disable $C.corner; adb shell wm size 1280x800; adb shell wm density 160; sleep 10; adb shell input keyevent HOME; sleep 5; shot ios_tab 0; alive ios
press Tetapan 0 3; seek4 "Tema OS" 200; press "CinematicOS Original" 0 7; adb shell input keyevent HOME; sleep 5; shot orig 0; alive end
adb logcat -b crash -d | grep -A8 "Process: $P" | cut -c1-240 | head -20 | sed 's/^/LQ CRASH /'
elif [ "$FOCUS" = v9u ]; then
seek4(){ for z in 1 2 3 4 5 6 7 8 9 10 11 12; do look; xy=$(pos "$1"); [ -n "$xy" ] && { sleep 1; adb shell input tap $xy; sleep 2; return; }; adb shell input swipe ${2:-150} 650 ${2:-150} 300 450; sleep 2; done; echo "LQ MISSING $1"; }
alive(){ adb shell pidof $P >/dev/null && echo "LQ note alive $1" || echo "LQ FAIL gone $1"; }
adb shell input swipe 640 400 640 400 1300; sleep 20; adb shell input keyevent HOME; sleep 3
press Tetapan 0 3; seek4 "Tema OS" 200; press "One UI 8" 0 6; shot set_theme 0; seek4 "Home Normal atau Cinematic" 200; press "Home Normal" 0 6; adb shell input keyevent HOME; sleep 5; alive home; shot home 0
adb shell input swipe 700 560 700 250 260; sleep 3; shot drawer 0; look; has "drawer has a search" "Cari app"; adb shell input keyevent BACK; sleep 2
press "Semua app" 0 3; look; has "dock button opens the drawer" "Huruf|Cari app"; adb shell input keyevent HOME; sleep 2
adb shell input swipe 1100 5 1100 500 400; sleep 3; shot quick 0; press "Tunjuk semua butang" 0 2; shot quick2 1; press "Ubah butang" 0 2; shot quick3 1; press Siap 0 1; adb shell input keyevent BACK; sleep 2
adb shell cmd notification post -S bigtext -t "Aiman" satu "Jadi tak malam ni" >/dev/null; adb shell cmd notification post -t "Mesyuarat" dua "2:00 petang" >/dev/null; sleep 8
adb shell input swipe 100 5 100 500 400; sleep 3; shot note_left 0; adb shell input keyevent BACK; sleep 2; adb shell input swipe 420 5 420 500 400; sleep 3; shot note_mid 0; adb shell input keyevent BACK; sleep 2
adb shell input keyevent HOME; sleep 2; look; xy=$(pos "Calendar"); adb shell input swipe $xy $xy 900; sleep 2; shot menu 0; adb shell input keyevent BACK; sleep 1; press Calendar 0 4; adb shell input keyevent HOME; sleep 4; press Files 0 4; adb shell input keyevent HOME; sleep 4; shot home2 0
adb shell input swipe 640 798 640 560 700; sleep 1; adb shell input motionevent DOWN 640 795; for y in 740 680 620 560; do adb shell input motionevent MOVE 640 $y; done; sleep 1; adb shell input motionevent UP 640 560; sleep 3; shot recent 0; adb shell input keyevent BACK; sleep 2
press Tetapan 0 3; for k in "Bunyi dan getaran" "Paparan"; do seek4 "$k" 200; shot "p_${k%% *}" 1; done; seek4 "Tema OS" 200; seek4 "Cerah atau gelap" 900; shot choose 0; press "Cerah" 0 4; shot set_light 0; adb shell input keyevent HOME; sleep 4; shot home_light 0; adb shell input swipe 1100 5 1100 500 400; sleep 3; shot quick_light 0; adb shell input keyevent BACK; sleep 2; alive light
for z in "1080x2340 440 tel hole" "720x1280 320 kecil none" "1080x2400 420 kiri corner"; do set -- $z; adb shell cmd overlay disable-user com.android.internal.display.cutout.emulation.hole >/dev/null 2>&1; adb shell cmd overlay disable-user com.android.internal.display.cutout.emulation.corner >/dev/null 2>&1; adb shell wm size $1; adb shell wm density $2; [ $4 != none ] && adb shell cmd overlay enable com.android.internal.display.cutout.emulation.$4; adb shell settings put system user_rotation 0; sleep 9; adb shell input keyevent HOME; sleep 5; shot $3 0; W=${1%x*}; adb shell input swipe $((W-100)) 5 $((W-100)) 900 400; sleep 3; shot $3_q 0; adb shell input keyevent BACK; sleep 2; adb shell input swipe 90 5 90 900 400; sleep 3; shot $3_n 0; adb shell input keyevent BACK; sleep 2; alive $3; done
adb shell settings put system accelerometer_rotation 0; adb shell settings put system user_rotation 1; sleep 8; adb shell input keyevent HOME; sleep 4; shot lintang 0; adb shell settings put system user_rotation 0; sleep 6
look; press Cinematic 0 5; shot cine_tel 0; press Tetapan 0 4; shot set_tel 0; alive end
adb logcat -b crash -d | grep -A8 "Process: $P" | cut -c1-240 | head -20 | sed 's/^/LQ CRASH /'
elif [ "$FOCUS" = v9s ]; then
hear(){ sleep 1; adb logcat -d -s CinematicSound:D | grep "stream=" | sed "s/.*CinematicSound: //" | tr '\n' '|' | sed "s/^/LQ note heard $1: /"; echo; adb logcat -c; }
seek3(){ for z in 1 2 3 4 5 6 7 8 9 10; do look; xy=$(pos "$1"); [ -n "$xy" ] && { sleep 1; adb shell input tap $xy; sleep 2; return; }; adb shell input swipe ${2:-150} 650 ${2:-150} 300 450; sleep 2; done; echo "LQ MISSING $1"; }
adb shell input swipe 640 400 640 400 1300; sleep 20; adb shell input keyevent HOME; sleep 3
adb shell setprop log.tag.CinematicSound DEBUG; adb shell dumpsys audio | grep -iE "ringer mode|mRingerMode" | head -3 | sed 's/^/LQ note /'; adb logcat -c
tab Muzik; hear "tab"; tab Utama; hear "tab back"; press Tetapan 0 3; hear "settings"; press "Bunyi & getaran" 0 3; hear "page"; seek3 "Sound Studio" 1000; hear "studio opened"; shot studio 0; adb shell input swipe 1000 650 1000 250 500; shot studio2 2; adb shell input swipe 1000 650 1000 200 500; adb shell input swipe 1000 650 1000 200 500; shot studio3 2; adb logcat -c
seek3 "Suis hidup" 1000; hear "preview on"; adb shell input swipe 1000 250 1000 650 300; adb shell input swipe 1000 250 1000 650 300; adb shell input swipe 1000 250 1000 650 300; sleep 2; adb logcat -c; adb shell input swipe 1000 250 1000 650 300; sleep 2; hear "scrolling only"; press "Sentuhan" 0 2; hear "switch"; press "Sentuhan" 0 2; hear "switch back"
for z in 1 2 3; do adb shell input keyevent BACK; sleep 1; done; adb logcat -c
adb shell input swipe 1000 5 1000 500 400; sleep 2; hear "control center"; adb shell input keyevent BACK; hear "closes"; adb shell input swipe 200 5 200 500 400; sleep 2; hear "notifications"; adb shell input keyevent BACK; hear "closes"
press Tetapan 0 3; look; T1=$(pos "Bunyi & getaran"); T2=$(pos "Paparan"); adb logcat -c; adb shell "for k in 1 2 3 4 5 6 7 8; do input tap $T1; input tap $T2; done"; hear "16 quick taps"
for k in "One UI 8" "Nothing OS" "iOS 27"; do press Tetapan 0 3; seek3 "Tema OS" 200; sleep 2; adb logcat -c; press "$k" 0 5; hear "theme $k"; shot "th${k%% *}" 0; for z in 1 2 3; do adb shell input keyevent BACK; sleep 1; done; done
adb shell input keyevent HOME; sleep 2; tab Aplikasi; adb logcat -c; press Calendar 0 4; hear "app opens"; adb shell input keyevent HOME; sleep 3; hear "back from the app"
adb shell cmd media_session volume --stream 2 --set 0 >/dev/null; sleep 2; adb shell dumpsys audio | grep -A3 "Ringer mode:" | tr "\n" " " | sed 's/^/LQ note /'; adb logcat -c; tab Muzik; tab Utama; hear "while silent"; adb shell cmd media_session volume --stream 2 --set 5 >/dev/null; sleep 2; adb logcat -c; tab Muzik; hear "ringer on again"
adb shell dumpsys media.audio_flinger | grep -c "com.cinematic" | sed 's/^/LQ note flinger lines /'; adb shell dumpsys audio | grep -iE "focus" | grep -i cinematic | head -3 | sed 's/^/LQ note focus /'; adb shell dumpsys meminfo $P | grep -m1 TOTAL | sed 's/^/LQ note /'
adb logcat -b crash -d | grep -A8 "Process: $P" | cut -c1-240 | head -20 | sed 's/^/LQ CRASH /'
elif [ "$FOCUS" = v97 ]; then
film2(){ adb exec-out cat /sdcard/$1.mp4 > /tmp/v.mp4; base64 -w 60000 /tmp/v.mp4 | nl -ba | while read n d; do echo "VID a${API}_$1 $n $d"; done; }
again(){ adb shell am force-stop $P; adb shell pm clear $P >/dev/null; sleep 2; adb shell am start -W -n $P/.MainActivity >/dev/null; sleep 11; }
for k in 1 2 3; do again; adb shell input swipe 640 400 640 400 1240; adb shell dumpsys gfxinfo $P reset >/dev/null; sleep 7; adb shell dumpsys gfxinfo $P | grep -E "Total frames|percentile:" | tr '\n' ' ' | sed "s/^/LQ note gfx $k /"; echo; sleep 6; done
again; adb shell "screenrecord --size 960x600 --bit-rate 4000000 --time-limit 13 /sdcard/ma.mp4" & sleep 2; adb shell input swipe 640 400 640 400 1240; wait; film2 ma
adb logcat -d -s CineOpening | grep Cine | tail -5 | sed 's/^/LQ note /'; adb logcat -b crash -d | grep -A8 "Process: $P" | cut -c1-240 | head -20 | sed 's/^/LQ CRASH /'
elif [ "$FOCUS" = v95 ]; then
film2(){ adb exec-out cat /sdcard/$1.mp4 > /tmp/v.mp4; base64 -w 60000 /tmp/v.mp4 | nl -ba | while read n d; do echo "VID a${API}_$1 $n $d"; done; }
adb shell input swipe 640 400 640 400 1300; sleep 20; adb shell input keyevent HOME; sleep 2; press Tetapan 0 3; press "Skrin kunci" 0 3; press "Papar bila skrin dihidupkan" 0 2; for z in 1 2 3; do adb shell input keyevent BACK; sleep 1; done
adb shell svc power stayon false; adb shell locksettings set-disabled false; adb shell settings put secure enabled_accessibility_services $P/$P.EdgeGuard; adb shell settings put secure accessibility_enabled 1; sleep 6
for k in ja jb; do tab Utama; sleep 2; adb shell input keyevent 223; sleep 7; adb shell input keyevent 224; sleep 2; adb shell dumpsys window | grep -m1 mCurrentFocus | sed "s/^/LQ note $k /"; adb shell "screenrecord --size 960x600 --bit-rate 4000000 --time-limit 7 /sdcard/$k.mp4" & sleep 2; adb shell input swipe 640 700 640 150 250; wait; film2 $k; look; has "Home $k" "Utama"; done
adb shell svc power stayon true; adb logcat -b crash -d | grep -A8 "Process: $P" | cut -c1-240 | head -20 | sed 's/^/LQ CRASH /'
elif [ "$FOCUS" = v94 ]; then
film2(){ adb exec-out cat /sdcard/$1.mp4 > /tmp/v.mp4; base64 -w 60000 /tmp/v.mp4 | nl -ba | while read n d; do echo "VID a${API}_$1 $n $d"; done; }
film(){ adb shell "screenrecord --size 960x600 --bit-rate 4000000 --time-limit $2 /sdcard/$1.mp4" & sleep 1; }
gfx(){ adb shell dumpsys gfxinfo $P | grep -E "Total frames|Janky frames:|percentile:" | tr '\n' ' ' | sed "s/^/LQ note gfx $1 /"; echo; adb shell dumpsys gfxinfo $P framestats | grep -E "^[0-9]+,[0-9]{6,}" | tail -120 | awk -F, -v n=$1 '$1==0{u=($11-$6)/1e6; r=($14-$12)/1e6; if(u>=0&&u<5000){a[c]=u; b[c]=r; su+=u; sr+=r; c++}} END{printf "LQ note ui %s frames %d ui-mean %.1f render-mean %.1f\n",n,c,su/c,sr/c}'; }
sleep 10
for k in 1 2 3; do adb shell am force-stop $P; adb shell run-as $P rm -f shared_prefs/opening.xml; adb shell am start -W -n $P/.MainActivity >/dev/null; sleep 9; adb shell input swipe 640 400 640 400 1230; adb shell dumpsys gfxinfo $P reset >/dev/null; sleep 6; gfx film$k; sleep 14; done
[ -n "$ONLYGFX" ] || {
adb shell am force-stop $P; adb shell run-as $P rm -f shared_prefs/opening.xml; adb shell am start -W -n $P/.MainActivity >/dev/null; sleep 8; film ia 12; adb shell input swipe 640 400 640 400 1300; wait; film2 ia; sleep 10
press Tetapan 0 3; press Personalisasi 0 2; press "Pembukaan" 0 3; for z in 1 2 3 4; do look; xy=$(pos "Main welcome back"); [ -n "$xy" ] && break; adb shell input swipe 1000 650 1000 250 500; sleep 2; done; film ib 10; adb shell input tap $xy; sleep 3; adb shell input swipe 640 503 640 503 1300; wait; film2 ib
out(){ for z in 1 2 3 4; do adb shell input keyevent BACK; sleep 1; look; grep -q "Cari tetapan\|Personalisasi" /tmp/u.xml || break; done; }
seek3(){ for z in 1 2 3 4 5 6 7 8; do look; xy=$(pos "$1"); [ -n "$xy" ] && { sleep 1; adb shell input tap $xy; sleep 2; return; }; adb shell input swipe 150 650 150 300 450; sleep 2; done; echo "LQ MISSING $1"; }
wear(){ press Tetapan 0 3; if [ -z "$SKIN" ]; then press Personalisasi 0 2; press "Tema OS" 0 3; else seek3 "Tema OS"; fi; press "$1" 0 5; SKIN=1; out; }
tab Utama; press "Hidupkan aircond" 0 2; press "Eco" 0 1
for k in "a:" "b:One UI 8" "c:Nothing OS" "d:iOS 27"; do n=${k%%:*}; [ -n "${k#*:}" ] && wear "${k#*:}"; tab Utama; sleep 6; shot k${n}_ac 0; press "Mode" 0 2; shot k${n}_mode 0; press "Mode" 0 1; press "Air Flow" 0 2; shot k${n}_flow 0; press "Air Flow" 0 1; press "Smart" 0 2; shot k${n}_smart 0; adb shell input keyevent BACK; sleep 1; done
wear "Nothing OS"; tab Filem; sleep 5; shot mv 0; adb shell input swipe 1000 650 1000 250 500; shot mv2 1; tab Muzik; sleep 2; press "Tukar" 0 2; shot mu_pick 0; press "Auto: app yang sedang main" 0 2; shot mu 0
tab Utama; film ic 12; adb shell "cmd notification post -S bigtext -t 'Hanif' pop1 'Jom tengok filem malam ni pukul sembilan di rumah.'"; wait; film2 ic
for i in 1 2 3; do adb shell "cmd notification post -S bigtext -t 'Mesej $i' q$i 'Contoh mesej untuk ujian susunan kad.'"; done; sleep 12
film id 9; adb shell input swipe 200 5 200 430 700; sleep 2; adb shell input keyevent BACK; wait; film2 id; }
adb logcat -b crash -d | grep -A8 "Process: $P" | cut -c1-240 | head -20 | sed 's/^/LQ CRASH /'
elif [ "$FOCUS" = v93 ]; then
film2(){ adb exec-out cat /sdcard/$1.mp4 > /tmp/v.mp4; base64 -w 60000 /tmp/v.mp4 | nl -ba | while read n d; do echo "VID a${API}_$1 $n $d"; done; }
film(){ adb shell "screenrecord --size 960x600 --bit-rate 4000000 --time-limit $2 /sdcard/$1.mp4" & sleep 1; }
foc(){ adb shell dumpsys window | grep -m1 mCurrentFocus | sed "s/^/LQ note $1 /"; }
out(){ for z in 1 2 3 4; do adb shell input keyevent BACK; sleep 1; look; grep -q "Cari tetapan\|Personalisasi" /tmp/u.xml || break; done; }
adb shell am force-stop $P; adb shell run-as $P rm -f shared_prefs/opening.xml; film ha 17; adb shell am start -W -n $P/.MainActivity >/dev/null; sleep 4; shot h_page 0; adb shell input swipe 640 400 640 400 300; sleep 1; adb shell input swipe 640 400 640 400 1300; wait; film2 ha; sleep 14; look; has "Home after the logo" "Utama"
press Tetapan 0 3; press "Skrin kunci" 0 3; press "Papar bila skrin dihidupkan" 0 2; adb shell input keyevent BACK; sleep 1; press Personalisasi 0 2; press "Pembukaan" 0 3; shot op 0; press "Skrin mati sekurang-kurangnya, .*" 0 2; press "1 minit" 0 2; out
adb shell svc power stayon false; adb shell locksettings set-disabled false; adb shell settings put secure enabled_accessibility_services $P/$P.EdgeGuard; adb shell settings put secure accessibility_enabled 1; sleep 6
arrow(){ adb shell input keyevent 223; sleep 75; film $1 13; adb shell input keyevent 224; sleep 4; shot p_$1 0; foc $1; adb shell input swipe 640 503 640 503 1300; wait; film2 $1; look; has "Home after the logo $1" "Utama"; }
arrow hb; tab Utama; sleep 1
adb shell svc power stayon true; wear(){ press Tetapan 0 3; press Personalisasi 0 2; press "Tema OS" 0 3; press "$1" 0 5; }; wear "iOS 27"; press "Cerah atau gelap, .*" 0 2; press "Cerah" 0 4; out; tab Utama; shot l_home 2; adb shell input swipe 1000 650 1000 250 500; shot l_home2 1; tab Aplikasi; shot l_ap 2; adb shell input swipe 1100 5 1100 430 700; sleep 2; shot l_cc 0; adb shell input keyevent BACK; sleep 1; adb shell input keyevent BACK
adb shell svc power stayon false; arrow hc; shot l_end 0
adb logcat -b crash -d | grep -A8 "Process: $P" | cut -c1-240 | head -20 | sed 's/^/LQ CRASH /'
elif [ "$FOCUS" = v91b ]; then
film2(){ adb exec-out cat /sdcard/$1.mp4 > /tmp/v.mp4; base64 -w 60000 /tmp/v.mp4 | nl -ba | while read n d; do echo "VID a${API}_$1 $n $d"; done; }
film(){ adb shell "screenrecord --size 960x600 --bit-rate 3000000 --time-limit $2 /sdcard/$1.mp4" & sleep 1; }
foc(){ adb shell dumpsys window | grep -m1 mCurrentFocus | sed "s/^/LQ note $1 /"; }
sleep 16; adb shell input keyevent HOME; sleep 3; tab Utama
press Tetapan 0 3; press "Skrin kunci" 0 3; press "Papar bila skrin dihidupkan" 0 2; adb shell input keyevent BACK; sleep 1; press Personalisasi 0 2; press "Pembukaan" 0 3; press "Skrin mati sekurang-kurangnya, .*" 0 2; press "1 minit" 0 2; for z in 1 2 3; do adb shell input keyevent BACK; sleep 1; done
adb shell svc power stayon false; adb shell locksettings set-disabled false
adb shell settings put secure enabled_accessibility_services $P/$P.EdgeGuard; adb shell settings put secure accessibility_enabled 1; sleep 6
adb shell dumpsys accessibility | grep -iE "Bound services|EdgeGuard" | head -2 | cut -c1-160 | sed "s/^/LQ note /"
adb shell input keyevent 223; sleep 8; adb shell input keyevent 224; sleep 3; foc short; look; has "short lock keeps the lock face" "Skrin kunci CinematicOS"; shot n1 0; adb shell input swipe 640 700 640 150 250; sleep 3; look; has "swipe opens Home" "Utama"; shot n2 0
adb shell input keyevent 223; sleep 75; film ga 9; adb shell input keyevent 224; wait; film2 ga; foc long; look; hasnt "no lock face after a long lock" "Skrin kunci CinematicOS"; has "Home by itself" "Utama"; shot n3 0
adb shell input keyevent 223; sleep 75; film gb 9; adb shell input keyevent 224; wait; film2 gb; look; has "Home by itself 2" "Utama"
adb shell am start -a android.settings.SETTINGS >/dev/null; sleep 3; adb shell input keyevent 223; sleep 75; film gc 8; adb shell input keyevent 224; wait; film2 gc; foc otherapp; shot n4 0
adb shell am start -n $P/.MainActivity >/dev/null; sleep 5; adb shell locksettings set-pin 1234; adb shell input keyevent 223; sleep 75; adb shell input keyevent 224; sleep 3; foc pin; shot n5 0; adb shell input swipe 640 700 640 150 250; sleep 2; adb shell input text 1234; adb shell input keyevent 66; sleep 7; look; has "Home after the PIN" "Utama"; shot n6 0; adb shell locksettings clear --old 1234; adb shell svc power stayon true
adb logcat -b crash -d | grep -A8 "Process: $P" | cut -c1-240 | head -20 | sed 's/^/LQ CRASH /'
elif [ "$FOCUS" = v92 ]; then
seek3(){ for z in 1 2 3 4 5 6 7 8; do look; xy=$(pos "$1"); [ -n "$xy" ] && { sleep 1; adb shell input tap $xy; sleep 2; return; }; adb shell input swipe 150 650 150 300 450; sleep 2; done; echo "LQ MISSING $1"; }
out(){ for z in 1 2 3 4; do adb shell input keyevent BACK; sleep 1; look; grep -q "Cari tetapan\|Personalisasi" /tmp/u.xml || break; done; }
wear(){ press Tetapan 0 3; if [ -z "$SKIN" ]; then press Personalisasi 0 2; press "Tema OS" 0 3; else seek3 "Tema OS"; fi; press "$1" 0 5; [ "$1" = "CinematicOS Original" ] && SKIN= || SKIN=1; out; }
walk(){ tab Utama; adb shell input keyevent HOME; sleep 2; shot $1_home 0; adb shell input swipe 1000 650 1000 250 500; shot $1_home2 1; adb shell input keyevent HOME; sleep 1; tab Filem; shot $1_mv 6; tab Kids; shot $1_kd 3; tab Muzik; shot $1_mu 4; adb shell input swipe 1000 700 1000 250 500; shot $1_mu2 1; tab Permainan; shot $1_ga 3; tab Aplikasi; shot $1_ap 3
 adb shell input swipe 1100 5 1100 430 700; sleep 2; shot $1_cc 0; adb shell input keyevent BACK; sleep 1; adb shell input keyevent BACK; sleep 1; adb shell input swipe 200 5 200 430 700; sleep 2; shot $1_no 0; adb shell input keyevent BACK; sleep 1; adb shell input keyevent BACK; sleep 1; press Tetapan 0 3; shot $1_set 0; out; }
sleep 9; for i in 1 2; do adb shell "cmd notification post -S bigtext -t 'Hanif $i' n$i 'Jom tengok filem malam ni pukul sembilan di rumah.'"; done
for k in "d:iOS 27" "c:Nothing OS" "b:One UI 8"; do n=${k%%:*}; echo "LQ 330 $n"; wear "${k#*:}"; walk $n; done
styles(){ for s in Pembaris Kapsul Gelombang Dail Kaset Neon Titik; do press Tetapan 0 3; seek3 "Muzik"; look; xy=$(pos "Gaya kawalan.*"); adb shell input tap $xy; sleep 2; press "$s" 0 2; out; tab Muzik; shot $1_$s 1; done; }
styles b; wear "iOS 27"; press Tetapan 0 3; seek3 "Tema OS"; seek3x(){ :; }; press "Cerah atau gelap, .*" 0 2; press "Cerah" 0 4; out; tab Aplikasi; shot l_ap 2; tab Utama; shot l_home 2; tab Muzik; shot l_mu 2; wear "CinematicOS Original"; walk e
adb logcat -b crash -d | grep -A8 "Process: $P" | cut -c1-240 | head -20 | sed 's/^/LQ CRASH /'
elif [ "$FOCUS" = v90 ] || [ "$FOCUS" = v90b ]; then
film2(){ adb exec-out cat /sdcard/$1.mp4 > /tmp/v.mp4; base64 -w 60000 /tmp/v.mp4 | nl -ba | while read n d; do echo "VID a${API}_$1 $n $d"; done; }
film(){ adb shell "screenrecord --size 1280x800 --bit-rate 4000000 --time-limit $2 /sdcard/$1.mp4" & sleep 1; }
bk(){ adb shell input keyevent BACK; sleep 2; look; }
sw(){ adb shell input swipe $1 $2 $3 $4 ${5:-300}; sleep ${6:-2}; look; }
# Every thing that can be pressed, with its place. Later pictures of the same page are held against the first
snap(){ look; python3 - "$1" "$2" <<'PP'
import re,sys,html,json,os
L={}
import xml.etree.ElementTree as E
def walk(e):
    if e.get('clickable')=='true':
        w=[x.get('content-desc') or x.get('text') for x in e.iter() if x.get('content-desc') or x.get('text')]; t=(w or [''])[0]
        b=list(map(int,re.findall(r'-?\d+',e.get('bounds'))))
        if b[2]>b[0] and b[3]>b[1]: L.setdefault(t,[]).append(b)
    for c in e: walk(c)
walk(E.parse('/tmp/u.xml').getroot())
f='/tmp/L_%s.json'%sys.argv[1]
if sys.argv[2]=='first': json.dump(L,open(f,'w')); print('LQ note places kept for',sys.argv[1],sum(map(len,L.values())))
else:
    A=json.load(open(f)); far=[]; n=0
    for t,bs in A.items():
        if not t or re.match(r'\d\d:\d\d$|.* · ',t): continue
        for i,b in enumerate(bs):
            c=(L.get(t) or [])
            if i>=len(c): far.append((t[:26],'gone')); continue
            n+=1; d=max(abs(x-y) for x,y in zip(b,c[i]))
            if d>9: far.append((t[:26],b,c[i]))
    print('LQ',('PASS' if not far else 'FAIL'),'same places',sys.argv[1],sys.argv[2],n,'compared',far[:7])
PP
}
ostheme(){ look; if grep -q 'text="Mata"' /dev/null || [ -n "$SKIN" ]; then side2 "Tema OS"; else press Personalisasi 0 2; press "Tema OS" 0 2; fi; }
wear(){ press Tetapan 0 3; ostheme; press "$1" 0 5; [ "$1" = "CinematicOS Original" ] && SKIN= || SKIN=1; }
# A row in the list on the left, whichever layout it has
side2(){ adb shell input swipe 200 250 200 700 200; sleep 1; for z in 1 2 3 4 5 6; do look; xy=$(pos "$1" 0); if [ -n "$xy" ] && [ "${xy%% *}" -lt 460 ] && [ "${xy#* }" -lt 740 ]; then sleep 1; adb shell input tap $xy; sleep 2; return; fi; adb shell input swipe 200 640 200 330 450; sleep 2; done; echo "LQ MISSING $1"; }
seek3(){ for z in 1 2 3 4 5 6; do look; xy=$(pos "$1"); [ -n "$xy" ] && { sleep 1; adb shell input tap $xy; sleep 2; return; }; adb shell input swipe 150 1000 150 500 450; sleep 2; done; echo "LQ MISSING $1"; }
out(){ for z in 1 2 3; do adb shell input keyevent BACK; sleep 1; look; grep -q "Cari tetapan" /tmp/u.xml || break; done; }
walk(){ tab Utama; sleep 2; shot $1_home 0; snap home $2; sw 1000 650 1000 250 500; shot $1_home2 1; tab Utama; adb shell input keyevent HOME; sleep 2; tab Filem; shot $1_mv 7; snap movies $2; tab Muzik; shot $1_mu 4; tab Permainan; shot $1_ga 5; snap gaming $2; tab Aplikasi; shot $1_ap 4; snap apps $2; sw 1100 5 1100 430 700; shot $1_cc 0; snap control $2; bk; sw 200 5 200 420 700; shot $1_no 0; snap notes $2; bk; }
echo "LQ 300 start"; shot o_ready 0; look; has "button after a start" "Mulakan CinematicOS"
if [ "$FOCUS" = v90 ]; then
film open 13; adb shell input tap 640 400; sleep 3; shot o_long 0; wait; film2 open; look; has "Home after the film" "Utama"; shot o_home 0
adb shell am force-stop $P; back; sleep 3; look; hasnt "only once for a start" "Mulakan CinematicOS"
for i in 1 2; do adb shell "cmd notification post -S bigtext -t 'Hanif $i' n$i 'Jom tengok filem malam ni pukul sembilan di rumah.'"; done
echo "LQ 301 original"; walk a first; press Tetapan 0 3; shot a_set 0; press Personalisasi 0 2; shot a_pers 0; press "Tema OS" 0 3; shot a_os 0; out
for k in "b:One UI 8" "c:Nothing OS" "d:iOS 27"; do n=${k%%:*}; t=${k#*:}; echo "LQ 302 $t"; wear "$t"; shot ${n}_os 0; out; walk $n "$n"; press Tetapan 0 3; shot ${n}_set 0; for q in "Paparan" "Skrin kunci" "Prestasi"; do side2 "$q"; shot "${n}_s$(echo $q | tr -dc A-Za-z)" 1; done; out; hasnt "$t settings close" "Cari tetapan"; done
echo "LQ 303 kept"; adb shell am force-stop $P; back; sleep 4; shot d_again 0; press Tetapan 0 3; look; has "iOS settings after a restart" "Sambungan"; out; wear "CinematicOS Original"; out; walk e back1
else
adb shell input tap 640 400; sleep 9; look
echo "LQ 310 opening in each"; for k in "b:One UI 8" "c:Nothing OS" "d:iOS 27"; do n=${k%%:*}; t=${k#*:}; wear "$t"; side2 "Pembukaan"; shot ${n}_op 0; seek "Main pembukaan"; sleep 1; shot ${n}_ready 0; film ${n}open 11; adb shell input tap 640 400; wait; film2 ${n}open; press Tetapan 0 3; side2 "Pembukaan"; seek "Main welcome back"; shot ${n}_face 0; film ${n}back 6; adb shell input swipe 640 700 640 200 300; wait; film2 ${n}back; done
echo "LQ 311 light"; wear "One UI 8"; seek "Cerah atau gelap, .*"; press "Cerah" 0 4; shot f_set 0; out; shot f_home 0; tab Aplikasi; shot f_ap 3; press Tetapan 0 3; side2 "Pembukaan"; seek "Main pembukaan"; shot f_ready 0; film fopen 11; adb shell input tap 640 400; wait; film2 fopen
echo "LQ 312 a real lock"; adb shell svc power stayon false; press Tetapan 0 3; side2 "Pembukaan"; seek "Skrin mati sekurang-kurangnya, .*"; press "1 minit" 0 2; out; adb shell input keyevent 223; sleep 20; adb shell input keyevent 224; sleep 1; adb shell wm dismiss-keyguard; sleep 3; look; hasnt "short lock plays nothing" "Welcome back|Skrin kunci CinematicOS"; adb shell input keyevent 223; sleep 72; film wake 9; adb shell input keyevent 224; sleep 1; shot g_wake 0; adb shell wm dismiss-keyguard; sleep 1; shot g_wake2 0; wait; film2 wake
echo "LQ 313 portrait"; adb shell svc power stayon true; adb shell settings put system user_rotation 1; sleep 7; look; grep -q "Skrin kunci CinematicOS" /tmp/u.xml && { adb shell input swipe 400 1000 400 300 300; sleep 4; }; for k in "b:One UI 8" "c:Nothing OS" "d:iOS 27"; do n=${k%%:*}; t=${k#*:}; press Tetapan 0 3; shot ${n}p_set 0; seek3 "Tema OS"; press "$t" 0 4; shot ${n}p_os 0; for z in 1 2 3 4; do adb shell input keyevent BACK; sleep 1; look; grep -q "Mata\|Tema OS\|Cari tetapan" /tmp/u.xml || break; done; shot ${n}p_home 1; done; adb shell settings put system user_rotation 0; sleep 4
fi
adb logcat -b crash -d | grep -A8 "Process: $P" | cut -c1-240 | head -20 | sed 's/^/LQ CRASH /'
elif [ "$FOCUS" = v88b ]; then
film2(){ adb exec-out cat /sdcard/$1.mp4 > /tmp/v.mp4; base64 -w 60000 /tmp/v.mp4 | nl -ba | while read n d; do echo "VID a${API}_$1 $n $d"; done; }
film(){ adb shell "screenrecord --size 1280x800 --bit-rate 3000000 --time-limit $2 /sdcard/$1.mp4" & sleep 1; }
adb shell settings put secure enabled_accessibility_services $P/$P.EdgeGuard; adb shell settings put secure accessibility_enabled 1; sleep 3; adb shell am force-stop $P; sleep 1; adb shell settings put secure enabled_accessibility_services $P/$P.EdgeGuard; back; sleep 4; echo "LQ note service $(adb shell dumpsys accessibility | grep -c 'CinematicOS')"
press Tetapan 0 3; film bar1 6; adb shell input tap 640 400; adb shell input swipe 300 3 300 260 500; sleep 1; wait; film2 bar1; adb shell input keyevent BACK; sleep 1; adb shell input keyevent BACK; sleep 2; tab Aplikasi; film bar2 6; adb shell input swipe 1100 3 1100 260 600; sleep 1; shot m_cc 0; wait; film2 bar2; look; has "panel opens through the strip" "Kembangkan panel|Kecilkan panel"
adb logcat -b crash -d | grep -A8 "Process: $P" | cut -c1-240 | head -20 | sed 's/^/LQ CRASH /'
elif [ "$FOCUS" = v86 ]; then
film2(){ adb exec-out cat /sdcard/$1.mp4 > /tmp/v.mp4; base64 -w 60000 /tmp/v.mp4 | nl -ba | while read n d; do echo "VID a${API}_$1 $n $d"; done; }
film(){ adb shell "screenrecord --size 640x400 --bit-rate 2500000 --time-limit $2 /sdcard/$1.mp4" & sleep 1; }
bk(){ adb shell input keyevent BACK; sleep 2; look; }
sw(){ adb shell input swipe $1 $2 $3 $4 ${5:-300}; sleep ${6:-2}; look; }
echo "LQ 200 control center"; tab Utama; sleep 3; shot a_home 0; film cc 6; sw 1100 5 1100 210 900; has "compact opens" "Kembangkan panel"; hasnt "compact has no scenes" 'content-desc="Malam filem"'; wait; film2 cc; shot a_cc1 0
bk; hasnt "back closes compact" "Kembangkan panel"; sw 1100 5 1100 430 700; has "long pull expands" "Kecilkan panel"; has "scenes there" 'Malam filem'; shot a_cc2 0
film cc2 7; sw 1000 640 1000 420 500; has "push up makes it compact" "Kembangkan panel"; sw 1000 400 1000 150 200; hasnt "next push closes" "Kembangkan panel|Kecilkan panel"; wait; film2 cc2
sw 1100 5 1100 430 700; b0=$(adb shell settings get system screen_brightness); look; set -- $(pos "Kecerahan.*" 0 box); adb shell input tap $(( ($1+$3)/2 )) $(( $2+30 )); sleep 2; b1=$(adb shell settings get system screen_brightness); [ "$b0" != "$b1" ]; say $? "brightness $b0 to $b1"
look; set -- $(pos "Kecerahan.*" 0 box); adb shell input swipe $(( ($1+$3)/2 )) $(( $2+30 )) $(( ($1+$3)/2 )) $(( $2+120 )) 500; sleep 1; look; has "bar drag keeps the panel" "Kecilkan panel"; echo "LQ note brightness $(adb shell settings get system screen_brightness)"
xy=$(pos "Kecerahan.*"); adb shell input swipe $xy $xy 900; sleep 2; shot a_br 0; look; has "small window" "Automatik"; bk; hasnt "back closes only the small window" 'text="Automatik"'; has "panel stays" "Kecilkan panel"
press "Auto putar.*" 0 2; echo "LQ note rotation $(adb shell settings get system accelerometer_rotation)"; press "Auto putar.*" 0 2; adb shell settings put system accelerometer_rotation 0; press "Mod pesawat.*" 0 2; shot a_plane 0; bk
press "Pasang aircond" 0 1; press "Lebih sejuk" 0 1; press "Malam filem" 0 3; shot a_scene 0
press "Ubah pintasan" 0 2; shot a_edit 0; set -- $(pos "Lampu suluh.*" 0); echo "LQ note torch $1 $2"; press "Tambah Kamera" 0 2; look; has "camera added" 'content-desc="Kamera"'; k=$(pos "Jangan Ganggu.*"); m=$(pos "Siaran skrin.*"); film order 5; adb shell input swipe $k $m 1200; sleep 2; wait; film2 order; look; echo "LQ note dnd from $k to $m is at $(pos 'Jangan Ganggu.*')"; press "Auto putar.*" 0 2; look; hasnt "key taken away" 'content-desc="Auto putar"'; shot a_edit2 0; press Siap 0 1; bk
echo "LQ 201 notifications"; for i in 1 2 3; do adb shell "cmd notification post -S bigtext -t 'Hanif $i' n$i 'Jom tengok filem malam ni pukul sembilan di rumah. Bawa makanan ringan, dan jangan lupa beritahu yang lain supaya semua orang sampai awal sebelum filem bermula. Nombor $i.'"; done; sleep 9
film note 8; sw 200 5 200 200 900; has "notes compact" "Kembangkan panel"; wait; film2 note; shot b_n1 0; press "3 mesej|4 mesej" 0 2; shot b_n1b 0; press "Kembangkan panel" 0 2; shot b_n2 0; press "Baca kandungan penuh" 0 2; shot b_read 0; has "whole text" "sebelum filem bermula"; bk; hasnt "back closes the text" 'text="Buka Shell"'; has "notes stay" "Kecilkan panel"
press Sejarah 0 2; shot b_past 0; bk; has "back leaves history" "Kecilkan panel"; press "Buang semua|Kosongkan semua|Padam semua" 0 2; shot b_clear 0; look; has "undo offered" "dibuang"; bk; hasnt "back closes notes" "Kecilkan panel"
echo "LQ 202 back"; press "Cari aplikasi" 0 3; shot c_search 0; look; has "search open" 'content-desc="Kembali"'; bk; hasnt "one BACK closes search" 'content-desc="Kembali"'; press "Cari aplikasi" 0 3; adb shell input text clock; sleep 2; shot c_search2 0; bk; bk; hasnt "BACK closes typed search" 'content-desc="Kembali"'
press "Cari aplikasi" 0 3; sw 4 300 420 300 180; hasnt "edge swipe closes search" 'content-desc="Kembali"'; press "Cari aplikasi" 0 3; press Kembali 0 2; look; hasnt "arrow closes search" 'content-desc="Kembali"'
press Tetapan 0 3; shot d_set 0; press Sambungan 0 2; shot d_conn 0; press "Kawalan aircond" 0 3; shot d_ac 0; bk; has "BACK to the group" "Peranti bersambung"; bk; hasnt "BACK closes settings" "Personalisasi"; press Tetapan 0 3; press Prestasi 0 2; press Bateri 0 2; sw 4 400 420 400 180; has "edge swipe to the group" "Storan"; sw 4 400 420 400 180; hasnt "edge swipe closes settings" "Personalisasi"
press Tetapan 0 3; press "Cari tetapan" 0 2; adb shell input text equalizer; sleep 2; shot d_find 0; bk; bk; bk; look; hasnt "BACK from the settings search" "Personalisasi"; press Tetapan 0 3; for n in Paparan "Bunyi & getaran" Notifikasi "Control Center" Media Aplikasi Privasi "Tentang CinematicOS"; do press "$n" 0 2; shot "d_$(echo $n | tr -dc a-zA-Z)" 0; done; press Personalisasi 0 2; press Penampilan 0 2; shot d_look 0; press Kembali 0 1; press Kembali 0 1; press Tutup 0 2
echo "LQ 203 tabs"; film tabs 8; for t in Filem Muzik Apps; do set -- $(python3 -c "print(1)"); done; look; a=$(pos Utama); b=$(pos Filem); adb shell input swipe $a $b 900; sleep 3; wait; film2 tabs; look; echo "LQ note after pulling the mark: $(grep -c 'Pilih app' /tmp/u.xml)"; sleep 8; shot e_mv 0; sw 1100 5 1100 210 600; shot e_mvcc 0; bk; adb shell input swipe 900 650 900 200 400; shot e_mv2 3; tab Muzik; shot e_mu 4; tab Kids; shot e_ki 5; tab Aplikasi; shot e_ap 3; tab Permainan; shot e_ga 3
adb logcat -b crash -d | grep -A8 "Process: $P" | cut -c1-240 | head -20 | sed 's/^/LQ CRASH /'
elif [ "$FOCUS" = v86b ]; then
bk(){ adb shell input keyevent BACK; sleep 2; look; }
sw(){ adb shell input swipe $1 $2 $3 $4 ${5:-300}; sleep ${6:-2}; look; }
echo "LQ 210 light"; press Tetapan 0 3; press Penampilan 0 2; press "Cerah atau gelap, .*" 0 2; press "Cerah|Terang|Sentiasa cerah" 0 4; shot l_look 0; press Sambungan 0 2; shot l_conn 0; press Tutup 0 2; shot l_home 2; sw 1100 5 1100 430 700; shot l_cc 0; bk; sw 200 5 200 420 700; shot l_no 0; bk; for t in Filem Muzik Kids Aplikasi; do tab $t; shot l_$t 5; done; press "Cari aplikasi" 0 3; shot l_search 0; bk
echo "LQ 211 portrait"; tab Utama; adb shell settings put system user_rotation 1; sleep 7; shot p_home 0; sw 650 5 650 210 600; has "portrait compact" "Kembangkan panel"; shot p_cc1 0; bk; sw 650 5 650 440 700; shot p_cc2 0; bk; sw 150 5 150 440 700; shot p_no 0; bk; press Tetapan 0 3; shot p_set 0; press Sambungan 0 2; shot p_set2 0; bk; bk; hasnt "portrait settings closed" "Personalisasi"; adb shell settings put system user_rotation 0; sleep 6
echo "LQ 212 cost"; tab Utama; adb shell dumpsys gfxinfo $P reset >/dev/null; for i in 1 2 3 4 5 6; do adb shell input swipe 1100 5 1100 430 500; sleep 1; adb shell input swipe 1000 700 1000 100 250; sleep 1; done; adb shell dumpsys gfxinfo $P | grep -E "Total frames|Janky|50th|90th|95th" | sed 's/^/LQ note /'
echo "LQ 213 old functions"; for x in $(seq 1 12); do adb shell input swipe 1100 5 1100 300 120; adb shell input keyevent BACK; done; sleep 2; look; hasnt "no panel left after quick opening and closing" "Kembangkan panel|Kecilkan panel"; tab Aplikasi; press Clock 0 4; echo "LQ note front $(adb shell dumpsys activity activities | grep -m1 -i ResumedActivity)"; adb shell input keyevent HOME; sleep 3; back; shot q_back 2
adb logcat -b crash -d | grep -A8 "Process: $P" | cut -c1-240 | head -20 | sed 's/^/LQ CRASH /'
elif [ "$FOCUS" = v85c ]; then
film2(){ adb exec-out cat /sdcard/$1.mp4 > /tmp/v.mp4; base64 -w 60000 /tmp/v.mp4 | nl -ba | while read n d; do echo "VID a${API}_$1 $n $d"; done; }
film(){ adb shell "screenrecord --size 640x400 --bit-rate 2500000 --time-limit $2 /sdcard/$1.mp4" & sleep 1; }
echo "LQ 180 light"; press Tetapan 0 3; side "Penampilan"; press "Cerah atau gelap, .*" 0 2; look; xy=$(pos "Cerah|Terang|Sentiasa cerah"); echo "LQ note light at $xy"; shot a_0 0; film spread 6; [ -n "$xy" ] && adb shell input tap $xy; wait; film2 spread; shot a_1 0; side "Gerakan dan sentuhan"; look; xy=$(pos "Control Center" 0); for k in 0 1; do look; xy=$(pos "Control Center" $k); [ -n "$xy" ] && [ "${xy%% *}" -gt 400 ] && adb shell input tap $xy; done; sleep 1; press "Titisan air" 0 2; shot a_2 0; shut; tab Utama; shot a_home 2; film drop 7; adb shell input swipe 1100 30 1100 450 300; wait; film2 drop; shot a_cc 0; adb shell input keyevent BACK; sleep 2; tab Aplikasi; shot a_apps 4; tab Filem; shot a_mv 8; tab Muzik; shot a_mus 5; down 200; shot a_nt 2; adb shell input keyevent BACK; sleep 1
echo "LQ 181 app lock"; adb shell locksettings set-pin 1234 >/dev/null; press Tetapan 0 3; side "Pembantu pintar"; seek "Pilih app"; seek "Clock"; shot b_1 0; shut; tab Aplikasi; sleep 3; press Clock 0 4; echo "LQ note front after pressing a locked app: $(top)"; adb shell input text 1234; adb shell input keyevent 66; sleep 5; echo "LQ note front after the PIN: $(top)"; adb shell am start -n $P/.MainActivity >/dev/null; sleep 3; adb shell locksettings clear --old 1234 >/dev/null
echo "LQ 182 icons on light"; press Tetapan 0 3; side "Utama dan ikon"; press "Pek ikon, .*" 0 2; seek "Liquid Glass"; shut; tab Aplikasi; shot c_apps 5
elif [ "$FOCUS" = v85b ]; then
film2(){ adb exec-out cat /sdcard/$1.mp4 > /tmp/v.mp4; base64 -w 60000 /tmp/v.mp4 | nl -ba | while read n d; do echo "VID a${API}_$1 $n $d"; done; }
film(){ adb shell "screenrecord --size 640x400 --bit-rate 2500000 --time-limit $2 /sdcard/$1.mp4" & sleep 1; }
has(){ look; [ -n "$(pos "$1")" ]; say $? "$2"; }
echo "LQ 170 drop"; press Tetapan 0 3; side "Gerakan dan sentuhan"; press "Control Center" 1 1; press "Titisan air" 0 2; shut; down 1100; shot a_cc1 4; adb shell input keyevent BACK; sleep 2; film cc 6; adb shell input swipe 1100 30 1100 450 300; wait; film2 cc; shot a_cc2 0; adb shell input keyevent BACK; sleep 2
echo "LQ 171 menu"; tab Aplikasi; sleep 5; look; xy=$(pos Contacts); film menu 5; adb shell input swipe $xy $xy 900; sleep 1; shot b_menu 1; wait; film2 menu; has "Nyahpasang|Buka" "menu of an app"; adb shell input keyevent BACK; sleep 1; press Filem 1 2; shot b_grp 0
echo "LQ 172 helpers"; press Tetapan 0 3; side "Pembantu pintar"; shot f_1 0; for n in 2 3 4 5; do adb shell input swipe 900 650 900 130 500; sleep 2; shot f_$n 0; done
side "Penampilan"; shot g_1 0; seek "Cerah" no; look; xy=$(pos "Cerah"); echo "LQ note light at $xy"; film spread 5; [ -n "$xy" ] && adb shell input tap $xy; wait; film2 spread; shot g_light 0; shut; shot g_home 1; down 1100; shot g_cc 3; adb shell input keyevent BACK; sleep 2; tab Aplikasi; shot g_apps 4
echo "LQ 173 lock"; press Tetapan 0 3; side "Skrin kunci"; seek "Papar bila skrin dihidupkan"; sleep 2; shot h_1 0; shut; tab Utama; sleep 3; adb shell svc power stayon false; adb shell input keyevent 223; sleep 4; adb shell input keyevent 224; sleep 4; echo "LQ note front $(top)"; adb exec-out screencap -p > /tmp/s.png; convert /tmp/s.png -resize 900x -quality 60 /tmp/s.jpg; echo "SHOT a${API}_h_lock $(base64 -w0 /tmp/s.jpg)"; film lock 6; adb shell input swipe 640 700 640 200 1200; wait; film2 lock; sleep 1; echo "LQ note front $(top)"; shot h_open 0
elif [ "$FOCUS" = v85 ]; then
film2(){ adb exec-out cat /sdcard/$1.mp4 > /tmp/v.mp4; base64 -w 60000 /tmp/v.mp4 | nl -ba | while read n d; do echo "VID a${API}_$1 $n $d"; done; }
film(){ adb shell "screenrecord --size 640x400 --bit-rate 2500000 --time-limit $2 /sdcard/$1.mp4" & sleep 1; }
has(){ look; [ -n "$(pos "$1")" ]; say $? "$2"; }
echo "LQ 160 icons and widgets"; tab Utama; sleep 2; shot a_home 0; adb shell input swipe 1000 700 1000 180 500; sleep 3; shot a_day 0; adb shell input swipe 1000 700 1000 180 500; sleep 3; shot a_wid 0; press Tetapan 0 3; side "Utama dan ikon"; shot a_ip 0; press "Pek ikon, .*" 0 2; shot a_ip1 0; seek "Liquid Glass"; sleep 4; shot a_ip2 0; shut; tab Aplikasi; sleep 5; shot a_apps 0
look; xy=$(pos "Permainan|Lain-lain"); echo "LQ note group at $xy"; [ -n "$xy" ] && adb shell input tap $xy; sleep 2; shot a_grp 0; press Semua 0 2; look; xy=$(pos Contacts); film menu 5; adb shell input swipe $xy $xy 900; sleep 1; shot b_menu 0; wait; film2 menu; has "Buka" "menu of an app"; adb shell input keyevent BACK; sleep 1
echo "LQ 161 passages"; film tabs 7; adb shell input tap 160 38; wait; film2 tabs; press Tetapan 0 3; side "Gerakan dan sentuhan"; shot c_mot 0; press "Zoom" 0 2; press "Control Center" 0 1; press "Titisan air" 0 2; shot c_mot2 0; shut; tab Utama; film cc 6; adb shell input swipe 1100 30 1100 450 300; wait; film2 cc; sleep 1; shot c_cc 0
look; xy=$(pos "Kecerahan.*"); set -- $xy; b0=$(adb shell settings get system screen_brightness); adb shell input tap $(( $1 + 180 )) $2; sleep 2; b1=$(adb shell settings get system screen_brightness); [ "$b0" != "$b1" ]; say $? "brightness bar sets the tablet ($b0 to $b1)"; press "Penjimat bateri" 0 2; adb shell input keyevent BACK; sleep 2; has "Kelantangan.*" "back closes the small window only"
press "Pasang aircond" 0 1; press "Lebih sejuk" 0 1; press "Malam filem" 0 3; shot c_scene 0; echo "LQ note brightness $(adb shell settings get system screen_brightness)"; adb shell input keyevent BACK; sleep 2
adb shell settings put system user_rotation 1; sleep 7; adb shell input swipe 650 30 650 500 300; sleep 3; shot c_port 0; adb shell input keyevent BACK; sleep 1; adb shell settings put system user_rotation 0; sleep 6
echo "LQ 162 message card"; tab Utama; sleep 2; film pop 7; adb shell "cmd notification post -S bigtext -t 'Hanif' t9 'Jom tengok filem malam ni, pukul sembilan di rumah'"; sleep 2; shot d_pop 0; wait; film2 pop; sleep 4; has "Mesej baharu dari.*" "card gone after its time (should fail)"; down 200; shot d_nt 0; press "Padam semua" 0 1; has "Batal" "undo bar"; press "Batal" 0 2; shot d_undo 0; press "Padam semua" 0 8; n=$(adb shell dumpsys notification --noredact | grep -c "tag=t9"); echo "LQ note message t9 left $n"; adb shell input keyevent BACK; sleep 1
echo "LQ 163 search"; press "Cari.*" 0 3; adb shell input text "aircond%s21"; sleep 2; shot e_s1 0; press "Tetapkan aircond ke 21.*" 0 2; press "Cari.*" 0 3; adb shell input text "15*12"; sleep 2; has "= 180" "sum in the search"; shot e_s2 0; adb shell input keyevent BACK; sleep 1; adb shell input keyevent BACK; sleep 2; tab Utama; sleep 2; shot e_air 0
echo "LQ 164 helpers"; press Tetapan 0 3; side "Pembantu pintar"; shot f_1 0; adb shell input swipe 900 650 900 150 500; sleep 2; shot f_2 0; adb shell input swipe 900 650 900 150 500; sleep 2; shot f_3 0; adb shell input swipe 900 650 900 150 500; sleep 2; shot f_4 0; side "Penampilan"; shot f_5 0; look; xy=$(pos "Cerah"); film spread 5; [ -n "$xy" ] && adb shell input tap $xy; wait; film2 spread; shot f_light 0; shut; tab Utama; sleep 2; shot f_lhome 0; down 1100; shot f_lcc 0; adb shell input keyevent BACK; sleep 1; tab Aplikasi; sleep 3; shot f_lapps 0
echo "LQ 165 lock"; press Tetapan 0 3; side "Skrin kunci"; shot g_1 0; look; xy=$(pos "Guna skrin kunci CinematicOS|Hidupkan skrin kunci|Skrin kunci CinematicOS|Guna.*skrin kunci.*"); echo "LQ note lock switch $xy"; [ -n "$xy" ] && adb shell input tap $xy; sleep 2; shot g_2 0; shut; tab Utama; sleep 2; adb shell input keyevent 26; sleep 3; adb shell input keyevent 224; sleep 3; echo "LQ note front $(top)"; shot g_lock 0; film lock 6; adb shell input swipe 640 700 640 200 900; wait; film2 lock; sleep 1; echo "LQ note front $(top)"; shot g_open 0
tab Utama; sleep 2; cost home 15; tab Aplikasi; sleep 2; cost apps 15; echo "LQ note receivers $(adb shell dumpsys package $P | grep -cE 'AcClockReceiver|MoodReceiver')"
elif [ "$FOCUS" = v83 ]; then
slp(){ look; XY=$(pos "$1"); echo "LQ note hold $1 at $XY"; adb shell input swipe $XY $XY 900; }
echo "LQ 150 clear glass"; tab Utama; sleep 3; shot a_home 0; tab Aplikasi; sleep 3; shot a_apps 0; press Tetapan 0 3; side "Ikon"; sleep 1; shot a_ikon 0; seek "Liquid Glass" 0; sleep 3; shot a_ikon2 0; shut; back; tab Aplikasi; sleep 4; shot a_clear 0; tab Utama; sleep 3; shot a_home2 0; adb shell input swipe 1280 1400 1280 600 500; shot a_widgets 2; adb shell input swipe 1280 600 1280 1400 500
echo "LQ 151 control center"; down 1100; shot b_cc 1; look; xy=$(pos "Kecerahan.*"); echo "LQ note brightness bar $xy"; b0=$(adb shell settings get system screen_brightness); set -- $xy; adb shell input tap $(( $1 + 260 )) $2; sleep 2; b1=$(adb shell settings get system screen_brightness); [ "$b0" != "$b1" ]; say $? "brightness bar sets the tablet ($b0 to $b1)"
look; xy=$(pos "Kelantangan.*"); set -- $xy; adb shell input tap $(( $1 - 220 )) $2; sleep 2; shot b_bars 0; adb shell dumpsys audio | grep -A4 "STREAM_MUSIC:" | tr -d '\r' | head -5 | sed 's/^/LQ note /'
slp "Kelantangan.*"; shot b_snd 2; look; [ -n "$(pos Getar)" ]; say $? "sound window"; press OK 0 1; slp "Mod gelap.*"; shot b_dark 2; press OK 0 1; slp "Kecerahan.*"; shot b_br 2; press OK 0 1; press "Bluetooth, lagi" 0 2; shot b_bt 0; press OK 0 1; press "Mod kapal terbang.*" 0 2; shot b_plane 0; press OK 0 1; press "Penjimat bateri" 0 2; shot b_bat 0; adb shell input keyevent BACK; sleep 1; look; [ -n "$(pos 'Kelantangan.*')" ]; say $? "back closes the window only"
press "Pasang aircond" 0 1; press "Lebih sejuk" 0 1; press "Malam filem" 0 3; shot b_scene 0; echo "LQ note brightness after movie night $(adb shell settings get system screen_brightness)"; adb shell input keyevent BACK; sleep 2; tab Utama; shot b_after 2; down 200; shot c_nt 1; adb shell input keyevent BACK; sleep 1
adb shell settings put system user_rotation 1; sleep 6; down 1100; shot b_port 1; adb shell input keyevent BACK; adb shell settings put system user_rotation 0; sleep 5
echo "LQ 152 movies"; tab Filem; sleep 12; shot d_mv 0; press "Pilih app.*" 0 2; shot d_list 0; press "Netflix|Viu|iQIYI" 0 6; shot d_mv2 0; look; [ -n "$(pos 'Pilih app.*')" ]; say $? "movie app pill"
echo "LQ 153 settings"; press Tetapan 0 3; shot e_main 0; side "Kertas dinding"; shot e_wall 0; press "Jambatan Terengganu" 0 4; shot e_wall2 0; side "Kaca"; shot e_glass 0; side "Home dan aircond"; shot e_home 0; xy=$(pos ".*, .*"); shut; back; tab Aplikasi; sleep 3; shot e_apps 0; tab Utama; sleep 2; shot e_hb 0; tab Muzik; sleep 4; shot f_mus 0; tab Utama; sleep 2; cost home 15; down 1100; sleep 2; cost cc 15; adb shell input keyevent BACK
elif [ "$FOCUS" = v82 ]; then
Y=com.google.android.apps.youtube.music
mst(){ adb shell dumpsys media_session | grep -A14 "package=$1" | grep -oE "state=PlaybackState \{state=[0-9]+" | grep -oE "[0-9]+$" | head -1; }
till(){ for z in $(seq 1 $3); do [ "$(mst $1)" = "$2" ] && { echo "LQ PASS $4 after about $((z-1)) s"; return; }; sleep 1; done; echo "LQ FAIL $4, state $(mst $1), front $(top)"; }
stop82(){ adb shell input keyevent KEYCODE_MEDIA_PAUSE; sleep 2; }
echo "LQ 140 music after a long pause"; tab Muzik; sleep 4; adb shell settings put global ujian_mod biasa; look; xy=$(pos "Jeda|Main"); echo "LQ note key at $xy state $(mst $Y)"; shot a_play 0
adb shell input tap $xy; till $Y 2 6 "pause"; adb shell input tap $xy; till $Y 3 6 "play after a short pause"
echo "LQ 141 stream ran out"; adb shell settings put global ujian_mod sangkut; adb shell input tap $xy; till $Y 2 6 "pause"; adb shell input tap $xy; sleep 1; echo "LQ note loading state $(mst $Y)"; till $Y 3 14 "play from endless loading"
echo "LQ 142 app closed by the tablet"; adb shell settings put global ujian_mod biasa; adb shell input tap $xy; sleep 2; adb shell am force-stop $Y; sleep 4; echo "LQ note state gone: $(mst $Y)"; shot a_gone 0; look; xz=$(pos "Main"); echo "LQ note key now $xz"; adb shell input tap $xz; till $Y 3 14 "play after the app was closed"; echo "LQ note front $(top)"
echo "LQ 143 player does not answer"; sleep 2; look; xy=$(pos "Jeda|Main"); adb shell input tap $xy; sleep 2; adb shell settings put global ujian_mod pekak; adb shell input tap $xy; for z in $(seq 1 25); do case "$(top)" in *$Y*) break;; esac; sleep 1; done; echo "LQ note opened after $z s: $(top)"; sleep 2; adb shell settings put global ujian_mod biasa; till $Y 3 8 "play goes on once the app is in front"; back; sleep 3; shot a_back 0
echo "LQ 144 inside the container"; adb uninstall $Y >/dev/null; adb shell am start -n $G/test.Inner --es app YouTubeMusic >/dev/null; sleep 4; back; tab Muzik; sleep 3; echo "LQ note container state $(mst $G)"; look; xy=$(pos "Jeda|Main"); adb shell input tap $xy; till $G 2 6 "pause in the container"; adb shell input tap $xy; till $G 3 8 "play in the container"
adb shell input tap $xy; sleep 2; adb shell am force-stop $G; sleep 4; shot a_box 0; look; xz=$(pos "Main"); adb shell input tap $xz; sleep 9; echo "LQ note after the container was closed, front: $(top)"; case "$(top)" in *$G*) say 0 "the container is opened instead of nothing";; *) say 1 "the container is opened instead of nothing";; esac
adb logcat -d -s UjiMuzik:I | tail -12 | cut -c1-120 | sed "s/^/LQ note /"; adb logcat -d | grep "START u0" | tail -5 | cut -c1-200 | sed "s/^/LQ note /"; adb shell settings delete global ujian_mod
echo "LQ 145 bedrooms"; tab Utama; press Tetapan 0 3; side "Kertas dinding"; shot r_page 0; press "KL waktu malam" 0 4; shot r_page2 0; shut; back; tab Utama; sleep 2; shot r_kl 0; down 1100; shot r_cc 0; adb shell input keyevent BACK
press Tetapan 0 3; side "Kertas dinding"; press "KL waktu senja" 0 4; shut; back; shot r_dusk 0; adb shell settings put system user_rotation 1; sleep 6; shot r_port 0; adb shell settings put system user_rotation 0; sleep 4; cost room 15
press "Hidupkan aircond" 0 2; look; xy=$(pos "Lebih sejuk"); [ -z "$xy" ] && { press "Suhu.*" 0 1; look; xy=$(pos "Lebih sejuk"); }; echo "LQ note cooler at $xy"; for z in $(seq 1 10); do adb shell input tap $xy; sleep 0.2; done; shot r_cold 2; cost cold 15; press "Suhu.*" 0 1; look; xy=$(pos "Lebih panas"); echo "LQ note warmer at $xy"; for z in $(seq 1 18); do adb shell input tap $xy; sleep 0.2; done; shot r_warm 3; cost warm 15
elif [ "$FOCUS" = v81 ]; then
film2(){ adb exec-out cat /sdcard/$1.mp4 > /tmp/v.mp4; base64 -w 60000 /tmp/v.mp4 | nl -ba | while read n d; do echo "VID a${API}_$1 $n $d"; done; }
echo "LQ 131 panels"; tab Utama; sleep 2; down 1100; shot b_cc 0; press "Mod gelap.*" 0 3; press "Mod gelap.*" 0 2; adb shell input keyevent BACK; sleep 1; down 200; shot b_nt 0; adb shell input keyevent BACK; sleep 1; tab Filem; sleep 12; shot d_1 0; press Tetapan 0 3; side "Gerakan dan sentuhan"; seek "Lembut" no; shot d_2 0; shut; back
adb shell settings put system user_rotation 1; sleep 6; tab Muzik; sleep 4; shot p_1 0; down 700; shot p_2 0; adb shell input keyevent BACK; adb shell settings put system user_rotation 0; sleep 4
echo "LQ 133 drop over the app"; tab Aplikasi; sleep 2; look; xy=$(pos Contacts); hy=$(pos "Netflix"); ta=$(pos Aplikasi); adb shell settings put secure enabled_accessibility_services $P/$P.EdgeGuard; adb shell settings put secure accessibility_enabled 1; sleep 5; echo "LQ note service $(adb shell dumpsys accessibility | grep -c 'EdgeGuard')"
adb shell "screenrecord --size 640x400 --bit-rate 2500000 --time-limit 8 /sdcard/over.mp4" & sleep 1; adb shell input tap $xy; sleep 1; echo "LQ note layers now $(adb shell dumpsys window windows | grep -cE 'ACCESSIBILITY_OVERLAY')"; wait; echo "LQ note opened $(top) layers after $(adb shell dumpsys window windows | grep -cE 'ACCESSIBILITY_OVERLAY')"; film2 over
adb shell input keyevent HOME; sleep 4; shot o_back 0; adb shell "screenrecord --size 640x400 --bit-rate 2500000 --time-limit 9 /sdcard/heavy.mp4" & sleep 1; adb shell input tap $hy; wait; echo "LQ note opened $(top)"; film2 heavy; adb shell settings put secure accessibility_enabled 0; adb shell settings delete secure enabled_accessibility_services
elif [ "$FOCUS" = v80a ]; then
echo "LQ 100 aircond"; tab Utama; sleep 3; shot a_1 0; look; has "name" 'text="coway"'; has "the modes" 'text="Mode"'; hasnt "no widgets in sight" "Tambah widget"; hasnt "no made up room temperature" 'text="Bilik [0-9]+'; press "Hidupkan aircond"; press "Suhu .*tekan untuk ubah" 0 1; shot a_big 0; press "Lebih panas" 0 1; press "Lebih panas" 0 1; look; has "two degrees up" 'text="26"'; sleep 7; shot a_small 0; press "Suhu 26.*tekan untuk ubah" 0 1; adb shell input swipe 640 330 360 332 500; sleep 1; look; echo "LQ note after sliding $(grep -oE 'text="(1[6-9]|2[0-9]|3[01])"' /tmp/u.xml | tr '\n' ' ')"; shot a_cold 0
press Mode 0 1; shot a_mode 0; press Dry 0 1; look; press Cool 0 1; press "Air Flow" 0 1; sleep 1; shot a_air 0; press "Atas bawah Middle" 0 1; press "Kiri kanan Left" 0 1; shot a_air2 0; press "Air Flow" 0 1; press Smart 0 1; shot a_more 0; press Buzzer 0 1; press Timer 0 1; shot a_timer 0; adb shell input keyevent BACK; press High 0 1; sleep 6; shot a_end 0; cost "aircond resting" 15
echo "LQ 101 dashboard"; adb shell input swipe 300 700 300 200 500; sleep 2; shot b_1 0; look; has "dashboard" "Papan pemuka"; adb shell input swipe 300 700 300 260 500; sleep 2; shot b_2 0; look; has "quick settings" "Tetapan pantas"; adb shell input swipe 300 200 300 780 300; adb shell input swipe 300 200 300 780 300; sleep 1
echo "LQ 102 water drop"; tab Aplikasi; sleep 2; shot c_apps 0; adb shell "screenrecord --size 640x400 --bit-rate 2500000 --time-limit 14 /sdcard/w.mp4" & sleep 2; look; xy=$(pos Contacts); adb shell input tap $xy; sleep 3; echo "LQ note opened $(top)"; adb shell input keyevent HOME; sleep 3; wait; sleep 1; adb exec-out cat /sdcard/w.mp4 > /tmp/v.mp4; base64 -w 60000 /tmp/v.mp4 | nl -ba | while read n d; do echo "VID a${API}_water $n $d"; done
tab Aplikasi; look; xy=$(pos "Netflix|YouTube Kids|bilibili|TubeUji"); echo "LQ note heavy app at $xy"; adb shell "screenrecord --size 640x400 --bit-rate 2500000 --time-limit 10 /sdcard/h.mp4" & sleep 1; adb shell dumpsys gfxinfo $P reset >/dev/null; adb shell input tap $xy; sleep 5; echo "LQ note frames of the light: $(adb shell dumpsys gfxinfo $P | tr -d '\r' | grep -E 'Total frames|Janky frames|percentile' | head -6 | sed 's/  */ /g' | tr '\n' ' ')"; echo "LQ note opened $(top)"; wait; sleep 1; adb exec-out cat /sdcard/h.mp4 > /tmp/v.mp4; base64 -w 60000 /tmp/v.mp4 | nl -ba | while read n d; do echo "VID a${API}_heavy $n $d"; done; back
echo "LQ 103 music"; tab Muzik; sleep 9; shot d_1 0; look; has "from" "Dimainkan dari|Pilih satu lagu"; adb shell "screenrecord --size 640x400 --bit-rate 2500000 --time-limit 9 /sdcard/n.mp4" & sleep 1; press Seterusnya 0 1; wait; sleep 1; adb exec-out cat /sdcard/n.mp4 > /tmp/v.mp4; base64 -w 60000 /tmp/v.mp4 | nl -ba | while read n d; do echo "VID a${API}_song $n $d"; done; shot d_2 0; cost "music" 15; tab Filem; sleep 13; shot e_1 0; press Butiran 0 2; shot e_2 0
elif [ "$FOCUS" = v80c ]; then
names(){ look; echo "LQ note $1: $(grep -oE '(text|content-desc)="[^"]{1,40}"' /tmp/u.xml | cut -d'"' -f2 | tr '\n' '|' | cut -c1-900)"; }
echo "LQ 120 aircond by hand"; tab Utama; sleep 2; press "Hidupkan aircond"; names start; adb shell input tap 100 767; sleep 2; names air; shot a_air 0; has "the card is open" "Atas bawah Middle"; press "Atas bawah Middle" 0 1; press "Kiri kanan Left" 0 1; shot a_air2 0; look; has "directions" "Middle, Left"; adb shell input tap 100 767; sleep 2; look; hasnt "closed again" "Atas bawah Middle"; press Smart 0 1; press Buzzer 0 1; shot a_more 0; look; press Timer 0 1; look; b=($(pos Timer 0 box)); adb shell input keyevent BACK; sleep 1; press "Smart|Tutup" 0 1
adb shell input tap 60 645; sleep 1; adb shell input swipe 626 407 300 409 700; sleep 8; shot a_ice 0; press "Tutup aircond" 0 1; look; has "off" "Hidupkan aircond"; cost "home resting" 15
elif [ "$FOCUS" = v80b ]; then
echo "LQ 110 settings"; adb shell dumpsys gfxinfo $P reset >/dev/null; press Tetapan 0 4; echo "LQ note opening the settings: $(adb shell dumpsys gfxinfo $P | tr -d '\r' | grep -E 'Total frames|Janky frames|percentile' | head -6 | sed 's/  */ /g' | tr '\n' ' ')"; shot s_1 0; side Penampilan; shot s_app 0; press "Tema Klasik" 0 2; shot s_classic 0; shut; back; tab Utama; sleep 2; shot s_chome 0; tab Aplikasi; shot s_capps 0; tab Muzik; sleep 3; shot s_cmus 0; press Tetapan 0 3; side Penampilan; press "Liquid Glass" 0 2; seek "Clear Glass"; shot s_clear 0; seek "Tinted Glass"; shot s_tint 0; seek "Frosted Glass"; adb shell input swipe 1180 200 1180 700 200; adb shell input swipe 1180 200 1180 700 200; sleep 1; seek Cerah; sleep 1; shot s_light 0; seek "Ikut warna"
side "Gerakan dan sentuhan"; shot s_motion 0; side "Kertas dinding"; shot s_wall 0; side "Kawalan aircond"; shot s_ac 0; side "Skrin kunci"; shot s_lock 0; press "Buka penyunting" 0 4; shot k_1 0; press "Puncak salji" 0 2; shot k_2 0; press Planet 0 2; shot k_3 0; press "Lihat penuh" 0 2; shot k_full 0; adb shell input keyevent BACK; sleep 2; shut; back
echo "LQ 111 controls and notifications"; tab Utama; sleep 1; down 1100; look; shot x_1 0; has "controls" "Semua kelantangan"; has "notifications beside them" "Tetapan notifikasi"; shut; back; tab Utama; press Tetapan 0 3; side Penampilan; press "Tema Klasik" 0 1; adb shell am force-stop $P; back; sleep 4; look; shot x_kept 0; press Tetapan 0 3; side Penampilan; press "Liquid Glass" 0 1; shut; back; adb shell settings put system user_rotation 1; sleep 6; tab Utama; shot p_1 0; tab Muzik; sleep 3; shot p_2 0; tab Aplikasi; shot p_3 0; adb shell settings put system user_rotation 0; sleep 4
elif [ "$FOCUS" = v68home ]; then
echo "LQ 80 aircond"; tab Utama; sleep 3; shot h_1 0; look; has "the panel is there" "More Functions"; has "says it is a demo" "Demo / Tidak disambung"; hasnt "no app preview" "Pilih aplikasi|Lihat di sini"; press "Hidupkan aircond"; look; has "nothing was sent is said" "tiada isyarat dihantar|Demo / Tidak"; has "on" 'content-desc="Tutup aircond"'
press "Lebih panas"; look; has "one degree up" 'content-desc="Ditetapkan 25 darjah"'; b=($(pos "Suhu" 0 box)); echo "LQ note slider ${b[*]}"; adb shell input swipe $(( (b[0]+b[2])/2 )) $(( (b[1]+b[3])/2 )) $(( b[0]+16 )) $(( (b[1]+b[3])/2 )) 600; sleep 1; look; has "slider down to the lowest" 'content-desc="Ditetapkan 16 darjah"'; has "the tab stayed" "More Functions"; shot h_cold 0; cost "frozen" 15; b=($(pos "Suhu" 0 box)); adb shell input swipe $(( (b[0]+b[2])/2 )) $(( (b[1]+b[3])/2 )) $(( b[2]-14 )) $(( (b[1]+b[3])/2 )) 600; sleep 2; look; has "slider up to the highest" 'content-desc="Ditetapkan 31 darjah"'; shot h_hot 0; adb shell input swipe $(( (b[0]+b[2])/2 )) $(( (b[1]+b[3])/2 )) $(( b[0]+16 )) $(( (b[1]+b[3])/2 )) 600; sleep 1; look
press "Turbo"; shot h_turbo 0; press On; look; has "turbo changes the fan" 'text="Turbo"'; press "Dry"; look; press "Gentle Wind"; look; hasnt "gentle wind does not open in Dry" 'text="On"[^>]*clickable="true"'; press Cool; press "Fan Speed"; shot h_fan 0; adb shell input tap 97 423; sleep 1; look; has "fan speed" 'text="Mid-High"'; press Timer; adb shell input tap 1203 471; sleep 1; adb shell input tap 1203 471; sleep 1; adb shell input keyevent BACK; sleep 1; look; has "timer" 'text="1 h"'; shot h_timer 0; adb shell input keyevent BACK; sleep 1
press "Child Lock Off"; press "Lebih panas"; look; has "child lock holds" 'content-desc="Ditetapkan 16 darjah"'; press "Child Lock On"; shot h_on 0; adb shell am force-stop $P; back; sleep 3; look; has "kept after a restart" 'content-desc="Ditetapkan 16 darjah"'; has "still on" 'content-desc="Tutup aircond"'
press "More Functions"; shot h_fold 0; look; hasnt "folded" 'text="Gentle Wind"'; press "More Functions"
echo "LQ 81 below"; adb shell input swipe 300 700 300 260 500; sleep 2; shot h_2 0; look; has "widgets" "Tambah widget"; adb shell input swipe 300 700 300 200 500; sleep 2; shot h_3 0; look; hasnt "no most used" "Paling kerap"; hasnt "no favourites" "Kegemaran"; adb shell input swipe 300 200 300 780 300; adb shell input swipe 300 200 300 780 300; sleep 2; cost "home at rest" 20
adb shell settings put system user_rotation 1; sleep 7; shot h_port 0; adb shell input swipe 300 1100 300 500 500; sleep 2; shot h_port2 0; adb shell settings put system user_rotation 0; sleep 5
echo "LQ 82 movies"; press Contacts 0 1 >/dev/null; tab Filem; sleep 13; shot h_film 0; look; for n in bilibili Netflix; do has "card $n" "text=\"$n\""; done; press Netflix 0 3; look; has "chosen" "Buka Netflix"; press Tetapan 0 3; side Personalisasi; seek "Ikon, Utama dan dok"; seek "Sama sisi 1:1"; seek "Bulat"; shut; shut; back; tab Filem; sleep 4; shot h_film2 0; tab Aplikasi; shot h_apps 0
echo "LQ 83 second launcher"; tab Muzik; adb shell am start -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n $P/.MainActivity >/dev/null; sleep 4; echo "LQ note launchers: $(adb shell dumpsys activity activities | grep -c "Hist.*com.cinematic.os/.MainActivity")"; tab Aplikasi; press Contacts 0 4; adb shell input keyevent HOME; sleep 3; look; has "Home leads back to the tab" "Segar semula"
elif [ "$FOCUS" = v70link ]; then
python3 .github/test/ha.py 8123 >/dev/null 2>&1 & HA=$!; sleep 1; st(){ curl -s http://127.0.0.1:8123/state; }; stis(){ S=$(st); [ "$S" = "$2" ]; say $? "$1 ($S)"; }
echo "LQ 95 choose the app"; tab Utama; sleep 3; shot l_1 0; look; has "clock marks" 'content-desc="Bateri [0-9]+%'; echo "LQ note $(grep -oE 'content-desc="(Wi-Fi|Tiada Wi-Fi)[^"]*"' /tmp/u.xml | head -1)"; press "Demo / Tidak disambung"; sleep 1; shot l_pick 0; look; for n in SwitchBot "Smart Life" "Home Assistant"; do has "listed: $n" "text=\"$n\""; done
press Clock 0 3; look; has "another app can be chosen" "Buka Clock"; adb shell input keyevent BACK; sleep 1; look; has "and says it only opens it" "Clock, buka app"; press "Hidupkan aircond" 0 0; sleep 1; shot l_other 0; adb logcat -b crash -d | head -14 | cut -c1-240 | sed "s/^/LQ CRASH /"
press "Clock, buka app" 0 3; press "Home Assistant" 0 1; look; has "a key is needed" "Perlu kunci sekali"; press "Tetapan sambungan" 0 3; shot l_set 0; press "Address, Access token" 0 2; press Address 0 1; adb shell input text 10.0.2.2; press "Access token" 0 1; adb shell input text bad; shot l_key 0; press "Simpan dan sambung" 0 4; look; has "a wrong key is refused" "kunci ditolak"; shot l_bad 0
press "Address, Access token" 0 2; press Address 0 1; adb shell input text 10.0.2.2; press "Access token" 0 1; adb shell input text good; press "Simpan dan sambung" 0 5; look; has "connected" "Home Assistant disambung"; has "the aircond is found" "Bilik Tidur"; shot l_ok 0; shut; back; tab Utama; sleep 2; look; has "takes over what the aircond does" 'content-desc="Ditetapkan 22 darjah"'; hasnt "what cannot be sent is hidden" 'text="Gentle Wind"'; shot l_home 0
echo "LQ 96 control"; press "Lebih panas" 0 3; look; has "said as sent" "Dihantar, belum disahkan|Home Assistant disambung"; stis "one degree up" "cool 23 Low"; b=($(pos "Suhu" 0 box)); y=$(( (b[1]+b[3])/2 )); adb shell input swipe $(( (b[0]+b[2])/2 )) $y $(( b[0]+16 )) $y 600; sleep 3; stis "slider" "cool 16 Low"; press Dry 0 3; stis "mode" "dry 16 Low"; press "Fan Speed"; shot l_fan 0; adb shell input keyevent BACK; sleep 1; press "Tutup aircond" 0 3; stis "off" "off 16 Low"; echo "LQ note calls: $(curl -s http://127.0.0.1:8123/calls)"
echo "LQ 97 by itself again"; press "Hidupkan aircond" 0 3; adb shell am force-stop $P; curl -s -H "Authorization: Bearer good" -d '{"temperature":27}' http://127.0.0.1:8123/api/services/climate/set_temperature >/dev/null; back; sleep 4; look; has "connects after a restart" "Home Assistant disambung"; has "and reads the change made elsewhere" 'content-desc="Ditetapkan 27 darjah"'; shot l_again 0
adb shell svc wifi disable; adb shell svc data disable; sleep 5; look; has "offline is said" "Home Assistant terputus"; has "no Wi-Fi mark" 'content-desc="Tiada Wi-Fi"'; press "Lebih panas" 0 7; look; echo "LQ note offline press: $(grep -oE 'text="[^"]*(dihantar|sambungan)[^"]*"' /tmp/u.xml | head -2)"; shot l_off 0; adb shell svc wifi enable; adb shell svc data enable; sleep 25; look; has "comes back with the network" "Home Assistant disambung"
press "Home Assistant disambung" 0 2; press Tiada 0 1; press Selesai 0 1; look; has "back to the demo" "Demo / Tidak disambung"; press "Demo / Tidak disambung" 0 2; look; has "the key is still there" "Kunci disimpan, sedia diguna"; press "Home Assistant" 0 3; press Tutup 0 2; look; has "changed back without typing" "Home Assistant disambung"
echo "LQ 98 Smart Life through the backend"; node backend/test/server.mjs 8787 >/dev/null 2>&1 & BE=$!; sleep 1; dp(){ curl -s http://127.0.0.1:8787/_state | python3 -c "import json,sys;print(json.load(sys.stdin)['$1'])"; }; dpis(){ V=$(dp $2); [ "$V" = "$3" ]; say $? "$1 ($2=$V)"; }; bset(){ curl -s -G "http://127.0.0.1:8787/_set" --data-urlencode "$1" >/dev/null; }
press "Home Assistant disambung" 0 2; press "Smart Life" 0 1; press "Tetapan sambungan" 0 3; press "Backend address, App key" 0 2; shot t_key 0; press "Backend address" 0 1; adb shell input text 10.0.2.2:8787; press "App key" 0 1; adb shell input text a-long-enough-key; press "Simpan dan sambung" 0 8; look; has "Smart Life connected" "Smart Life disambung"; has "the Coway is found among the devices" "Coway Bilik"; shot t_set 0; seek "Salin" no; shot t_diag 0; look; has "datapoints are listed" "Temperature: temp_set"; has "what was not understood too" "odd_thing"
shut; back; tab Utama; sleep 2; look; has "real state" 'content-desc="Ditetapkan 22 darjah"'; has "gentle wind of the maker's own model" 'text="Gentle Wind"'; hasnt "no sleep, the device has none" 'text="Sleep"'; shot t_home 0
press "Lebih panas" 0 1; shot t_send 0; sleep 3; look; echo "LQ note $(grep -oE 'text="(Disahkan|Menghantar|Dihantar)[^"]*"' /tmp/u.xml | head -1)"; dpis "temperature" temp_set 230; press Dry 0 5; dpis "mode" mode wet; press Cool 0 5; press Turbo 0 1; press On 0 5; dpis "turbo" fan_speed_enum strong
bset '{"obey":false}'; press "Lebih sejuk" 0 1; sleep 11; look; has "without an answer the control goes back" 'content-desc="Ditetapkan 23 darjah"'; bset '{"obey":true,"online":false}'; press "Lebih sejuk" 0 4; look; shot t_off 0; has "offline aircond" "Smart Life terputus|Aircond terputus"; has "nothing is pretended" 'content-desc="Ditetapkan 23 darjah"'; bset '{"online":true,"state":{"temp_set":190}}'; sleep 70; look; has "comes back and shows a change from the remote" 'content-desc="Ditetapkan 19 darjah"'
press "Tutup aircond" 0 5; dpis "off" switch False
adb logcat -b crash -d | tail -14 | cut -c1-240 | sed "s/^/LQ CRASH2 /"; adb shell reboot; sleep 20; adb wait-for-device; for z in $(seq 1 60); do [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ] && break; sleep 3; done; sleep 15; adb shell input keyevent 82; adb shell wm dismiss-keyguard; adb shell svc power stayon true; back; sleep 12; look; has "connects after a reboot" "Smart Life disambung"; shot l_boot 0; adb logcat -d | grep -E "aircond|good" | grep -vi "input" | head -3; kill $HA $BE
elif [ "$FOCUS" = v68widget ]; then
echo "LQ 85 widgets"; tab Utama; sleep 2; adb shell input swipe 300 700 300 260 500; sleep 2; press "Tambah widget"; sleep 3; shot w_all 0; look; has "designs" "31 reka bentuk, 13 gaya"
for n in 1 2 3 4; do adb shell input swipe 600 700 600 260 600; sleep 3; shot w_all$n 0; done; for n in 1 2 3 4; do adb shell input swipe 600 300 600 780 200; done; sleep 1
for L in Glass Paper; do press "$L"; sleep 2; shot w_$L 0; done; adb shell input swipe 1100 100 300 100 400; sleep 1; for L in LCD Neon Editorial Bedroom; do press "$L"; sleep 2; shot w_$L 0; done
press Alatan; sleep 2; shot w_tools 0; press "Kira detik" 0 3; adb shell input keyevent BACK; sleep 2; look; has "back on Home" "Tambah widget"
adb shell input swipe 300 700 300 300 500; sleep 2; look; b=($(pos "Tambah widget" 0 box)); echo "LQ note add at ${b[*]}"; hold 200 $(( ${b[3]:-300}+100 )); sleep 2; shot w_edit 0; look; has "editor" "Reka bentuk"; press Pixel; sleep 1; shot w_edit2 0; adb shell input swipe 1060 600 1060 250 500; sleep 2; look; press Orbitron; adb shell input swipe 1060 600 1060 250 500; sleep 2; shot w_edit3 0; press Selesai; look; hasnt "editor closed" "Reka bentuk"; shot w_done 0; adb shell am force-stop $P; back; sleep 2; adb shell input swipe 300 700 300 260 500; sleep 2; shot w_kept 0
adb logcat -d | grep -iE "Font|Typeface" | grep -i cinematic | head -5
elif [ "$FOCUS" = v68isle ]; then
echo "LQ 90 island"; tab Utama; sleep 2; adb shell "cmd notification post -S bigtext -t 'Kawan A' t5 'Dah sampai rumah?'" >/dev/null; sleep 2; shot i_note 0; look; has "a new message shows" 'content-desc="Live Island"'; press "Live Island"; shot i_note2 0; look; has "opened" 'text="Dah sampai rumah'; adb shell input tap 300 600; sleep 1; look; hasnt "a press beside it closes it" 'content-desc="Buang"'; sleep 10; look; hasnt "it goes by itself" 'content-desc="Live Island"'
press "Hidupkan aircond" 0 0; look; shot i_air 0; back; tab Muzik; sleep 9; echo "LQ note $(adb shell dumpsys media_session | grep -m1 -oE "state=PlaybackState \{state=[0-9]")"; look; grep -q 'content-desc="Jeda"' /tmp/u.xml || press Main; sleep 2; tab Utama; sleep 3; shot i_music 0; look; has "music" 'content-desc="Live Island"'; press "Live Island"; sleep 1; shot i_music2 0; look; has "keys" 'content-desc="Seterusnya"'; press "Jeda"; press "Main"; adb shell input keyevent BACK; sleep 1; look; hasnt "back closes it" 'content-desc="Sebelumnya"'
b=($(pos "Live Island")); adb shell input swipe ${b[0]} ${b[1]} ${b[0]} 2 200; sleep 2; look; hasnt "swiped away" 'content-desc="Live Island"'; adb shell dumpsys media_session | grep -m1 -oE "state=PlaybackState \{state=[0-9]" | sed 's/^/LQ note music after the swipe /'
press Tetapan 0 3; shot i_set 0; side "Live Island"; shot i_set1 0; side "Kawalan aircond"; shot i_set2 0; side "Skrin kunci"; shot i_set3 0
echo "LQ 91 lock screen"; press "Ubah skrin kunci" 0 3; shot k_edit 0; press Malam; sleep 1; shot k_night 0; press Kabus; sleep 1; shot k_mist 0; press Warna; sleep 1; shot k_col 0; press Bilik; press "Lihat penuh"; sleep 1; shot k_full 0; adb shell input keyevent BACK; sleep 1
press Tetapan 0 3; side "Skrin kunci"; press "Papar bila skrin dihidupkan"; shut; back; tab Utama; adb shell svc power stayon false; lk(){ adb shell input keyevent 223; sleep 3; adb shell input keyevent 224; sleep 3; }
lk; echo "LQ note after waking $(top)"; look; has "lock screen in front" "Leret ke atas"; shot k_real 0; adb shell input swipe 640 600 640 150 250; sleep 3; look; hasnt "a swipe opens" "Leret ke atas"; echo "LQ note then $(top)"
adb shell locksettings set-pin 1234; lk; look; has "with a PIN set too" "Leret ke atas"; adb shell input swipe 640 600 640 150 250; sleep 3; shot k_pin 0; echo "LQ note Android asks: $(adb shell dumpsys window | grep -m1 -oE "mShowingLockscreen=[a-z]*|isKeyguardShowing=[a-z]*|mCurrentFocus=[^}]*")"; adb shell input text 1234; adb shell input keyevent 66; sleep 4; look; hasnt "the PIN opens it" "Leret ke atas"; echo "LQ note then $(top)"
adb shell am start -a android.settings.SETTINGS >/dev/null; sleep 3; lk; look; grep -q "Leret ke atas" /tmp/u.xml; echo "LQ note over another app: $? $(adb shell dumpsys window | grep -m1 mCurrentFocus)"; adb shell input keyevent 82; adb shell locksettings clear --old 1234; adb shell svc power stayon true
elif [ "$FOCUS" = v66dbg ]; then
adb logcat -c; tab Filem; sleep 6; press "Tambah app"; adb shell input keyevent HOME; sleep 2; tab Aplikasi; look; shot d_1 0; press Contacts 0 4; echo "LQ note in $(top) pid $(adb shell pidof $P)"; adb shell input keyevent HOME; sleep 3; shot d_2 0; echo "LQ note pid $(adb shell pidof $P)"; adb logcat -d | grep -E "CineHome|START u0|Killing|am_proc|Displayed|lowmem" | cut -c1-220 | sed 's/^/LQ note /'
tab Aplikasi; press Contacts 0 4; adb shell input keyevent HOME; sleep 3; shot d_3 0; adb logcat -d -s CineHome | tail -12 | sed 's/^/LQ note /'
elif [ "$FOCUS" = v66cost ]; then
echo "LQ 70 costs"; press Tetapan 0 3; side Personalisasi; seek Screensaver; press Mati; shut; shut; back; tab Utama; sleep 3; cost "home, just touched" 20; sleep 25; cost "home, resting" 30; sleep 110; cost "home, untouched for 3 minutes" 30; tab Filem; sleep 12; cost "movies" 30; tab Muzik; sleep 6; rec cover 12; cost "music" 30; down 1100; cost "control center" 30; shut; tab Utama; sleep 2; adb shell am start -a android.settings.SETTINGS >/dev/null; sleep 5; cost "behind another app" 60
elif [ "$FOCUS" = v66perf ]; then
batt(){ adb shell dumpsys battery set level $1; sleep 3; }
pc(){ press Tetapan 0 3; side "Pusat Prestasi"; sleep 1; }
mode(){ adb shell dumpsys window windows | tr -d '\r' | grep -A12 "com.cinematic.os/com.cinematic.os.MainActivity" | grep -oE "preferredDisplayMode(Id)?=[0-9]+|preferredRefreshRate=[0-9.]+" | sort -u | tr '\n' ' '; }
status(){ look; grep -oE 'text="(Semua berjalan|Penjimat bateri (kuat )?sedang|Memori (sangat )?rendah|Pengoptimuman automatik dimatikan)[^"]*"' /tmp/u.xml | head -1; }
st(){ python3 - "$1" <<'PP'
import re,sys,html
for n in re.findall(r'<node[^>]*>',open('/tmp/u.xml',errors='ignore').read()):
    if 'selected="true"' in n: x=re.search(r'bounds="\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]"',n).groups(); print('sel',*x,end=' ; ')
PP
}
echo "LQ 60 overview"; adb shell dumpsys battery unplug; batt 80; pc; sleep 4; shot p_1 0; look; echo "LQ note $(grep -oE '(text|content-desc)="[^"]{2,}"' /tmp/u.xml | tr '\n' ' ' | cut -c1-1500)"; has "RAM ring" 'content-desc="RAM digunakan [0-9]+%"'; has "battery ring" 'content-desc="Bateri 80%"'; has "rate measured" 'content-desc="Hz diukur sekarang [0-9]+"'; echo "LQ note meminfo: $(adb shell cat /proc/meminfo | grep -E "MemTotal|MemAvailable" | tr -s ' ' | tr '\n' ' ')"
echo "LQ 61 battery"; echo "LQ note 80: $(status)"; batt 28; S=$(status); [[ "$S" == *"Penjimat bateri sedang"* ]]; say $? "28 percent: saver ($S)"; echo "LQ note $(mode)"; batt 12; S=$(status); [[ "$S" == *"kuat"* ]]; say $? "12 percent: strong saver ($S)"; shot p_strong 0; adb shell dumpsys battery set ac 1; sleep 3; S=$(status); [ -z "$S" ] && { echo "LQ note the charging clock is shown"; adb shell input tap 900 300; sleep 2; S=$(status); }; [[ "$S" == *"Semua berjalan"* ]]; say $? "charging gives the profile back ($S)"; adb shell dumpsys battery set ac 0; sleep 3; S=$(status); [[ "$S" == *"kuat"* ]]; say $? "unplugged again ($S)"; batt 60; S=$(status); [[ "$S" == *"Semua berjalan"* ]]; say $? "60 percent: profile back ($S)"
echo "LQ 62 thresholds"; adb shell input swipe 1180 600 1180 200 300; back; shut; shut; pc; press "Bateri 60%"; shot p_bat 0; look; has "threshold is shown" "30%"; look; Z=($(pos "Penjimat bermula pada" 1 box)); echo "LQ note slider ${Z[*]}"; adb shell input tap $((Z[2]-3)) $(( (Z[1]+Z[3])/2 )); sleep 2; look; echo "LQ note after the slider $(grep -oE 'text="[0-9]+%"' /tmp/u.xml | tr '\n' ' ')"; batt 50; shut; shut; pc; S=$(status); [[ "$S" == *"Penjimat bateri sedang"* ]]; say $? "own threshold works at 50 percent ($S)"; batt 80
echo "LQ 63 refresh rate"; press "Hz diukur sekarang [0-9]+"; sleep 3; shot p_hz 0; for R in "60 Hz" "90 Hz.*" "120 Hz.*" Auto; do press "$R" 0 3; look; echo "LQ note $R: $(grep -oE 'text="(Diserah kepada tablet|[0-9]+ Hz)[^"]*"' /tmp/u.xml | tr '\n' ' ') window $(mode)"; done
echo "LQ 64 profiles"; shut; shut; pc; press "Profil" 0 3; shot p_mode 0; for M in Seimbang "Penjimat Bateri" Tersuai Lancar; do press "$M" 0 2; look; echo "LQ note $M chosen: $(st)$(pos "$M" 0 box)"; [ "$M" = Tersuai ] && { shot p_custom 0; has "custom has its own settings" "Kesan kaca"; }; done; press Seimbang 0 2
echo "LQ 65 kept after a restart"; shut; shut; adb shell am force-stop $P; sleep 1; back; sleep 4; pc; look; has "profile kept" "Seimbang"; seek "Sejarah pengoptimuman"; look; has "restore is noted" "Profil tersimpan dipulihkan: Seimbang"
echo "LQ 66 memory"; shut; shut; tab Filem; sleep 12; tab Utama; sleep 2; echo "LQ note pss before $(adb shell dumpsys meminfo $P | grep -m1 TOTAL | awk '{print $2}')"; adb shell am send-trim-memory $P RUNNING_CRITICAL; sleep 6; echo "LQ note pss after $(adb shell dumpsys meminfo $P | grep -m1 TOTAL | awk '{print $2}')"; pc; press "RAM digunakan [0-9]+%"; sleep 2; shot p_ram 0; press "Kosongkan cache launcher sekarang" 0 5; look; has "by hand, measured before and after" "MB sebelum"
echo "LQ 67 screen off and on"; shut; shut; adb shell input keyevent 223; sleep 3; A=$(adb shell cat /proc/$(adb shell pidof $P | tr -d '\r')/stat | awk '{print $14+$15}'); sleep 30; B=$(adb shell cat /proc/$(adb shell pidof $P | tr -d '\r')/stat | awk '{print $14+$15}'); echo "LQ note screen off 30s cpu=$((B-A))"; adb shell input keyevent 224; adb shell wm dismiss-keyguard; sleep 3; back; pc; seek "Sejarah pengoptimuman"; sleep 1; shot p_log 0; look; echo "LQ note $(grep -oE 'text="[^"]{2,}"' /tmp/u.xml | tr '\n' ' ' | cut -c1-1800)"; has "screen off noted" "Skrin padam"; has "screen on noted" "Skrin hidup: "; has "memory noted" "[Mm]emori tablet"; has "freed noted" "MB sebelum"; has "saver noted" "Penjimat bateri hidup"
echo "LQ 68 main switch"; shut; shut; pc; seek "Pengoptimuman automatik"; sleep 1; shot p_off 0; batt 10; look; adb shell input swipe 1180 300 1180 700 300; sleep 1; S=$(status); [[ "$S" == *"dimatikan"* ]]; say $? "switched off: battery does nothing ($S)"; seek "Pengoptimuman automatik"; batt 80; adb shell dumpsys battery reset
echo "LQ 69 rest"; shut; shut; shut; home2(){ adb shell input keyevent HOME; sleep 2; }; home2; home2; tab Utama; sleep 2; echo "LQ note touched: $(mode)"; sleep 45; echo "LQ note after 45 s: $(mode)"; adb shell input tap 640 780; sleep 1; echo "LQ note touched again: $(mode)"; adb shell settings put system user_rotation 1; sleep 6; pc; sleep 2; shot p_port 0; adb shell settings put system user_rotation 0; sleep 4
else
echo "LQ 13 portrait"; adb shell settings put system user_rotation 1; sleep 6; echo "LQ note $(adb shell dumpsys window displays | grep -m1 -oE "cur=[0-9]+x[0-9]+")"; down 650; look; has "portrait: right swipe" "Semua kelantangan"; shot ls_portcc 0; shut; down 150; look; has "portrait: left swipe" "Tetapan notifikasi"; shot ls_portshade 0; shut; press Tetapan 0 3; shot ls_portset 0; side "Bunyi dan getaran"; shot ls_portaudio 0; shut; shut; adb shell settings put system user_rotation 0; sleep 5
echo "LQ 14 a phone-sized window"; adb shell wm size 800x1280; adb shell wm density 320; sleep 5; back; down 700; look; has "narrow: right swipe" "Semua kelantangan"; shot ls_narrowcc 0; shut; down 100; look; has "narrow: left swipe" "Tetapan notifikasi"; shot ls_narrowshade 0; shut; press Tetapan 0 3; shot ls_narrowset 0; press "Notifikasi"; shot ls_narrowpage 0; adb shell input keyevent BACK; sleep 1; look; has "narrow: back to the list" "Cari tetapan"; hasnt "narrow: the page is closed" "Akses notifikasi"; shut; shut; adb shell wm size 1280x800; adb shell wm density 160; sleep 5; back; tab Aplikasi
echo "LQ 15 effort"; gfx(){ echo "LQ gfx $1: $(adb shell dumpsys gfxinfo $P | grep -E "Total frames|50th|90th" | tr -d '\r' | tr '\n' ' ')"; }; zero(){ adb shell dumpsys gfxinfo $P reset >/dev/null; }
zero; sleep 20; gfx "Apps tab resting 20 s"; down 1100; sleep 3; zero; sleep 20; gfx "Control Center open 20 s"; shut; down 200; sleep 3; zero; sleep 20; gfx "notifications open 20 s"; shut; press Tetapan 0 4; zero; sleep 20; gfx "settings open 20 s"; shut; tab Utama; sleep 8; zero; sleep 20; gfx "Home resting 20 s"; tab Aplikasi
zero; for n in 1 2 3 4 5; do down 1100; adb shell input keyevent BACK; sleep 1; done; gfx "Control Center opened 5 times"; zero; for n in 1 2 3 4 5; do down 200; adb shell input keyevent BACK; sleep 1; done; gfx "notifications opened 5 times"
M(){ adb shell dumpsys meminfo $P | grep -m1 TOTAL | awk '{print $2}'; }; echo "LQ memory $(M) KB"; for n in $(seq 1 20); do adb shell input swipe 1100 30 1100 450 200; sleep 1; adb shell input keyevent BACK; sleep 1; done; echo "LQ memory after 20 openings $(M) KB"
echo "LQ cpu at rest $(adb shell top -b -n 2 -d 5 -p $(adb shell pidof $P) | tail -1 | awk '{print $9}')%"; adb shell dumpsys activity services $P | grep ServiceRecord | sed 's/^ */LQ service /'
echo "LQ 16 older parts"; for T in Filem Muzik Permainan Aplikasi Utama; do tab $T; shot lt_$T 2; done; press "Cari aplikasi"; shot lt_find 1; look; has "search still opens" "EditText"; adb shell input keyevent BACK; adb shell input keyevent BACK; sleep 1
press Tetapan 0 3; side Personalisasi; seek "Ikon, Utama dan dok"; look; has "older page Icons" "Pek ikon|Bentuk"; shot lt_icons 0; press Kembali; side Storan; seek "Pusat Sistem"; sleep 2; shot lt_system 0; back; shut
fi
logs; adb shell pidof $P && echo ALIVE || echo DEAD; exit 0; fi
case "$FOCUS" in bridge*) BR=1;; *) BR=;; esac
# "bridge": opening apps and the Kids tab. "bridgemusic": songs, list, pages and removal
if [ -n "$BR" ]; then
K=com.google.android.apps.youtube.kids; G=com.gbox.android; S=com.gspace.android; O=.github/test/stub/build/outputs/apk
top(){ sleep 3; echo "BRIDGE $1 top=$(adb shell dumpsys activity activities | grep -m1 -E 'topResumedActivity|mResumedActivity' | grep -oE '[a-z.A-Z0-9]+/[a-z.A-Z0-9]+')"; }
back(){ adb shell am start -n $P/.MainActivity >/dev/null; sleep 4; }
see(){ adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb exec-out cat /sdcard/u.xml | grep -q "$2" && echo "BRIDGE $1 sees '$2'" || echo "BRIDGE $1 DOES NOT SEE '$2'"; }
box(){ adb shell am start -f 0x10008000 -n $1/test.Box --es $2 $3 >/dev/null; sleep 5; }
adb uninstall $K >/dev/null; adb uninstall $G >/dev/null; adb uninstall $S >/dev/null; adb uninstall com.google.android.apps.youtube.music >/dev/null; back
if [ "$FOCUS" = bridge ]; then
try Kids; top none; shot b_none 1; see none "belum dijumpai"; see none "Cari GBox di AppGallery"
adb install -r $O/gbox/debug/*.apk >/dev/null; back; try Utama; sleep 2; try Kids; shot b_nothome 3; see nothome "Tetapkan launcher utama"
box $G pin kids; top "pin before home"; adb logcat -d -s BoxUji:I | tail -2 | sed 's/^/BRIDGE /'
adb shell cmd package set-home-activity $P/.MainActivity; sleep 2; back; try Utama; sleep 1; try Kids; shot b_home 3; see home "Buka GBox"; try "Buka GBox"; top "open GBox"
box $G pin kids; top "pin ask"; shot b_ask 1; adb logcat -d -s BoxUji:I | tail -2 | sed 's/^/BRIDGE /'; try Tambah; top "after add"; back; shot b_found 3; see found "Buka YouTube Kids"
try Utama; sleep 2; try Kids; top "KIDS IN GBOX"; shot b_ingbox 1; back; shot b_back 2
adb shell am force-stop $P; back; try Kids; top "KIDS IN GBOX after restart"; back
box $G drop kids; back; try Utama; sleep 2; try Kids; top "shortcut switched off"; see off "belum dijumpai"
adb uninstall $G >/dev/null; adb install -r $O/gspace/debug/*.apk >/dev/null; back; box $S pin kids; try Tambah; sleep 2; back; try Utama; sleep 1; try Kids; top "KIDS IN GSPACE"; shot b_ingspace 1; back
adb install -r $O/kids/debug/*.apk >/dev/null; back; sleep 2; try Utama; sleep 1; try Kids; top "KIDS NATIVE"; back; adb uninstall $K >/dev/null
elif [ "$FOCUS" = bridgemore ]; then
adb shell cmd package set-home-activity $P/.MainActivity; adb install -r $O/gbox/debug/*.apk >/dev/null; back; box $G pin kids; try Tambah; sleep 1; box $G pin music; try Tambah; sleep 1; back; try Utama; sleep 1; try Kids; top "KIDS IN GBOX"; back
try "Tukar app"; sleep 2; shot b_choose 1; try "YouTube Music"; sleep 3; shot b_chosen 1; try "Buka YouTube Music"; top "CHOSEN APP"; back; adb shell settings put system user_rotation 1; sleep 5; shot b_doorport 2; adb shell settings put system user_rotation 0; sleep 4
try Utama; sleep 1; try Tetapan; sleep 2; try "App GBox dan GSpace"; sleep 2; adb shell input swipe 2380 1500 2380 600 1200; sleep 1; adb shell input swipe 2380 1500 2380 600 1200; sleep 1; try "Ujian keserasian"; sleep 3; adb shell input swipe 2380 1500 2380 600 1200; sleep 1; adb shell input swipe 2380 1500 2380 600 1200; sleep 1; shot b_t 0; try "Salin laporan"; shot b_copied 0
echo "BRIDGE alive after report $(adb shell pidof $P)"; for n in 1 2 3; do adb shell input keyevent BACK; sleep 1; done; adb shell input tap 2340 72; sleep 3; adb shell input keyevent 279; sleep 2; shot b_paste 0; adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb exec-out cat /sdcard/u.xml | grep -oE 'text="CinematicOS[^"]*"' | cut -c1-2500 | sed 's/&#10;/\n/g' | sed 's/^/BRIDGE report: /'
elif [ "$FOCUS" = bridgeways ]; then
# Every way a shortcut can come, each with its own start. First while CinematicOS is not the default launcher.
adb install -r $O/gbox/debug/*.apk >/dev/null; adb install -r $O/gspace/debug/*.apk >/dev/null; back
vpage(){ back; try Utama; sleep 1; try Tetapan; sleep 2; try "App GBox dan GSpace"; sleep 3; }
away(){ for n in 1 2 3; do adb shell input keyevent BACK; sleep 1; done; back; }
vpage; see "health before" "bukan ke sini"; shot w_before 0; away
adb shell cmd package set-home-activity $P/.MainActivity; sleep 2; vpage; see "health home" "CinematicOS. Betul."; try "2. Uji laluan shortcut"; sleep 4; see "self test" "Lulus. Permintaan sampai"; shot w_self 0; away
box $G old "YouTube"; adb logcat -d | grep -m1 "no longer supported" | cut -c1-200 | sed "s/^/BRIDGE /"; back
box $S alias on; back; try Aplikasi; sleep 3; see "second icon" "YouTube Studio"; adb shell am force-stop $S; try "YouTube Studio"; top "SECOND ICON GSPACE"; back
box $G pin kids; try Tambah; sleep 2; back; try Aplikasi; sleep 2; see "pinned" "YouTube Kids"; shot w_apps 0
try Utama; sleep 1; try Kids; top "KIDS PINNED"; back
adb shell am force-stop $P; back; try Aplikasi; sleep 3; for n in "YouTube Studio" "YouTube Kids"; do see "after restart" "text=\"$n\""; done
vpage; for n in 1 2 3; do adb shell input swipe 2380 1500 2380 600 1200; sleep 1; done; shot w_added 0; try "Tambah shortcut sendiri"; sleep 2; for n in 1 2; do adb shell input swipe 2380 1500 2380 600 1200; sleep 1; done; shot w_makers 0; try "Pembuat shortcut"; sleep 4; shot w_made 0; back; try Aplikasi; sleep 3; see "made" "Buatan sendiri"; try "Buatan sendiri"; top "MADE BY A SHORTCUT MAKER"; vpage; for n in 1 2 3 4; do adb shell input swipe 2380 1500 2380 600 1200; sleep 1; done
try "Ujian keserasian"; sleep 3; shot w_test 0; for n in 1 2 3; do adb shell input swipe 2380 1500 2380 600 1200; sleep 1; done; shot w_each 0; see each "sasaran ada"; see each "Terbuka"; try "Salin laporan"; sleep 1; away
adb shell cmd package set-home-activity com.android.launcher3/.uioverrides.QuickstepLauncher; adb shell cmd package set-home-activity com.android.launcher3/.Launcher; sleep 2; back; try Aplikasi; sleep 3; see "not home" "YouTube Kids"; try "YouTube Kids"; top "PINNED, NOT HOME"; back
adb shell cmd clipboard get-text 2>/dev/null | sed 's/^/BRIDGE report: /'
elif [ "$FOCUS" = bridgepage ]; then
adb shell cmd package set-home-activity $P/.MainActivity; adb install -r $O/gbox/debug/*.apk >/dev/null; back; box $G pin kids; try Tambah; sleep 1; adb shell am start -f 0x10008000 -n $G/test.Box --ez menu true >/dev/null; sleep 3; back; try Utama; sleep 1; try Kids; top "KIDS IN GBOX"; back
try Utama; sleep 2; try Tetapan; sleep 2; try "App GBox dan GSpace"; sleep 2; shot b_page 1; see page "YouTube Kids"; see page "Sorok"; adb shell input swipe 2380 1500 2380 600 1200; sleep 1; adb shell input swipe 2380 1500 2380 600 1200; sleep 1; see page "Maklum balas"; shot b_page2 1; try "Tambah" 0; sleep 3; shot b_page3 1
try "Ujian keserasian"; sleep 3; see test "Separa disokong"; see test "Tetingkapnya terbuka pada"; see test "Belum diuji"; shot b_test 1; adb shell input swipe 2380 1500 2380 700 1200; sleep 1; adb shell input swipe 2380 1500 2380 700 1200; shot b_test2 2; try "Salin laporan"; shot b_copied 0; echo "BRIDGE alive after report $(adb shell pidof $P)"
try Tutup; sleep 1; try "Cari aplikasi"; sleep 2; adb shell input keyevent 279; sleep 2; see pasted "CinematicOS 6.0"; adb exec-out cat /sdcard/u.xml | grep -oE 'text="CinematicOS 6.0[^"]*"' | cut -c1-1500 | sed 's/&#10;/\n/g' | sed 's/^/BRIDGE report: /'
adb shell input keyevent BACK; adb shell input keyevent BACK; back; try Utama; sleep 1; try Kids; sleep 3; back; try "Tukar app"; sleep 2; shot b_choose 1; try Selesai; adb shell settings put system user_rotation 1; sleep 5; shot b_doorport 2; adb shell settings put system user_rotation 0; sleep 4
else
adb shell cmd package set-home-activity $P/.MainActivity
adb install -r $O/gbox/debug/*.apk >/dev/null; back; box $G pin music; try Tambah; sleep 1; adb shell am start -f 0x10008000 -n $G/test.Box --ez menu true >/dev/null; sleep 3; back
# The screen reader cannot read a page that never stands still, so the song is paused with Android's own key before each look
still(){ adb shell cmd media_session dispatch pause; sleep 2; }; play(){ adb shell cmd media_session dispatch play; sleep 2; }
try Aplikasi; sleep 2; see apps "YouTube Music"; try "YouTube Music"; top "MUSIC IN GBOX"; back; try Muzik; shot b_music 8; still; see music "Silent Night"; see music "YouTube Music"; see music "Bing Crosby"; see paused "Main"; shot b_pause 1
try Main; sleep 2; adb shell dumpsys media_session | grep -A12 "dalam-kotak" | grep -m1 "state=PlaybackState" | sed 's/^/BRIDGE after play /' | cut -c1-120; still; try Seterusnya; sleep 3; still; see next "Giliran ujian 6"; sleep 6; shot b_next 1
printf '[00:00.00]Baris fail saya\n[00:20.00]Baris kedua fail saya\n[01:00.00]Baris ketiga fail saya\n' > /tmp/ujian.lrc; adb push /tmp/ujian.lrc /sdcard/Download/ujian.lrc >/dev/null; adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Download/ujian.lrc >/dev/null
try "Tambah fail LRC"; shot b_pick 5; try "Show roots"; sleep 2; try Downloads; sleep 3; try "ujian.lrc"; sleep 4; top "after file"; see lrc "Baris"; shot b_lrc 2
adb shell input swipe 2200 60 2200 900 400; shot b_cc 3; see cc "Artis 6"; adb shell input keyevent BACK; sleep 1
try Tetapan; sleep 2; try "App GBox dan GSpace"; sleep 2; see page "Maklum balas"; see page "Sorok"; adb shell input swipe 2380 1500 2380 600 1200; sleep 1; adb shell input swipe 2380 1500 2380 600 1200; shot b_page2 2; try "Ujian keserasian"; shot b_test 4; adb shell input swipe 2380 1500 2380 700 1200; sleep 1; adb shell input swipe 2380 1500 2380 700 1200; shot b_test2 2; try "Salin laporan"; shot b_copied 1; echo "BRIDGE alive after report $(adb shell pidof $P)"
for n in 1 2 3; do adb shell input keyevent BACK; sleep 1; done; box $G pin Nota; try Tambah; sleep 1; back; try Aplikasi; sleep 2; try Nota; top "NOTE ONLY"; back; try Muzik; shot b_note 8; see note "Lagu dari notifikasi"; try "Seterusnya nota"; sleep 1; adb shell input swipe 2200 60 2200 900 400; shot b_notecc 3; adb shell input keyevent BACK; adb logcat -d -s BoxUji:I | tail -2 | sed 's/^/BRIDGE /'
try Aplikasi; sleep 2; adb shell uiautomator dump /sdcard/u.xml >/dev/null; XY=$(adb exec-out cat /sdcard/u.xml | grep -oE 'text="Nota"[^>]*bounds="\[[0-9]+,[0-9]+\]' | grep -oE '[0-9]+,[0-9]+' | tail -1 | tr , ' '); echo "BRIDGE Nota at $XY"; set -- $XY; hold $(( ${1:-0} + 40 )) $(( ${2:-0} - 90 )); shot b_menu 1; try "Buang dari launcher"; sleep 3; adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb exec-out cat /sdcard/u.xml | grep -q 'text="Nota"' && echo "BRIDGE Nota STILL THERE" || echo "BRIDGE Nota removed"
adb uninstall $G >/dev/null; back; try Aplikasi; shot b_gone 4; see gone "Gallery"; adb shell settings put system user_rotation 1; sleep 4; try Kids; shot b_port 4; adb shell settings put system user_rotation 0; sleep 3
fi
echo "BRIDGE web starts: $(adb logcat -d | grep -E 'START u0' | grep -ciE 'youtubekids.com|chrome|browser')"; adb shell dumpsys activity services $P | grep -E "ServiceRecord" | sed 's/^/BRIDGE /' | cut -c1-160
adb logcat -d | grep -E "START u0.*(Box|Inner|PinActivity|youtube)" | tail -30 | cut -c1-230 | sed 's/^/BRIDGE /'
logs; adb shell pidof $P && echo ALIVE || echo DEAD; exit 0; fi
if [ "$FOCUS" = kidsplay ]; then
python3 .github/test/kidsapi.py > /tmp/api.log 2>&1 &
type_(){ try "$1" "${3:-0}"; sleep 1; adb shell input keyevent 123; adb shell input keyevent $(printf '67 %.0s' $(seq 1 45)); for ((q=0; q<${#2}; q++)); do adb shell input text "${2:$q:1}"; sleep 0.3; done; sleep 1; }
adb shell settings put secure show_ime_with_hard_keyboard 0
# The tab opens the YouTube Kids app itself, so the test comes back to see the older list below it
kidsgo(){ try Kids; sleep 4; adb shell am start -n $P/.MainActivity >/dev/null; sleep 3; }
for n in 1; do try Tetapan; sleep 2; try "Kids Zone"; sleep 2; type_ "PIN baharu" 2468; type_ "Ulang PIN" 2468; try "Simpan PIN"; sleep 2; done
# Slow emulators drop letters, so each entry is repeated until the launcher itself accepts it
sure(){ for n in 1 2 3 4; do type_ "$1" "$2"; try "$3"; sleep 4; adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb exec-out cat /sdcard/u.xml | grep -q "$4" && { echo "SURE $1 after $n"; return; }; done; echo "MISSING $4"; }
sure "Kunci API" KUNCIUJI "Semak kunci" "Kunci berfungsi"; sure "Alamat halaman" "http://10.0.2.2:8099/stub/" "Semak halaman" "Halaman pemain dijumpai"; try "Saya sudah menandakan halaman ini"; sleep 1
try Tutup; sleep 1; kidsgo; shot q_home 12; try "Main sekarang"; shot q_play 7; try Jeda; shot q_pause 2; try "Skrin penuh"; shot q_full 3; try Main; shot q_full2 3; adb shell input keyevent BACK; shot q_small 2; try "Video seterusnya"; shot q_next 7
adb shell settings put system user_rotation 1; shot q_port 6; adb shell settings put system user_rotation 0; sleep 3
echo "KIDS before $(adb shell dumpsys meminfo $P | grep -E 'WebViews')"; try Muzik; sleep 4; echo "KIDS after $(adb shell dumpsys meminfo $P | grep -E 'WebViews')"; kidsgo; shot q_back 6
adb shell input tap 400 1300; sleep 6; adb shell am start -a android.settings.SETTINGS >/dev/null; sleep 4; adb shell am start -n $P/.MainActivity >/dev/null; shot q_return 4; try "Senarai video"; shot q_list 3
adb logcat -d -s CineKids:I | cut -c1-160 | sed 's/^/KIDS /' | tail -60; sed 's/^/KIDS /' /tmp/api.log | cut -c1-170 | tail -40; adb shell dumpsys gfxinfo $P | grep -E "Total frames|Janky" | sed "s/^/GFX /"
logs; adb shell pidof $P && echo ALIVE || echo DEAD; exit 0; fi
if [ "$FOCUS" = turn ]; then
st(){ echo "TURN $1 focus $(adb shell dumpsys window | grep -m1 mCurrentFocus)"; adb shell dumpsys window | grep -E "mLastSystemUiFlags|mTopIsFullscreen|mForceStatusBar|mForcingShowNavBar|mForceShowSystemBars|mLastFocusedWindow|mFocusedWindow=|mTopFullscreenOpaqueWindowState|mRotation=|mStatusBar=" | tr -s ' ' | sort -u | sed "s/^/TURN $1 /" | cut -c1-260
adb shell dumpsys window windows | grep -A14 "Window #.*$P/" | grep -E "Window #|sysui|fl=|mSystemUiVisibility|mHasSurface" | tr -s ' ' | sed "s/^/TURN $1 win /" | cut -c1-260; shot turn_$1 0; }
st start; adb shell settings put system user_rotation 1; sleep 8; st port; adb shell settings put system user_rotation 0; sleep 8; st back
adb shell input tap 1200 900; sleep 3; st tap; adb shell input keyevent HOME; sleep 2; adb shell am start -a android.settings.SETTINGS >/dev/null; sleep 5; st other; adb shell am start -n $P/.MainActivity >/dev/null; sleep 6; st again
adb shell settings put system user_rotation 2; sleep 8; st flip
adb shell pidof $P && echo ALIVE || echo DEAD; exit 0; fi
if [ "$FOCUS" = tube ]; then
try Filem; sleep 20; try YouTube 1; sleep 15; try "Tonton sekarang"; shot t_pick 6; try TubeUji; sleep 4; echo "TUBE1 $(adb shell dumpsys activity activities | grep -m1 -E 'topResumedActivity|mResumedActivity' | cut -c1-200)"
adb shell am start -n $P/.MainActivity >/dev/null; sleep 5; shot t_yt 5; try "Tonton sekarang"; sleep 4; echo "TUBE2 $(adb shell dumpsys activity activities | grep -m1 -E 'topResumedActivity|mResumedActivity' | cut -c1-200)"
adb shell am start -n $P/.MainActivity >/dev/null; sleep 4; try "Trailer seterusnya"; shot t_next 5; try "Trailer sebelumnya"; shot t_prev 5; try "Tetapan preview"; shot t_set 2; adb shell input keyevent BACK; sleep 1; try "Butiran lanjut"; shot t_info 3; try Tutup; sleep 1
adb shell input swipe 1200 1500 1200 700 900; shot t_low1 8; try "Drama Korea"; shot t_kor 25; adb shell settings put system user_rotation 1; shot t_port 8; adb logcat -d | grep -E "START u0.*(youtube|tube)" | cut -c1-260 | sed 's/^/TUBE /'
logs; adb shell pidof $P && echo ALIVE || echo DEAD; exit 0; fi
if [ "$FOCUS" = lyrics ]; then
try Muzik; shot l_in1 7; shot l_in2 4; try Lirik; shot l_full1 3; shot l_full2 4; try Awalkan; shot l_shift 1; adb shell settings put system user_rotation 1; shot l_port 6; adb shell settings put system user_rotation 0; sleep 4
try "Tutup lirik"; shot l_closed 2; try Seterusnya; shot l_web1 12; shot l_web2 6; try Lirik; shot l_web3 3; adb shell input keyevent BACK; shot l_back 2; try Seterusnya; shot l_none 12
adb shell svc wifi disable; adb shell svc data disable; try Seterusnya; shot l_off 12; adb shell dumpsys gfxinfo $P | grep -E "Total frames|Janky|percentile" | head -6 | sed "s/^/GFX /"
logs; adb shell pidof $P && echo ALIVE || echo DEAD; exit 0; fi
if [ "$FOCUS" = film ]; then
try Filem; shot film_a 14; shot film_b 5; shot film_c 8; shot film_d 11; shot film_e 11; try Butiran; shot film_info 3; try Tutup; adb shell input swipe 1200 1500 1200 700 900; shot film_low 3
try Muzik; shot after 3; logs; adb shell pidof $P && echo ALIVE || echo DEAD; exit 0; fi
if [ "$FOCUS" = search ]; then
adb shell appops set $P android:get_usage_stats allow; shot home1 2; try Permainan; shot game 10; try Aplikasi; shot apps 5
adb shell dumpsys gfxinfo $P reset >/dev/null; sleep 10; echo "GFX idle10s $(adb shell dumpsys gfxinfo $P | grep -m1 'Total frames')"
try Clock; sleep 4; adb shell input keyevent BACK; sleep 1; adb shell am start -n $P/.MainActivity; shot back 2; adb logcat -d | grep -E "Displayed .*(clock|cinematic)" | tail -4 | cut -c1-200
try "Cari aplikasi"; shot search_open 3; adb shell input text c; shot search_c 2; adb shell input text am; shot search_cam 2; adb shell input keyevent 66; shot search_go 4; adb shell dumpsys activity activities | grep -m1 -i ResumedActivity
logs; adb shell pidof $P && echo ALIVE || echo DEAD; exit 0; fi
if [ "$FOCUS" = details ]; then
adb shell appops set $P android:get_usage_stats allow; adb shell input keyevent HOME; sleep 1; adb shell am start -n $P/.MainActivity >/dev/null; shot home1 8; adb shell input swipe 1200 1500 1200 700 900; shot home2 2
try Filem; shot film 12; adb shell input tap 200 900; shot film_info 3; try Tutup; try Muzik; shot music 8; adb shell cmd media_session dispatch next; shot music_next 4; adb shell input swipe 1200 1500 1200 600 900; shot music2 3
try Permainan; shot game 10; adb shell input swipe 1200 1500 1200 700 900; shot game2 2; try Aplikasi; shot apps 5
logs; adb shell pidof $P && echo ALIVE || echo DEAD; exit 0; fi
if [ "$FOCUS" = wall ]; then
try Muzik; shot wall_a 8; shot wall_b 6; try Seterusnya; shot wall_next 5; try Next; shot wall_next2 5
adb shell input swipe 2200 60 2200 900 400; shot wall_cc 3; adb shell input keyevent BACK; sleep 1
try Tetapan; sleep 2; try "Paparan dan tema"; sleep 2; for k in 1 2 3; do adb shell input swipe 2200 1500 2200 700 900; sleep 1; done; try "Warna mengalir"; shot wall_set 2; adb shell input keyevent BACK; sleep 1; adb shell input keyevent BACK; sleep 1; try Muzik; shot wall_flow 6
logs; adb shell pidof $P && echo ALIVE || echo DEAD; exit 0; fi
if [ "$FOCUS" = dock ]; then
try Tetapan; sleep 2; try "Paparan dan tema"; sleep 2; for k in 1 2 3; do adb shell input swipe 2200 1500 2200 700 900; sleep 1; done; try "Papar dok"; shot dock_set 1; try Tutup; shot dock_off 2
adb shell input swipe 2200 60 2200 900 400; sleep 3; adb shell input swipe 2285 864 1763 864 1500; sleep 1; adb shell input swipe 2285 864 2100 864 1500; sleep 1; try "Rakam skrin"; shot rec_ask 3; try "START NOW"; sleep 6; adb shell dumpsys activity services $P | grep -E "ScreenRecorder|isForeground" | head -4
adb shell cmd statusbar expand-notifications; shot rec_note 3; try "Sedang merakam skrin"; sleep 4; adb shell cmd statusbar collapse; adb shell ls -la /sdcard/Movies/CinematicOS | sed 's/^/REC /'
logs; adb shell pidof $P && echo ALIVE || echo DEAD; exit 0; fi
if [ "$FOCUS" = icons ]; then
tap Aplikasi; shot apps 3; tap Tetapan; sleep 2; tap "Paparan dan tema"; sleep 2; adb shell input swipe 2200 1500 2200 800 900; shot set1 2; tap "Bulat"; sleep 1; tap "Sama sisi 1:1"; shot set2 2; tap Tutup; shot apps_round 2
tap Tetapan; sleep 2; tap "Paparan dan tema"; sleep 2; adb shell input swipe 2200 1500 2200 800 900; sleep 2; tap Sikit; sleep 1; tap "Lebar 16:9"; sleep 1; tap "Dalam kad"; sleep 1; tap Tutup; shot apps_name 2; logs; adb shell pidof $P && echo ALIVE || echo DEAD; exit 0; fi
if [ "$FOCUS" = tabs ]; then
for d in 1 2 3 4; do adb shell input swipe 1900 1650 900 1650 700; shot next$d 2; done
adb shell input swipe 900 1650 1900 1650 700; shot prev 2
adb shell input swipe 2200 60 2200 900 400; sleep 3; adb shell input swipe 2285 864 1763 864 1500; sleep 1; adb shell input tap 2460 1040; sleep 1; shot rec_row 0
adb shell input tap 2295 864; shot rec_ask 3; tap "START NOW"; tap "Start now"; sleep 6; adb shell dumpsys activity services $P | grep -E "ScreenRecorder|isForeground" | head -4; adb shell input keyevent HOME; adb shell am start -n $P/.MainActivity; sleep 2
adb shell cmd statusbar expand-notifications; shot rec_note 3; tap "Sedang merakam skrin"; sleep 4; adb shell cmd statusbar collapse; adb shell ls -la /sdcard/Movies/CinematicOS | sed 's/^/REC /'
adb shell am force-stop $P; adb shell am start -W -n $P/.MainActivity; sleep 6; tap Tetapan; sleep 2; tap "Paparan dan tema"; sleep 2; for k in 1 2; do adb shell input swipe 2200 1500 2200 700 900; sleep 1; done; shot dock_row 0; tap "Papar dok"; shot dock_set 1; tap Tutup; shot dock_off 2
logs; adb shell pidof $P && echo ALIVE || echo DEAD; exit 0; fi
if [ "$FOCUS" = cc ]; then
p(){ adb shell input tap $1 $2; }; cc(){ adb shell input swipe 2200 ${1:-60} 2200 900 250; sleep 3; }; back(){ adb shell input keyevent BACK; sleep 1; }
cc; shot cc 0; p 1923 676; shot cc_net 2; back; p 2111 1172; shot cc_edit 2; back
adb shell input swipe 1800 1038 2200 1038 500; shot cc_bright 1; echo "BRIGHT $(adb shell settings get system screen_brightness)"
back; cc 3; shot cc_top3 0; p 1800 120; shot cc_media 2; back; p 2198 600; shot cc_device 2; back
adb shell input swipe 2285 864 1763 864 1500; shot cc_scroll 1; p 2126 864; shot cc_timer 2; back
cc; adb shell input swipe 2285 864 1763 864 1500; sleep 1; p 2300 864; shot cc_rec 2; tap "Start now"; sleep 6; adb shell dumpsys activity services $P | grep -E "ScreenRecorder|isForeground" | head -4
cc; adb shell input swipe 2285 864 1763 864 1500; sleep 1; shot cc_rec_on 0; p 2300 864; sleep 4; adb shell ls -la /sdcard/Movies/CinematicOS | sed 's/^/REC /'; back; back
adb shell am force-stop $P; adb shell am start -W -n $P/.MainActivity; sleep 6; tap Aplikasi; sleep 2; adb shell input swipe 1200 1500 1200 1100 900; shot reveal 0; adb shell dumpsys gfxinfo $P reset >/dev/null; for k in 1 2 3; do adb shell input swipe 1200 1500 1200 500 200; sleep 1; adb shell input swipe 1200 500 1200 1500 200; sleep 1; done; adb shell dumpsys gfxinfo $P | grep -E "Total frames|Janky|percentile" | head -6 | sed "s/^/GFX /"; for d in 1 2 3; do adb shell input swipe 700 1650 1500 1650 250; shot tab_back$d 1.5; done; adb shell input swipe 1500 1650 700 1650 250; shot tab_next 1.5; tap Utama; sleep 1; tap Tetapan; sleep 2; tap "Paparan dan tema"; sleep 2; adb shell input swipe 2200 1500 2200 500 400; sleep 2; tap "Papar dok"; shot dock_set 1; tap Tutup; shot dock_off 1
adb shell settings put secure enabled_accessibility_services $P/$P.EdgeGuard; adb shell settings put secure accessibility_enabled 1; sleep 4
adb shell dumpsys accessibility | grep -iE "EdgeGuard" | head -2 | cut -c1-200
(sleep 0.35; adb exec-out screencap -p > /tmp/m.png) & adb shell input swipe 300 3 300 900 1500; wait; convert /tmp/m.png -resize 900x -quality 60 /tmp/m.jpg; echo "SHOT a${API}_guard_mid $(base64 -w0 /tmp/m.jpg)"; shot guard_left 0.3; shot guard_left2 2; adb shell input keyevent BACK; sleep 1
adb shell input swipe 2200 3 2200 900 250; shot guard_right 0.3; shot guard_right2 2; adb shell input keyevent BACK; sleep 1
adb shell am start -a android.settings.SETTINGS >/dev/null; sleep 3; adb shell input swipe 1200 3 1200 900 250; shot guard_other 1; adb shell cmd statusbar collapse; adb shell am start -W -n $P/.MainActivity; sleep 3
tap Muzik; sleep 6; shot music 3
adb shell input swipe 1900 1300 1900 500 400; shot music2 2; adb shell input swipe 1900 1300 1900 500 400; shot music3 2
logs; adb shell pidof $P && echo ALIVE || echo DEAD; exit 0; fi
if [ -n "$FOCUS" ]; then
bar(){ adb shell dumpsys window | grep -E "mCurrentFocus|mTopIsFullscreen|mStatusBar=|isStatusBarVisible|mTransient" | head -5 | tr -d '\r' | sed "s/^/BAR $1 /"; adb shell dumpsys window windows | grep -A25 "Window #.* StatusBar" | grep -oE "isVisible=[a-z]*|mHasSurface=[a-z]*|isOnScreen=[a-z]*" | tr '\n' ' ' | sed "s/^/BAR $1 sb /"; echo; }
bar before
adb shell input swipe 300 3 300 900 250; sleep 0.4; bar left; shot swipe_left 1
adb shell input keyevent BACK; sleep 2
adb shell input swipe 2200 3 2200 900 1200; bar right; shot swipe_right 1; adb shell input keyevent BACK; sleep 2
for i in 1 2; do adb shell input swipe 1200 3 1200 1500 200; done; bar twice; shot twice 1
adb shell input keyevent BACK; sleep 1; adb shell cmd statusbar expand-notifications; sleep 2; bar opened; adb shell cmd statusbar collapse
adb shell cmd statusbar 2>&1 | head -40 | sed 's/^/SBCMD /'
logs; adb shell pidof $P && echo ALIVE || echo DEAD; exit 0; fi
adb shell input swipe 1280 1500 1280 700 400; shot widgets 2
hold 250 1110; shot widgetedit 2; tap Besar; sleep 1; tap Nothing; shot widgetbig 2; tap Selesai; sleep 1
tap "Tambah widget"; shot gallery 2; tap Pixel; shot gallery2 1; tap Kembali; sleep 1
tap Tetapan; shot set_main 2; tap "Paparan dan tema"; shot set_look 2; tap Kembali; sleep 1; tap Bunyi; shot set_sound 2; tap Equalizer; shot set_eq 3; tap Rock; shot set_eq2 1; tap Kembali; sleep 1; tap Kembali; sleep 1; tap "Skrin tablet"; shot set_display 2; tap Tutup; sleep 1
adb shell input swipe 2200 3 2200 900 250; shot control 0.7; shot control2 2; adb shell input keyevent BACK; sleep 1
adb shell input swipe 300 3 300 900 250; shot notif 0.7; adb shell input keyevent BACK; sleep 1
tap Muzik; shot music 8; adb shell input swipe 1280 1500 1280 500 400; shot music2 3
tap "30 saat"; sleep 7; adb shell uiautomator dump /sdcard/u.xml >/dev/null; adb exec-out cat /sdcard/u.xml | grep -o 'text="Henti"' | head -1; adb shell dumpsys media.audio_flinger | grep -i "standby" | head -3
adb exec-out cat /sdcard/u.xml > /tmp/u.xml; xy=$(python3 -c "
import re
for n in re.findall(r'<node[^>]*>',open('/tmp/u.xml',errors='ignore').read()):
    if 'text=\"30 saat\"' in n:
        a=list(map(int,re.search(r'bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]\"',n).groups())); print(a[0]-300,(a[1]+a[3])//2); break")
adb shell input tap $xy; sleep 6; echo "SONG $(adb shell dumpsys activity activities | grep -m1 mResumedActivity)"
adb shell am start -W -n $P/.MainActivity; sleep 2; tap Permainan; shot games 8; tap Aplikasi; shot apps 3
logs; adb shell pidof $P && echo ALIVE || echo DEAD; exit 0; fi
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
