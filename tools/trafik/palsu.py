# TomTom olok-olok untuk ujian emulator: bentuk jalan sebenar (OSRM, OpenFreeMap), trafik rekaan.
# Guna: pip install mapbox-vector-tile; python3 tools/trafik/palsu.py; adb shell setprop debug.trafik http://10.0.2.2:8099
import gzip, json, math, re, sys, urllib.request, zlib
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
import mapbox_vector_tile as mvt


def ambil(u):
    r = urllib.request.urlopen(urllib.request.Request(u, headers={'User-Agent': 'ujian-trafik/1.0', 'Accept-Encoding': 'gzip'}), timeout=25)
    d = r.read()
    return gzip.decompress(d) if d[:2] == b'\x1f\x8b' else d


def jarak(a, b):
    return math.hypot((a[0] - b[0]) * 110574, (a[1] - b[1]) * 111320 * math.cos(math.radians(a[0])))


def osrm(a, b):
    for asas in ('https://routing.openstreetmap.de/routed-car', 'https://router.project-osrm.org'):
        try: return json.loads(ambil(f'{asas}/route/v1/driving/{a[1]},{a[0]};{b[1]},{b[0]}?overview=full&geometries=geojson&steps=true&alternatives=3'))['routes']
        except Exception as e: print('osrm', asas, e, flush=True)
    raise RuntimeError('osrm')


def lorong(ins):
    """Lorong rekaan sebelum simpang pertama: 4 lorong, ambil yang sebelah arah belok"""
    if len(ins) < 3 or 'LEFT' not in ins[1]['maneuver'] and 'RIGHT' not in ins[1]['maneuver']: return []
    i = ins[1]['pointIndex']; kiri = 'LEFT' in ins[1]['maneuver']; b = 'LEFT' if kiri else 'RIGHT'
    l = [dict(directions=[b], follow=b), dict(directions=[b, 'STRAIGHT'], follow=b), dict(directions=['STRAIGHT']), dict(directions=['STRAIGHT'])]
    return [dict(startPointIndex=max(0, i - 4), endPointIndex=i, sectionType='LANES', lanes=l if kiri else l[::-1])]


def rute(p, arahan, masa, jem, **s):
    """jem: [(mula 0-1, tamat 0-1, saat, tahap, jenis)]"""
    n = len(p) - 1; lambat = sum(j[2] for j in jem); masa += lambat
    k = [0.0]
    for x, y in zip(p, p[1:]): k.append(k[-1] + jarak(x, y))
    di = lambda f: min(range(n + 1), key=lambda i: abs(k[i] - f * k[-1]))
    t = lambda q: {'latitude': q[0], 'longitude': q[1]}
    ins = [dict(point=t(p[0]), pointIndex=0, travelTimeInSeconds=0, maneuver='DEPART', street=arahan[0][2] if arahan else '')]
    for titik, m, nama in arahan[1:]:
        i = min(range(n + 1), key=lambda i: jarak(p[i], titik))
        if ins[-1]['pointIndex'] < i < n: ins.append(dict(point=t(p[i]), pointIndex=i, travelTimeInSeconds=int(masa * k[i] / k[-1]), maneuver=m, street=nama))
    ins.append(dict(point=t(p[-1]), pointIndex=n, travelTimeInSeconds=int(masa), maneuver='ARRIVE'))
    # tol pertama pada laluan: 140 m sebelum plaza
    for x, y in TOL:
        i = min(range(n + 1), key=lambda i: jarak(p[i], (x, y)))
        if jarak(p[i], (x, y)) < 40 and k[i] > 400:
            q = max(j for j in range(n + 1) if k[j] <= k[i] - 140); print(f'TOL {p[q][1]:.6f} {p[q][0]:.6f} {x} {y}', flush=True)
    # untuk skrip ujian: kedudukan 130 m sebelum simpang pertama
    if len(ins) > 2:
        q = max((i for i in range(n + 1) if k[i] <= max(0, k[ins[1]['pointIndex']] - 130)), default=0)
        print(f"SIMPANG {p[q][1]:.6f} {p[q][0]:.6f} {ins[1]['maneuver']}", flush=True)
    return dict(summary=dict(lengthInMeters=int(k[-1]), travelTimeInSeconds=int(masa), trafficDelayInSeconds=int(lambat), **s), legs=[dict(points=[t(q) for q in p])],
                sections=[dict(startPointIndex=di(a), endPointIndex=di(b), sectionType='TRAFFIC', simpleCategory=c, delayInSeconds=d, magnitudeOfDelay=m) for a, b, d, m, c in jem] + lorong(ins),
                guidance=dict(instructions=ins))


def dari_osrm(r):
    p = [(y, x) for x, y in r['geometry']['coordinates']]; a = []
    for s in (s for l in r['legs'] for s in l['steps']):
        m = s['maneuver']; d = m.get('modifier', '')
        kod = 'ROUNDABOUT_CROSS' if m['type'] in ('roundabout', 'rotary') else ('KEEP_' if 'slight' in d else 'TURN_') + ('LEFT' if 'left' in d else 'RIGHT') if 'left' in d or 'right' in d else 'FOLLOW'
        a.append(((m['location'][1], m['location'][0]), kod, s['name'] or s.get('ref', '')))
    return p, a, r['duration']


def petak(z, x, y):
    global TEMPLAT
    if not TEMPLAT: TEMPLAT = json.loads(ambil('https://tiles.openfreemap.org/planet'))['tiles'][0]
    skala = 1
    while z > 14: z, x, y, skala = z - 1, x // 2, y // 2, skala * 2       # ujian sahaja: geometri tak dizum
    if skala > 1: return b''
    l = mvt.decode(ambil(TEMPLAT.format(z=z, x=x, y=y)), default_options={'y_coord_down': True}).get('transportation', {'features': []})
    f = []
    for q in l['features']:
        if q['properties'].get('class') not in ('motorway', 'trunk', 'primary', 'secondary') or 'LineString' not in q['geometry']['type']: continue
        c = json.dumps(q['geometry']['coordinates'][:1]); h = zlib.crc32(c.encode()) % 100 / 100
        p = dict(traffic_level=h, traffic_road_coverage='full' if q['properties'].get('oneway') else 'one_side', left_hand_traffic=True)
        if h > .97: p['road_closure'] = True
        f.append(dict(geometry=q['geometry'], properties=p))
    return mvt.encode([{'name': 'Traffic flow', 'features': f}], default_options={'y_coord_down': True, 'extents': 4096})


TEMPLAT = None
TOL = [tuple(map(float, l.split('\t')[1:3])) for l in open('bmw/app/src/main/assets/jalan.txt') if l.startswith('T\t')]


class H(BaseHTTPRequestHandler):
    protocol_version = 'HTTP/1.1'
    def log_message(self, *a): pass

    def hantar(self, kod, d, jenis):
        print(self.command, re.sub(r'key=\w+', 'key=…', self.path)[:170], kod, len(d), flush=True)
        self.send_response(kod); self.send_header('Content-Type', jenis); self.send_header('Content-Length', str(len(d))); self.end_headers(); self.wfile.write(d)

    def do_GET(self):
        try:
            m = re.match(r'/traffic/map/4/tile/flow/relative/(\d+)/(\d+)/(\d+)\.pbf', self.path)
            if m: return self.hantar(200, petak(*map(int, m.groups())), 'application/x-protobuf')
            self.laluan(None)
        except Exception as e: print('RALAT', repr(e), flush=True); self.hantar(500, b'{}', 'application/json')

    def do_POST(self):
        d = self.rfile.read(int(self.headers['Content-Length']))
        if self.headers.get('Content-Encoding') == 'gzip': d = gzip.decompress(d)
        try: self.laluan([(q['latitude'], q['longitude']) for q in json.loads(d)['supportingPoints']])
        except Exception as e: print('RALAT', repr(e), flush=True); self.hantar(500, b'{}', 'application/json')

    def laluan(self, rujukan):
        a, b, c, d = map(float, re.search(r'calculateRoute/([-\d.]+),([-\d.]+):([-\d.]+),([-\d.]+)/', self.path).groups())
        semua = [dari_osrm(r) for r in osrm((a, b), (c, d))]
        if rujukan is None:
            jem = [[(.35, .5, 240, 2, 'JAM'), (.62, .7, 40, 1, 'JAM')], [(.3, .6, 660, 3, 'JAM')], [(.5, .55, 0, 4, 'ROAD_CLOSURE')]]
            r = [rute(*s, j) for s, j in zip(semua, jem)]
        else:
            # rujukan kini jem teruk; jalan lain = OSRM yang paling banyak berbeza
            beza = lambda s: sum(min(jarak(q, x) for x in rujukan) > 40 for q in s[0][::8])
            s = max(semua, key=beza)
            r = [rute(rujukan, [], semua[0][2], [(.3, .55, 900, 3, 'JAM')]), rute(*s, [], deviationDistance=900, planningReason='Better_Proposal')]
        self.hantar(200, json.dumps({'formatVersion': '0.0.12', 'routes': r}).encode(), 'application/json')


ThreadingHTTPServer(('0.0.0.0', int(sys.argv[1]) if len(sys.argv) > 1 else 8099), H).serve_forever()
