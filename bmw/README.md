# BMW Launcher

Launcher untuk skrin Android dalam BMW, dengan M3 (F80) 3D. App berasingan (`com.emy.bmw`): boleh dipasang bersama launcher Jazz, dan tak berkongsi fail dengannya.

![Pratonton](docs/pratonton.jpg)

## Data kereta

iDrive asal BMW bukan Android, jadi app ini perlukan skrin Android (head unit) yang dipasang pada BMW. Ada tiga sumber:

| Sumber | Perlu beli apa-apa? | Apa yang boleh dibaca |
|---|---|---|
| Skrin Android sendiri (kotak CAN) | Tidak | Bergantung pada jenama. App mencuba FYT dan Microntek; jenama lain hanya dikenali. |
| Adapter ELM327 Bluetooth pada port OBD | Ya | RPM, suhu enjin dan minyak enjin, turbo, minyak, bateri (yang enjin sokong), dan senarai modul BMW dengan kod ralat |
| GPS | Tidak | Laju, perjalanan, parking |

Skrin tiada standard untuk data CAN. Sebab itu ada **Teach A Signal**: buka dan tutup but sekali, dan app mencari isyaratnya sendiri. **Send Report** menghasilkan senarai isyarat supaya jenama itu boleh disokong terus.

App membaca sahaja. Ia tak mengunci pintu, menukar tetapan atau memadam kod ralat.

![BMW Electronics](docs/skrin/9-data.jpg)

Gambar di atas dari emulator dengan isyarat CAN olok-olok (`tools/skrin.sh`).

**Belum diuji pada kereta atau skrin sebenar:** sambungan FYT dan Microntek, dan imbasan modul melalui ELM327. Logik membaca jawapannya diuji dalam `ElektronikTest`. Banyak adapter ELM327 klon tak menyokong arahan yang diperlukan untuk imbasan modul.

## Bina

`cd bmw && gradle testDebugUnitTest assembleDebug` (JDK 17, Gradle 8.11.1), atau ambil APK dari workflow **Bina APK BMW**.

## Kereta 3D

`tools/m3` membina `m3.bin` dengan Python dan `bpy`: `python m3.py`, kemudian `node ringkas.js` untuk meringankannya. `node lihat.js keluar.png '[{"yaw":152,"pitch":4,"jarak":8}]'` memberi pratonton dengan shader app. `m3.blend` boleh dibuka dalam Blender.
