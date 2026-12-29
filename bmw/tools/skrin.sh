#!/bin/bash
# Buka app dalam emulator, hantar isyarat CAN olok-olok, dan ambil gambar setiap halaman. Gagal kalau app terhenti.
mkdir -p skrin
adb shell wm size 720x1280; adb shell wm density 160
adb shell settings put secure immersive_mode_confirmations confirmed
adb install -r bmw/app/build/outputs/apk/debug/app-debug.apk
adb shell pm grant com.emy.bmw android.permission.ACCESS_FINE_LOCATION
adb emu geo fix 101.6869 3.1390
adb logcat -c
adb shell am start -W -n com.emy.bmw/com.aku.bmw.MainActivity
sleep 25
gambar() { adb exec-out screencap -p > "skrin/$1.png"; }
tekan() { adb shell input tap "$1" "$2"; sleep "${3:-4}"; }
isyarat() { adb shell am broadcast -a com.microntek.canbusdisplay --ei but "$1" --ei suhu "$2" --eia data 1,2,"$1" >/dev/null; sleep 1; }
gambar 1-utama
tekan 1007 679; gambar 2-pusat
isyarat 0 132; isyarat 0 133
tekan 1155 217 6; gambar 3-elektronik
tekan 700 330 2; gambar 4-ajar
adb shell input keyevent 4; sleep 1
tekan 700 400 3; gambar 5-isyarat
adb shell input keyevent 4; sleep 1
adb shell input swipe 700 550 700 100 400; sleep 2; gambar 6-elektronik-bawah
adb shell input swipe 700 550 700 100 400; sleep 2; gambar 7-elektronik-hujung
tekan 1155 547 8; gambar 8-rupa
tekan 1155 151; gambar 9-kenderaan
adb logcat -d > skrin/log.txt
if grep -A30 "FATAL EXCEPTION" skrin/log.txt; then exit 1; fi
adb shell pidof com.emy.bmw
