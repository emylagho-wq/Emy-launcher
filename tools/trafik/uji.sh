#!/bin/bash
# Peta dengan trafik dalam emulator: pilihan laluan, jem, dan cadangan jalan lain. Guna: uji.sh <appId> <aktiviti> <apk> <nama prefs> <lebar>x<tinggi> <density>
APP=$1; AKT=$2; mkdir -p skrin
pip install -q mapbox-vector-tile; python3 tools/trafik/palsu.py 8099 > skrin/palsu.log 2>&1 & P=$!
adb shell wm size "$5"; adb shell wm density "$6"
adb shell settings put secure immersive_mode_confirmations confirmed
adb shell settings put global window_animation_scale 0
adb shell setprop debug.v "$7"; adb shell setprop debug.trafik http://10.0.2.2:8099
[ "$7" = lama ] && gh release download bmw-launcher-v1.6 -p "*.apk" -O /tmp/lama.apk && set -- "$1" "$2" /tmp/lama.apk "$4" "$5" "$6" "$7"; adb install -r "$3"; adb shell pm grant "$APP" android.permission.ACCESS_FINE_LOCATION
adb emu geo fix 101.6869 3.1390; adb logcat -c
echo "<?xml version='1.0' encoding='utf-8' standalone='yes' ?><map><string name=\"$([ "$7" = tanpa ] && echo x || echo tt_kunci)\">ujian123</string><boolean name=\"trafik_peta\" value=\"$([ "$7" = 0 ] && echo false || echo true)\" /></map>" > /tmp/p.xml
adb push /tmp/p.xml /data/local/tmp/p.xml; adb shell chmod 644 /data/local/tmp/p.xml
adb shell run-as "$APP" sh -c "'mkdir -p shared_prefs && cp /data/local/tmp/p.xml shared_prefs/$4.xml'"
gambar() { adb exec-out screencap -p > "skrin/$1.png"; convert "skrin/$1.png" -resize 1100x -quality 70 /tmp/g.jpg; echo "GAMBAR $1 $(base64 -w0 /tmp/g.jpg)"; echo "MEM $1 $(adb shell dumpsys meminfo $APP | grep -E "TOTAL|Native Heap  |GL|Unknown" | tr -s " " | tr "\n" "|")"; adb shell cat /proc/meminfo | head -3 | tr -s " " | tr "\n" "|"; echo; }
teks() { adb shell rm -f /sdcard/p.xml; adb shell uiautomator dump /sdcard/p.xml >/dev/null 2>&1; adb shell cat /sdcard/p.xml | sed 's/<node/\n<node/g' | grep -o 'text="[^"]*".*bounds="[^"]*"' | sed 's/" resource.*bounds="/" /;s/"$//'; }
sentuh() { local b; for _ in 1; do b=$(teks | grep -E "^text=\"$1\" " | head -1 | sed -E 's/.*\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]$/\1 \2 \3 \4/'); [ -n "$b" ] && break; sleep 2; done
  [ -z "$b" ] && { echo "TIADA: $1"; gambar gagal; teks | cut -c1-120; tamat 1; }; set -- $b; adb shell input tap $((($1 + $3) / 2)) $((($2 + $4) / 2)); }
tamat() { adb logcat -d > skrin/log.txt; tail -30 skrin/palsu.log; grep -E " Peta |MapLibre|Mbgl" skrin/log.txt | tail -20; echo "ALLOC $(grep -c "Render error" skrin/log.txt)"; grep -m1 -B25 "Render error" skrin/log.txt | cut -c1-200; kill $P; grep -A30 "FATAL EXCEPTION" skrin/log.txt && exit 1; exit "$1"; }
ada() { teks | grep -qE "$1" && echo "ok: $1" || { echo "GAGAL: $1"; teks | cut -c1-120; S=1; }; }
S=0
adb shell am start -W -n "$APP/$AKT"; sleep 25
adb shell "am start -n $APP/$AKT -a android.intent.action.VIEW -d 'geo:0,0?q=3.1579,101.7116(KLCC)'"; sleep 18
gambar 1-pilihan; ada 'Arrive [0-9]{2}:[0-9]{2}'; ada '\+[0-9]+ min'
adb emu geo fix 101.6869 3.1390
sentuh Start; sleep 7; gambar 2-navigasi; ada 'Traffic jam'
for i in 1 2 3; do adb emu geo fix "101.6869$i" 3.1390 >/dev/null; sleep 3; teks | grep -q "Faster route" && break; done
gambar 2b; adb emu geo fix 101.6869 3.1390; sleep 8; gambar 3-cadangan; ada 'Faster route  ·  save'
sentuh Switch; sleep 6; gambar 4-tukar; teks | grep -q "Faster route" && { echo "GAGAL: cadangan tak hilang"; S=1; }
echo "HASIL: $S"; tamat $S
