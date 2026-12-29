#!/bin/bash
# Buka app dalam emulator, hantar isyarat CAN olok-olok, ajar app isyarat itu, dan ambil gambar setiap halaman.
# Gagal kalau app terhenti atau isyarat yang diajar tak dibaca.
mkdir -p skrin
adb shell wm size 720x1280; adb shell wm density 160
# LEBAR=1: skrin BMW 2400x896 (MS-900S) tolak bar sistemnya, tangkapan ringkas sahaja
[ -n "$LEBAR" ] && { adb shell wm size 806x2400; adb shell wm density 240; }
adb shell settings put secure immersive_mode_confirmations confirmed
adb shell settings put global window_animation_scale 0
adb install -r bmw/app/build/outputs/apk/debug/app-debug.apk
[ -n "$LEBAR" ] && adb install -r "$(ls bmw/tools/palsu/build/outputs/apk/debug/*.apk)"
adb shell pm grant com.emy.bmw android.permission.ACCESS_FINE_LOCATION
adb emu geo fix 101.6869 3.1390
adb logcat -c
adb shell am start -W -n com.emy.bmw/com.aku.bmw.MainActivity
sleep 25
gambar() { adb exec-out screencap -p > "skrin/$1.png"; }
tekan() { adb shell input tap "$1" "$2"; sleep "${3:-4}"; }
pokok() { adb shell rm -f /sdcard/p.xml; adb shell uiautomator dump /sdcard/p.xml >&2; adb shell cat /sdcard/p.xml | sed 's/<node/\n<node/g'; }
# tekan ikut teks pada skrin
sentuh() {
  local b; for _ in 1 2 3; do
    b=$(pokok | grep -i "text=\"$1\"" | head -1 | sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1 \2 \3 \4/p')
    [ -n "$b" ] && break; sleep 2
  done
  if [ -z "$b" ]; then echo "TIADA: $1"; gambar "gagal"; exit 1; fi
  set -- $b "${2:-2}"; adb shell input tap $((($1 + $3) / 2)) $((($2 + $4) / 2)); sleep "$5"
}
isyarat() { adb shell am broadcast -a com.microntek.canbusdisplay --ei but "$1" --ei suhu "$2" --ei lain "$2" --eia data 1,2,9 >/dev/null; sleep 1; }
# kereta olok-olok di sebalik perkhidmatan FlyAudio: bait pintu dan RPM
kereta() { adb shell am broadcast -n com.flyaudio.carservice/.Kawal --ei pintu "$1" --ei rpm "$2" >/dev/null; sleep 2; }
if [ -n "$LEBAR" ]; then
  gambar lebar-1-utama
  tekan 1895 760; gambar lebar-2-pusat
  kereta 0 848
  sentuh "BMW Electronics" 7; gambar lebar-3-elektronik
  sentuh "Teach A Signal"; adb shell input swipe 1200 500 1200 150 400; sleep 2; sentuh But; sentuh Next; kereta 8 848; sentuh Next; kereta 0 848; sentuh Next 4
  sentuh "Teach A Signal"; sentuh "Engine Speed"; adb shell input text 850; sentuh Next; sentuh OK
  kereta 64 2067
  sentuh "Teach A Signal"; sentuh "Engine Speed"; adb shell input text 2070; sentuh Next 4
  sentuh "Send Report"; gambar lebar-7-laporan; pokok | grep -o "Bingkai.*fly[^\"]*" | head -3; sentuh Close
  adb shell input swipe 1700 600 1700 100 500; sleep 2; adb shell input swipe 1700 600 1700 100 500; sleep 3; gambar lebar-8-data
  a=$(pokok | grep -oE 'text="(Terbuka|Tertutup|2067 rpm)"' | sort -u | tr '\n' ' ')
  kereta 72 2067; sleep 2; b=$(pokok | grep -oE 'text="(Terbuka|Tertutup)"' | sort -u | tr '\n' ' '); echo "HASIL: $a / $b"
  sentuh Appearance 7; gambar lebar-4-rupa
  tekan 1200 760; gambar lebar-5-trip
  tekan 309 760 15; gambar lebar-6-peta
  adb logcat -d > skrin/log.txt
  if grep -A30 "FATAL EXCEPTION" skrin/log.txt; then exit 1; fi
  # pintu lain terbuka: but mesti kekal Tertutup
  case "$a/$b" in *2067*Tertutup*/*Terbuka*) exit 0;; *) echo "data FlyAudio tak dibaca"; exit 1;; esac
fi
gambar 1-utama
tekan 1007 602; gambar 2-pusat
isyarat 0 140; isyarat 0 132
sentuh "BMW Electronics" 6; gambar 3-elektronik
sentuh "View Signals"; gambar 4-isyarat; sentuh Close
sentuh "Teach A Signal"; gambar 5-ajar
sentuh But; sentuh Next; isyarat 1 132; gambar 6-ajar-but; sentuh Next; isyarat 0 132; sentuh Next 4
sentuh "Teach A Signal"; sentuh Coolant; adb shell input text 92; sentuh Next; gambar 7-ajar-suhu; sentuh "Pilih sekarang"; gambar 8-calon
pokok | grep -o 'text="canbusdisplay.suhu[^"]*"' | head -1; n=$(pokok | grep -o 'text="canbusdisplay.suhu[^"]*"' | head -1 | sed 's/text="//;s/"$//'); sentuh "$n" 4
isyarat 1 131
adb shell input swipe 700 480 700 120 500; sleep 2; adb shell input swipe 700 480 700 120 500; sleep 3; gambar 9-data
hasil=$(pokok | grep -oE 'text="(Terbuka|91 °C)"' | sort -u | tr '\n' ' '); echo "HASIL: $hasil"
sentuh Appearance 7; gambar 10-rupa
tekan 640 600; gambar 11-trip
tekan 166 602 15; gambar 12-peta
adb logcat -d > skrin/log.txt
if grep -A30 "FATAL EXCEPTION" skrin/log.txt; then exit 1; fi
adb shell pidof com.emy.bmw || exit 1
case "$hasil" in *91*Terbuka*) ;; *) echo "isyarat yang diajar tak dibaca"; exit 1;; esac

