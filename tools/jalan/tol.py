"""Harga tol kelas 1 (kereta) -> assets/tol.txt untuk kedua-dua app.
Sumber (diambil Disember 2026, laman rasmi pengendali lebuh raya): tools/jalan/tol.json
  PLUS (juga ELITE, NKVE, BKE, LINKEDUA, SPDH, Jambatan P. Pinang): pengira tol plus.com.my
  LPT2/LPT1: lpt2.com.my   WCE dan SKVE: wce.com.my, skve.com.my   LATAR, MEX, LDP, SPRINT, KESAS, NPE, BESRAYA, DUKE, Grand Saga, LLB, SMART,
  Prolintas (AKLEH, GCE, SILK, LKSA, SUKE, DASH): laman masing-masing.   KLK: motorist.my (laman ANIH tidak boleh dibuka)
Baris: P lat lon kod   kod = harga plaza terbuka, atau SISTEM/PLAZA bagi tol tertutup;  F SISTEM/PLAZA PLAZA=harga ...
Guna: python3 tools/jalan/tol.py"""
import json, pathlib, re
A = pathlib.Path(__file__).resolve().parents[2]
D = json.load(open(A / 'tools/jalan/tol.json'))
titik = [l.split('\t') for l in open(A / 'bmw/app/src/main/assets/jalan.txt').read().splitlines() if l.startswith('T\t')]
# plaza terbuka: nama -> harga; (nama, lat 2 titik) untuk nama yang dikongsi
BUKA = {
    '2.10': 'Penchala|Petaling Jaya|Puchong Barat|Puchong Selatan', '3.00': 'Bukit Kiara|SMART Sg Besi|SMART Sungai Besi', '2.50': 'Pantai|Batu|Batu Tambahan|Ayer Panas|Sentul Pasar|Segambut|Ijok|Kuang Barat|Kuang Timur|Taman Rimba Templer',
    '2.00': 'Sunway|Awan Besar|Kemuning|Salak Selatan|MEX Salak Selatan', '2.20': 'MEX Seri Kembangan', '1.85': 'Loke Yew|Mines Utara|Mines Selatan', '2.30': "Pantai Dalam|PJS 5|Alam Damai|Bukit Teratai|Denai Alam|RRIM",
    '1.00': 'PJS 2', '2.13': "Dato' Keramat|AKLEH Datuk Keramat", '1.75': 'Bukit Jelutong|Elmina|Lagong', '1.66': 'Sungai Balak|Bukit Kajang|Sungai Long|Sg Long|Sg Ramal', '1.56': 'Seri Muda', '0.83': 'LKSA Alam Impian',
    '1.30': 'Batu 9|Batu 11|Kundang Barat|Kundang Timur', '1.15': 'Eco Grandeur', '1.50': 'Perai|Bagan Ajam', '1.20': 'Sungai Nyior', '6.00': 'Gombak', '3.50': 'Bentong'}
buka = {n: h for h, s in BUKA.items() for n in s.split('|')}
LAIN = {'Lorong Tol Berlapis GCE Bukit Jelutong': '1.75', 'Alam Damai Toll Plaza B1': '2.30', 'Alam Damai Toll Plaza B2': '2.30', 'Alam Damai Toll Plaza B3': '2.30', 'Beruas Toll Beruas': 'WCE/Beruas'}
WCE = {'SKVE Saujana Putra': 'SKVE Saujana Putra', 'Teluk Panglima Garang': 0, 'Pulau Indah': 0, 'Kota Seri Langat': 'Banting', 'SAE': 0, 'SAE/KESAS': 'SAE', 'Bandar Bukit Raja Selatan': 0, 'WCE Assam Jawa': 'Assam Jawa', 'Hutan Melintang': 0, 'WCE Hutan Melintang': 'Hutan Melintang',
       'Teluk Intan': 0, 'WCE Teluk Intan': 'Teluk Intan', 'Lekir': 'Kg Lekir', 'Sitiawan': 0, 'Sitiawan Utara': 'Sitawan Utara', 'Changkat Cermin': 0, 'Beruas': 0, 'Trong': 0, 'Taiping Selatan': 0, 'Taiping Selatan WCE': 'Taiping Selatan'}
LPT = {'Ajil': 0, 'Bukit Besi': 0, 'Cheneh': 0, 'Chenor': 0, 'Cukai': 'chukai', 'Gambang': 0, 'Jabor': 0, 'Karak': 0, 'Kerteh': 'kertih', 'Kijal': 0, 'Dungun': 0, 'Kuala Terengganu': 0, 'Kuantan': 0, 'Lanchang': 0, 'Maran': 0, 'Paka': 0,
       'Pelabuhan Kuantan': 'persimpangan-pelabuhan-kuantan', 'Sri Jaya': 0, 'Telemung': 0, 'Temerloh': 0}
nama = {v: k for k, v in D['plus_nama'].items()}
nama |= {'Hutan Kampung': 'HKG', 'Bandar Baru': 'BBR', 'Bandar Cassia': 'BCS', 'Nilai': 'BBN', 'Pedas': 'PLI', 'Simpang Ampat': 'SAT', 'Putra Heights': 'PHT', 'Southville City': 'PSV', 'Seremban Selatan': 'SBN', 'Jambatan Pulau Pinang': 'JPP',
         'PLUS Air Keroh': 'AKH', 'PLUS Seremban Entry': 'SBN', 'PLUS Seremban Exit': 'SBN'} | {'PLUS ' + n: nama[n] for n in ('Bukit Gambir', 'Bukit Raja', 'Damansara', 'Jasin', 'Pagoh', 'Senawang', 'Seremban', 'Tangkak')}
H = D['plus']; terbuka = {k[:3]: v for k, v in H.items() if k[:3] == k[4:] and v} | {'SNU': '0.66'}
tutup = {('PLUS', *k.split('/')): v for k, v in H.items() if k[:3] != k[4:] and v and float(v) > 0 and not (set(k.split('/')) & set(terbuka))}
tutup |= {('LPT', *(x.replace('kuala-dungun', 'dungun') for x in k.split('/'))): v for k, v in D['lpt'].items() if v}
tutup |= {('WCE', *k.split('/')): v for k, v in D['wce'].items()} | {('WCE', *k.split('/')): v for k, v in D['skve'].items()}
kenal = {(s, x) for s, a, b in tutup for x in (a, b)}


def kod(lat, lon, n):
    if n in LAIN: return LAIN[n]
    n = re.sub(r'^Tol ', '', n)
    if n == 'Damansara' and lat < 3.132: return '2.00'                                      # SPRINT
    if n == 'Putrajaya' and lat > 2.94: return '3.50'                                       # MEX
    if n == 'Kota Damansara' and lon > 101.595: return '2.30'                               # DASH
    if n == 'Ampang': return '2.30' if lat < 3.16 else ''                                   # SUKE; SPE tiada data
    if n == 'Bukit Raja' and lat < 3.072: return ''                                         # NNKSB tiada data
    if n == 'Ayer Hitam' and lat > 2.5: return 'WCE/Ayer Hitam'                             # SKVE
    if n == 'PLUS Ebor': return 'PLUS/EBS' if lat < 3.06 else 'PLUS/EBN'
    if n.endswith('Port Dickson'): return 'PLUS/PDU' if lat > 2.689 else 'PLUS/PDS'
    if n in buka: return buka[n]
    if n in WCE: return 'WCE/' + (WCE[n] or n)
    if n in LPT: return 'LPT/' + (LPT[n] or n.lower().replace(' ', '-'))
    return terbuka.get(nama[n], 'PLUS/' + nama[n]) if n in nama else ''


keluar = []; tiada = {}
for _, a, o, _, n in titik:
    k = kod(float(a), float(o), n)
    if '/' in k and tuple(k.split('/')) not in kenal: k = ''
    if k: keluar.append(f'P\t{a}\t{o}\t{k}')
    else: tiada[n] = tiada.get(n, 0) + 1
baris = {}
for (s, a, b), v in sorted(tutup.items()): baris.setdefault(f'F\t{s}/{a}\t', []).append(f'{b}={v}')
teks = '\n'.join(keluar + [k + ';'.join(v) for k, v in baris.items()]) + '\n'
for p in ('bmw/app', 'app'): (A / p / 'src/main/assets/tol.txt').write_text(teks)
guna = {l.split('\t')[3] for l in keluar}
print(len(keluar), 'titik ada harga;', len(tutup), 'pasangan;', len(teks), 'bait; tiada harga:', tiada)
print('plaza PLUS tanpa titik:', [f'{k} {v}' for k, v in D['plus_nama'].items() if f'PLUS/{k}' not in guna and k not in terbuka])
