# Zulhel Launcher

![Skrin utama](docs/utama.jpg)
![Navigasi](docs/navigasi.jpg)

Launcher Android untuk player kereta, gaya skrin Proton X50 tetapi untuk **Honda Jazz**.

- **Home**: Jazz 3D di lebuh raya dengan latar Kuala Lumpur (fajar, siang, senja, malam atau ikut waktu), atau gambar sendiri, kad cuaca, lagu, navigasi, waktu solat dan Phone Link.
- **Menu kawalan** (ikon gear): Control Centre, Vehicle Control, Driving, Lighting, ADAS, VR, Appearance, Prayer Times, System, Trip Computer.
- **Maps sendiri** (ikon anak panah): peta gelap 3D dengan bangunan, carian, petrol/masjid/parking berdekatan, arahan belok demi belok dengan suara, dan kira semula laluan bila tersasar.
- **Dok**: telefon, maps, muzik, volume, laju GPS, kecerahan, tetapan, semua app, home.

APK dibina oleh GitHub Actions: buka tab **Actions**, pilih binaan terbaru, muat turun `launcher-apk`.

## Maps

Enjin lukisan [MapLibre](https://maplibre.org) dengan gaya sendiri dalam `app/src/main/assets/peta.json`. Logik navigasi dalam `Navigasi.kt`.
Semua servis percuma tanpa kunci, dan perlukan internet (kawasan yang pernah dibuka disimpan sehingga 300 MB):

| Guna | Servis |
|---|---|
| Peta | OpenFreeMap (data © OpenStreetMap contributors) |
| Laluan | OSRM (routing.openstreetmap.de, sandaran router.project-osrm.org) |
| Carian | Photon, sandaran Nominatim |
| Tempat berdekatan | Overpass |
| Cuaca | Open-Meteo |
| Waktu solat | api.waktusolat.app |

## Model Jazz

Model Jazz dibina dalam **Blender**: `tools/jazz3d/jazz.blend`. Untuk jana semula: `pip install bpy numpy`, kemudian `python tools/jazz3d/jazz.py` (menulis `app/src/main/assets/kereta/jazz.bin`). Pratonton: `node lihat.js keluar.png '[{"yaw":40,"pitch":10,"jarak":8}]'` (perlukan Playwright).

## Latar dan suara

- `tools/latar/latar.py` menghasilkan empat suasana daripada satu foto bandar.
- `tools/suara/suara.py` menjana klip arahan English dengan model [Kokoro-82M](https://huggingface.co/hexgrad/Kokoro-82M) (Apache 2.0).

## Tempat

`tools/tempat/tempat.py` membina `assets/tempat.dat` (kira-kira 939 ribu tempat di Malaysia, Singapura dan Brunei) daripada [Overture Maps](https://overturemaps.org) places, lesen CDLA-Permissive-2.0, sebahagian daripada Foursquare (Apache 2.0). Cawangan rasmi beberapa rangkaian datang daripada [All The Places](https://www.alltheplaces.xyz) (CC0), dan `tools/tempat/tambahan.tsv` untuk kedai yang tertinggal.
