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
box $G old "YouTube"; top "old broadcast sent"; adb shell am start -n $P/.MainActivity >/dev/null; top "old: question"; shot w_ask 0; try Tambah; sleep 3; try Aplikasi; sleep 2; see "drawer old" 'text="YouTube"'; try YouTube; top "OLD WAY GBOX"; back
box $S old "Netflix"; adb shell am start -n $P/.MainActivity >/dev/null; sleep 4; try Batal; sleep 2; back; see "old refused by person" 'text="Netflix"'
box $S old "Netflix"; adb shell am start -n $P/.MainActivity >/dev/null; sleep 4; try Tambah; sleep 3; try Netflix; top "OLD WAY GSPACE"; back
box $G old Web; adb shell am start -n $P/.MainActivity >/dev/null; sleep 4; see "website said" "laman web"; try Batal; sleep 1; back
box $G old Jahat; adb shell am start -n $P/.MainActivity >/dev/null; sleep 4; see "own app target" "Tambah Jahat"
box $S alias on; back; try Aplikasi; sleep 3; see "second icon" "YouTube Studio"; try "YouTube Studio"; top "SECOND ICON GSPACE"; back
box $G pin kids; try Tambah; sleep 2; back; try Aplikasi; sleep 2; see "pinned" "YouTube Kids"; shot w_apps 0
try Utama; sleep 1; try Kids; top "KIDS PINNED"; back
adb shell am force-stop $P; back; try Aplikasi; sleep 3; for n in YouTube Netflix "YouTube Studio" "YouTube Kids"; do see "after restart" "text=\"$n\""; done
vpage; for n in 1 2 3; do adb shell input swipe 2380 1500 2380 600 1200; sleep 1; done; shot w_added 0; try "Tambah shortcut sendiri"; sleep 2; shot w_makers 0; try "Pembuat shortcut"; sleep 4; shot w_made 0; adb shell input swipe 2380 700 2380 1200 900; see "made" "Buatan sendiri"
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
