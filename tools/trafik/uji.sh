#!/bin/bash
# Peta dengan trafik dalam emulator: pilihan laluan, jem, dan cadangan jalan lain. Guna: uji.sh <appId> <aktiviti> <apk> <nama prefs> <lebar>x<tinggi> <density>
APP=$1; AKT=$2; mkdir -p skrin
pip install -q mapbox-vector-tile; python3 tools/trafik/palsu.py 8099 > skrin/palsu.log 2>&1 & P=$!
# Zygote emulator kadang-kadang mula sebelum tetapan heap dibaca, dan app dapat 16 MB sahaja. Mula semula dengan had seperti player.
adb root; sleep 3; adb wait-for-device; adb shell setprop dalvik.vm.heapsize 192m; adb shell setprop dalvik.vm.heapgrowthlimit 128m
adb shell setprop sys.boot_completed 0; adb shell stop; sleep 2; adb shell start
for _ in $(seq 60); do [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = 1 ] && break; sleep 2; done; sleep 10; adb unroot; sleep 3; adb wait-for-device
adb shell input keyevent 82
adb shell wm size "$5"; adb shell wm density "$6"
adb shell settings put secure immersive_mode_confirmations confirmed
adb shell settings put global window_animation_scale 0
adb shell setprop debug.waktu siang
adb shell setprop debug.trafik http://10.0.2.2:8099
adb install -r "$3"; adb shell pm grant "$APP" android.permission.ACCESS_FINE_LOCATION
adb emu geo fix 101.6869 3.1390; adb logcat -c
echo "<?xml version='1.0' encoding='utf-8' standalone='yes' ?><map><string name=\"tt_kunci\">ujian123</string></map>" > /tmp/p.xml
adb push /tmp/p.xml /data/local/tmp/p.xml; adb shell chmod 644 /data/local/tmp/p.xml
adb shell run-as "$APP" sh -c "'mkdir -p shared_prefs && cp /data/local/tmp/p.xml shared_prefs/$4.xml'"
# gambar juga dicetak ke log (base64) supaya boleh dilihat tanpa memuat turun artifact
gambar() { adb exec-out screencap -p > "skrin/$1.png"; convert "skrin/$1.png" -resize 1300x -quality 75 /tmp/g.jpg; echo "GAMBAR $1 $(base64 -w0 /tmp/g.jpg)"; }
# Peta sentiasa bergerak, jadi uiautomator tak dapat baca; teks dibaca daripada gambar. Baris: "x y perkataan"
BESAR=$([ "${5%x*}" -gt 800 ] && echo 100 || echo 200)
# dua cara: kelabu untuk teks pudar, ambang untuk teks putih atas butang berwarna
baca() { adb exec-out screencap -p > /tmp/b.png; local h; for h in "" "-threshold 70%"; do convert /tmp/b.png -alpha off -resize $BESAR% -colorspace Gray $h -negate /tmp/c.png
  tesseract /tmp/c.png - --psm 11 tsv 2>/dev/null | awk -F'\t' -v z=$BESAR 'NR>1&&$12!=""&&$11>20{print int(($7+$9/2)*100/z), int(($8+$10/2)*100/z), $12}'; done; }
sentuh() { local b; for _ in 1 2 3 4; do b=$(baca | grep -E " $1$" | tail -1); [ -n "$b" ] && break; sleep 1; done
  [ -z "$b" ] && { echo "TIADA: $1"; gambar gagal; baca | tr '\n' '|'; tamat 1; }; set -- $b; adb shell input tap "$1" "$2"; }
tamat() { adb logcat -d > skrin/log.txt; grep -oE "[0-9]+% free, [0-9]+[KM]B/[0-9]+[KM]B" skrin/log.txt | sort | uniq -c | sort -rn | head -5; grep -E "OutOfMemory|bad_alloc" skrin/log.txt | cut -c1-250 | head -5; tail -30 skrin/palsu.log | cut -c1-250; kill $P; grep -A30 "FATAL EXCEPTION" skrin/log.txt && exit 1; exit "$1"; }
panel() { adb exec-out screencap -p > /tmp/b.png; convert /tmp/b.png -alpha off -gravity NorthEast -crop 28%x65%+0+0 +repage -resize 250% -colorspace Gray -negate -normalize /tmp/d.png; tesseract /tmp/d.png - --psm 6 2>/dev/null; }
ada() { local t; for _ in 1 2 3; do t=$( (baca | cut -d' ' -f3-; panel) | tr '\n' ' '); echo "$t" | grep -qiE "$1" && { echo "ok: $1"; return; }; sleep 1; done; echo "GAGAL: $1 | $t"; S=1; }
S=0
adb shell am start -W -n "$APP/$AKT"; sleep 25
adb shell "am start -n $APP/$AKT -a android.intent.action.VIEW -d 'geo:0,0?q=3.1579,101.7116(KLCC)'"; sleep 18
gambar 1-pilihan; ada 'Arrive [0-9]{2}:[0-9]{2}'; ada "[+‘'’] ?[0-9]+ min"
adb emu geo fix 101.6869 3.1390
sentuh Start; sleep 5; gambar 2-navigasi; ada 'Traffic jam'
# semakan setiap 15 saat dalam emulator; jalan lain dicadangkan
for i in $(seq 25); do adb emu geo fix "101.68690$((i % 9 + 1))" 3.1390 >/dev/null; sleep 1; baca | grep -q "Faster" && break; done
gambar 3-cadangan; ada 'Faster route'; ada 'save [0-9]+ min'
sentuh Switch; sleep 5; gambar 4-tukar; baca | grep -q "Faster" && { echo "GAGAL: cadangan tak hilang"; S=1; }
# simpang besar 130 m sebelum belok
set -- $(grep ^SIMPANG skrin/palsu.log | tail -1); adb emu geo fix "$2" "$3"; sleep 3; adb emu geo fix "$2" "$3"; sleep 5; gambar 5-simpang; ada 'lanes?'; echo "$*"
# lebuh raya: tol dan R&R
adb emu geo fix 101.7075 3.0420; sleep 5
adb shell "am start -n $APP/$AKT -a android.intent.action.VIEW -d 'geo:0,0?q=2.7258,101.9378(Seremban)'"; sleep 15
gambar 6-tol; ada '[0-9] ?toll'; ada 'RM ?[0-9]'; sentuh Start; sleep 7; gambar 7-lebuhraya; ada 'Tol '; ada 'R ?& ?R|rehat|hentian'; ada 'Touch|RFID|Entry'
# plaza tol 3D: 140 m dan betul-betul sebelum palang
set -- $(grep ^TOL skrin/palsu.log | tail -1); echo "$*"; for _ in 1 2 3; do adb emu geo fix "$2" "$3"; sleep 2; done; sleep 4; gambar 8-tol3d
for i in 1 2 3 4 5 6; do adb emu geo fix $(awk -v a="$2" -v b="$3" -v c="$5" -v d="$4" -v k=$i 'BEGIN{k=k*0.14; printf "%.6f %.6f", a+(c-a)*k, b+(d-b)*k}'); sleep 1; done; sleep 2; gambar 9-palang
# peta cerah siang, gelap malam: bertukar sendiri dalam masa seminit
terang() { convert "skrin/$1.png" -alpha off -gravity West -crop 30%x40%+150+0 -colorspace Gray -format '%[fx:int(mean*100)]' info:; }
adb shell setprop debug.waktu malam; sleep 65; gambar 10-malam; A=$(terang 9-palang); B=$(terang 10-malam)
[ "$A" -gt 60 ] && [ "$B" -lt 50 ] && echo "ok: siang $A malam $B" || { echo "GAGAL: siang $A malam $B"; S=1; }
# kebocoran memori: pandu berulang antara dua tempat, ukur timbunan Java dan native selepas GC (KB)
memori() { local p; p=$(adb shell pidof "$APP" | tr -d '\r'); adb shell run-as "$APP" kill -10 "$p"; sleep 2
  adb shell dumpsys meminfo "$APP" | tr -d '\r' | awk '/Java Heap:/{j=$3} /Native Heap:/{n=$3} /TOTAL:/{t=$2} END{print j, n, t}'; }
adb shell getprop | grep heap
for k in 0 1 2 3 4 5 6 7 8; do
  for i in $(seq 24); do adb emu geo fix $(awk -v i=$i -v a="$2" -v b="$3" -v c="$5" -v d="$4" 'BEGIN{t=(i<13?i:25-i)/13; printf "%.6f %.6f", a+(c-a)*t, b+(d-b)*t}') >/dev/null; sleep 1; done
  M=$(memori); echo "MEMORI $k $M"; [ $k = 2 ] && M1=${M%% *}; done
M2=${M%% *}; [ "$M2" -lt $((M1 + 6000)) ] && echo "ok: memori $M1 -> $M2 KB" || { echo "GAGAL: memori naik $M1 -> $M2 KB"; S=1; }
echo "HASIL: $S"; tamat $S
