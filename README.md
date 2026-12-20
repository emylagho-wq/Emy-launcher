# Emy-launcher

Repo ni ada dua app:

| Modul | App | Untuk |
|---|---|---|
| `app` | Launcher Aku | Skrin kereta (head unit) |
| `tv`  | **Emy TV** | Google TV / Android TV (Mi TV) — gaya iOS dengan *liquid glass* |

## Emy TV

Launcher TV gaya iOS / tvOS dengan kesan kaca cecair (liquid glass) lutsinar:

- Widget jam berkaca (salam, jam, tarikh, matahari/bulan)
- Grid app 7 × 2 dengan ikon squircle gaya iOS, berhalaman (kiri/kanan), titik halaman berkaca
- Dok berkaca di bawah untuk app kegemaran
- Kanta fokus "cecair" yang meluncur dan meregang ikut D-pad, membesarkan latar di bawahnya
- Tema **Cuaca**: langit 3D yang dilukis oleh GPU (awan bervolume, cahaya atmosfera, gunung, hujan berlapis, kilat) dan beranimasi yang ikut cuaca sebenar (Open-Meteo, dikemas kini setiap 30 minit)
  dan waktu (siang / senja / malam dari waktu Syuruk & Maghrib): hujan, ribut petir, awan, kabus,
  matahari, bulan dan bintang. Bar widget (jam, rangkaian, waktu solat, radio, cuaca) mengembang bila
  fokus di atas dan mengecil jadi pil; warna kaca ikut suasana langit
- Tema **Panggung**: pemandangan besar yang bergerak perlahan, jam & tarikh kecil, rak kaca dengan
  banner asli app, widget "Sedang dimainkan" untuk radio, dan Pusat kawalan (Wi‑Fi, bunyi, radio,
  latar, screensaver, tetapan)
- Dua tema (Tetapan → Tema): **Kaca putih** (minimalis) atau **Neon malam**: latar biru gelap
  bergrid bintik, ucapan besar, jam besar, butang "Sambung" untuk app terakhir, dan satu baris
  kad app bernombor yang bercahaya oren bila dipilih
- Jam dan waktu solat minimalis (kiraan JAKIM, tanpa internet). Tukar lokasi di Tetapan → Lokasi waktu solat
- 10 pilihan font (Pixel, Arked retro, Terminal, Silkscreen, Moden, Bulat, Comel, Klasik,
  Tulisan tangan, atau font sistem). Semua font lesen SIL OFL, lihat `tv/src/main/assets/fonts/*-OFL.txt`
- Pilihan bahasa: Bahasa Melayu atau English (Tetapan → Bahasa)
- Ikon beranimasi bila dipilih: melompat sekali dan bergoyang sedikit (boleh dimatikan di Tetapan)
- Screensaver minimalis: jam di kiri, kata-kata (Al-Quran, hadis, peribahasa) dan tayangan gambar
  tenang yang bergerak perlahan. Gambar: 6 pemandangan yang dilukis oleh app (gunung berkabus, senja
  di tasik, laut, bukit pasir, hutan pain, bukit hijau), atau **gambar sendiri** dari folder Pictures
  di TV / pendrive (Tetapan → Gambar → Gambar saya).
  Bila kata-kata bertukar, huruf-hurufnya gugur dan bertaburan ditiup angin bersama daun-daun.
  Mula selepas 3 minit tanpa sentuhan remote (boleh ubah di Tetapan)
- Muzik screensaver: Chiptune Emy (gubahan asal, dijana oleh `tools/cipta_muzik.py`), atau
  **lagu sendiri**: salin MP3 ke folder Music di TV atau ke pendrive, kemudian pilih
  Tetapan → Muzik → Lagu saya. Lagu dimainkan secara rawak.
- 7 wallpaper: Putih (asal), Aurora, Senja, Lautan, Malam, Hutan, Pagi
- Menu berkaca: tekan lama **OK** pada app → Buka / Tambah ke Dok / Maklumat app / Nyahpasang
- Butang **Back** atau **Home** kembali ke halaman pertama

### Dapatkan APK

1. Buka tab **Actions** di GitHub → run terbaru "Bina APK".
2. Muat turun artifact **emy-tv-apk** (fail zip, dalamnya `tv-debug.apk`).
3. Pasang ke TV: salin melalui pendrive dan buka dengan app fail (cth. *File Commander*),
   atau guna app **Send Files to TV**, atau `adb install tv-debug.apk`.

### Google Play Protect

Play Protect mungkin menyekat pemasangan ("App blocked to protect your device") kerana Emy TV
menggunakan kebenaran Accessibility untuk penjaga butang Home. Untuk pasang: matikan sementara
Play Protect (Play Store → Play Protect → tetapan), pasang Emy TV, kemudian hidupkan semula.

### Jadikan launcher utama di Mi TV (Google TV)

Google TV tak bagi tukar launcher dari Tetapan. Emy TV ada "penjaga" butang Home terbina:

1. Buka Emy TV → ⚙️ → **Butang Home → Emy TV**. Tetapan Kebolehcapaian (Accessibility) TV akan terbuka.
   Jika tidak, buka sendiri: Tetapan TV → Pilihan Peranti (Device Preferences) / Sistem → Kebolehcapaian.
2. Pilih **Emy TV: butang Home**, kemudian hidupkan dan tekan **OK / Allow**.
3. Sekarang bila butang Home ditekan, Emy TV akan dibuka (skrin utama asal mungkin terpapar sekejap).

Servis ini hanya melihat nama app yang dibuka, bukan kandungan skrin. Kalau TV tak benarkan
servis ini dihidupkan, ia boleh dihidupkan dari komputer dengan ADB:

```sh
adb shell settings put secure enabled_accessibility_services com.emy.tv/com.emy.tv.PenjagaHome
adb shell settings put secure accessibility_enabled 1
```

Atau guna salah satu cara di bawah:


**Cara A — app pemeta butang (tak perlu komputer):** pasang *Button Mapper* / *Home Button Launcher*
dari Play Store, set butang Home buka **Emy TV**.

**Cara B — ADB (dari komputer):** hidupkan *Developer options* → *USB/Network debugging* di TV, kemudian:

```sh
adb connect <IP-TV>
adb install tv-debug.apk
# matikan launcher Google TV (boleh dipulihkan)
adb shell pm disable-user --user 0 com.google.android.apps.tv.launcherx
adb shell pm disable-user --user 0 com.google.android.tungsten.setupwraith
```

Untuk pulihkan launcher asal:

```sh
adb shell pm enable com.google.android.apps.tv.launcherx
adb shell pm enable com.google.android.tungsten.setupwraith
```

> Pada sesetengah firmware Mi TV, mematikan launcher asal boleh menjejaskan ciri seperti
> cadangan kandungan atau Google Assistant pada skrin utama. Cara A lebih selamat.

### "Sedang dimainkan" dari Spotify / YouTube Music (tema Panggung)

Supaya Emy TV boleh tunjuk lagu dari app lain (kulit album, tajuk, butang main/jeda), beri akses pemberitahuan:

1. Pusat kawalan → butang bulat ♪ (**Muzik app lain**) → hidupkan **Emy TV** dalam senarai.
2. Jika TV sembunyikan tetapan itu, guna komputer (ADB, sama seperti bahagian launcher di atas):

```
adb shell cmd notification allow_listener com.emy.tv/com.emy.tv.PendengarMedia
```

### Matikan "TV tutup sendiri"

Emy TV → Tetapan → **TV tutup sendiri** → *Jangan biar TV tutup sendiri* (hidup secara asal). Ini kekalkan skrin hidup semasa Emy TV dibuka.

Supaya TV tak tutup sendiri langsung (termasuk semasa tonton app lain):

- Di TV: Tetapan → Sistem → Kuasa & tenaga → Penjimat tenaga / "Matikan paparan" → **Tidak sekali-kali**, atau
- Melalui komputer (sekali sahaja), kemudian pilih semula pilihan di atas dalam Emy TV:

```
adb shell pm grant com.emy.tv android.permission.WRITE_SECURE_SETTINGS
```

### Azan — TV bangun sendiri waktu solat

Emy TV → Tetapan → **Azan**: *Semua 5 waktu* (asal), *Subuh sahaja* atau *Mati*.

Bila masuk waktu: TV bangun dari mod tidur, video yang sedang main berhenti, azan keluar di skrin dengan maksud dan jawapannya, kemudian doa selepas azan, dan akhir sekali TV tanya **"Dah solat?"** (*Belum* = diingatkan lagi 10 minit).

- **Suara azan:** sudah ada dalam app — Zohor, Asar, Maghrib dan Isyak guna azan Masjid Nabawi (Madinah); Subuh guna azan Subuh berasingan (dengan *Aṣ-ṣalātu khairum minan-naum*). Tulisan di skrin bergerak ikut suara. Boleh tukar ke *Senyap* atau fail azan sendiri dalam Tetapan → Azan → Suara azan.
- **Syarat:** TV perlu dalam mod tidur biasa (tekan butang power remote). Jangan cabut plug.

### Kredit rakaman azan (Wikimedia Commons, CC BY 3.0)

- Zohor–Isyak: "Call to prayer from the Prophet's Mosque" oleh **ejaz215**, [Wikimedia Commons](https://commons.wikimedia.org/wiki/File:33937_ejaz215_call-to-prayer-from-the-prophet-s-mo.ogg), lesen [CC BY 3.0](https://creativecommons.org/licenses/by/3.0/). Diubah: dimampatkan ke Opus dan diselaraskan kekuatan bunyi.
- Subuh: "Eid al-Fitr Fajr azan at Malmö Mosque – 19 August 2012" oleh **Islamic Center Malmö**, [Wikimedia Commons](https://commons.wikimedia.org/wiki/File:Eid_al-Fitr_Fajr_azan_at_Malm%C3%B6_Mosque_-_19_August_2012.webm), lesen [CC BY 3.0](https://creativecommons.org/licenses/by/3.0/). Diubah: audio sahaja, dipotong di akhir azan, dimampatkan ke Opus dan diselaraskan kekuatan bunyi.
