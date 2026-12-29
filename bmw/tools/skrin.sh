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
kereta() { adb shell am broadcast -n com.flyaudio.carservice/.Kawal --ei pintu "$1" --ei rpm "$2" --ei undur "${3:-0}" >/dev/null; sleep 2; }
if [ -n "$LEBAR" ]; then
  gambar lebar-1-utama
  tekan 1895 760; gambar lebar-2-pusat
  kereta 0 848
  sentuh "BMW Electronics" 7; gambar lebar-3-elektronik
  sentuh "Send Report"; gambar lebar-7-laporan; sentuh Close
  adb shell input swipe 1700 600 1700 100 500; sleep 2; adb shell input swipe 1700 600 1700 100 500; sleep 3
  a=$(pokok | grep -oE 'text="(Terbuka|848 rpm|30 °C|33 L  ·  55 %|192,825 km)"' | sort -u | tr '\n' ' ')
  kereta 8 2067; sleep 2; b=$(pokok | grep -oE 'text="(Terbuka|2067 rpm)"' | tr '\n' ' '); echo "HASIL: $a / $b"; gambar lebar-8-data
  kereta 0 848
  # kamera undur: ajar gear R, kemudian dari launcher dan dari app lain
  adb shell appops set com.emy.bmw SYSTEM_ALERT_WINDOW allow
  depan() { adb shell dumpsys activity activities | grep -m1 mResumedActivity | grep -oE "com\.[a-z.]+/" ; }
  for _ in 1 2 3 4 5 6 7 8; do pokok | grep -q "Reverse Gear Signal" && break; adb shell input swipe 1700 300 1700 480 900; sleep 1; done; adb shell input swipe 1700 300 1700 400 900; sleep 1; gambar lebar-9-kamera
  sentuh "Reverse Gear Signal"; sentuh Next; kereta 0 848 1; sentuh Next; kereta 0 848; sentuh Next 4
  kereta 0 848 1; c="$(depan)"; kereta 0 848; sleep 4; c="$c $(depan)"
  adb shell am start -a android.settings.SETTINGS >/dev/null; sleep 4; c="$c $(depan)"; kereta 0 848 1; c="$c $(depan)"; kereta 0 848; sleep 4; c="$c $(depan)"; echo "KAMERA: $c"
  adb shell am start -W -n com.emy.bmw/com.aku.bmw.MainActivity >/dev/null; sleep 3
  tekan 2285 760; kereta 72 848; sleep 5; gambar lebar-10-pintu-utama
  tekan 1895 760; gambar lebar-11-pintu-pusat; sentuh "BMW Electronics" 6; gambar lebar-12-pintu-menu; kereta 0 848; sleep 3
  sentuh Appearance 7; gambar lebar-4-rupa
  tekan 1200 760; gambar lebar-5-trip
  tekan 309 760 15; gambar lebar-6-peta
  adb logcat -d > skrin/log.txt
  if grep -A30 "FATAL EXCEPTION" skrin/log.txt; then exit 1; fi
  [ "$c" = "com.flyaudio.carservice/ com.emy.bmw/ com.android.settings/ com.flyaudio.carservice/ com.emy.bmw/" ] || { echo "kamera undur gagal"; exit 1; }
  case "$a/$b" in *Terbuka*/*) ;; *192,825*30*33*848*/*2067*Terbuka*) exit 0;; esac
  echo "data BMW tak dibaca dengan betul"; exit 1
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
# uji 1.6: pintu ikut peta
