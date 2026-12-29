# Tol, R&R dan kamera AES Malaysia daripada OpenStreetMap (ODbL) -> assets/jalan.txt kedua-dua launcher.
# Baris: jenis<TAB>lat<TAB>lon<TAB>kemudahan<TAB>nama. jenis: T tol, R R&R/hentian, K kamera. kemudahan: p petrol, m makan, s surau
# Guna: python3 tools/jalan/jalan.py
import collections, json, math, pathlib, re, sys, time, urllib.parse, urllib.request
TANYA = '''[out:json][timeout:240];area["ISO3166-1"="MY"][admin_level=2]->.m;
(node[barrier=toll_booth](area.m);node[highway=toll_gantry](area.m);nwr[highway~"^(services|rest_area)$"](area.m);
nwr[amenity][name~"^(R&R|R & R|RnR|Hentian Rehat|Hentian Sebelah)",i](area.m);node[highway=speed_camera](area.m);
nwr[name~"(plaza tol|toll plaza|^tol )",i](area.m););out center tags;
nwr[highway~"^(services|rest_area)$"](area.m)->.r;
nwr[amenity~"^(fuel|restaurant|food_court|fast_food|cafe|place_of_worship)$"](around.r:180);out center tags;'''


def ambil():
    for u in ('https://overpass-api.de/api/interpreter', 'https://overpass.kumi.systems/api/interpreter', 'https://overpass.private.coffee/api/interpreter') * 3:
        try:
            r = urllib.request.Request(u, urllib.parse.urlencode({'data': TANYA}).encode(), {'User-Agent': 'jalan-data/1.0'})
            j = json.loads(urllib.request.urlopen(r, timeout=280).read())
            if j['elements']: return j['elements']
        except Exception as e: print(u, e, file=sys.stderr); time.sleep(15)
    raise SystemExit('overpass gagal')


def jarak(a, b): return math.hypot((a[0] - b[0]) * 110574, (a[1] - b[1]) * 111320 * math.cos(math.radians(a[0])))


E = {(e['type'], e['id']): e for e in ambil()}.values()
di = lambda e: (e['lat'], e['lon']) if 'lat' in e else (e['center']['lat'], e['center']['lon'])
tag = lambda e: e.get('tags', {})
nama = lambda e: ' '.join((tag(e).get('name') or '').split())
istol = lambda e: tag(e).get('barrier') == 'toll_booth' or tag(e).get('highway') == 'toll_gantry'
plaza = [(di(e), nama(e)) for e in E if re.search(r'\btol', nama(e), re.I)]
hasil = []
for e in filter(istol, E):
    n = nama(e) if re.search(r'[A-Za-z]{4}', nama(e)) else ''
    if not n or not re.search('tol', n, re.I):
        d = min(((jarak(di(e), p), q) for p, q in plaza), default=(9e9, ''))
        if d[0] < 350: n = d[1]
    n = re.sub(r'\s*\(.*?\)', '', re.sub(r'^(plaza toll?|toll? plaza|toll)\s+', 'Tol ', n, flags=re.I)); n = re.sub(r'(.+?)\s+(toll plaza|plaza tol|toll)$', r'Tol \1', n, flags=re.I)
    hasil.append(('T', *di(e), '', n or 'Tol'))
kemudahan = [(di(e), {'fuel': 'p', 'place_of_worship': 's'}.get(tag(e).get('amenity'), 'm')) for e in E if tag(e).get('amenity')]
rnr = sorted((e for e in E if tag(e).get('highway') in ('services', 'rest_area') or re.match(r'(R ?& ?R|RnR|Hentian (Rehat|Sebelah))', nama(e), re.I)), key=lambda e: (tag(e).get('highway') not in ('services', 'rest_area'), not nama(e)))
ada = []
for e in rnr:
    if istol(e) or any(jarak(di(e), p) < 150 for p in ada): continue
    ada.append(di(e)); f = {k for p, k in kemudahan if jarak(p, di(e)) < 250}
    if nama(e) and (not re.search(r'R ?& ?R|rnr|rehat|rawat|hentian|\blay|\brest\b|\brtc', nama(e), re.I) or re.search('car wash|restoran', nama(e), re.I)): continue     # kedai yang salah label
    n = nama(e) or ('R&R' if tag(e).get('highway') == 'services' else 'Hentian rehat')
    hasil.append(('R', *di(e), ''.join(sorted(f)), re.sub(r'^(Kawasan |Hentian )?Rehat (dan|&) Rawat(an)?( dan Rawatan)?\s*', 'R&R ', n, flags=re.I)))
hasil += [('K', *di(e), tag(e).get('maxspeed', ''), 'AES') for e in E if tag(e).get('highway') == 'speed_camera']
teks = ''.join(f'{j}\t{a:.5f}\t{o:.5f}\t{f}\t{n}\n' for j, a, o, f, n in sorted(set(hasil)))
for a in ('app', 'bmw/app'): (pathlib.Path(__file__).parents[2] / a / 'src/main/assets/jalan.txt').write_text(teks)
print(collections.Counter(b[0] for b in hasil), 'tol tanpa nama', sum(b[0] == 'T' and b[4] == 'Tol' for b in hasil))
