import subprocess, time, os, json, math, random, urllib.request
os.makedirs('gambar', exist_ok=True); P = 'com.emy.jazz'; log = []; random.seed(3)
def sh(*a):
    r = subprocess.run(['adb', *a], capture_output=True); return r.stdout + (r.stderr if a[0] == 'install' else b'')
def snap(n): open(f'gambar/{n}.png', 'wb').write(sh('exec-out', 'screencap', '-p'))
def catat(n, d): log.append(f'{n}: ' + (d.decode(errors='replace') if isinstance(d, bytes) else str(d)).strip())
def tap(x, y, t=.6): sh('shell', 'input', 'tap', str(x), str(y)); time.sleep(t)
def buka(t): sh('shell', 'am', 'force-stop', P); sh('shell', 'am', 'start', '-n', f'{P}/com.aku.launcher.MainActivity'); time.sleep(t)
def geo(la, lo, v=0): sh('emu', 'geo', 'fix', f'{lo:.6f}', f'{la:.6f}', '40', '10', str(int(v * 1.94)))
def prefs(n): catat(n, sh('shell', f'cat /data/data/{P}/shared_prefs/jazz.xml'))
sh('root'); time.sleep(3); sh('wait-for-device')
sh('shell', 'settings', 'put', 'system', 'accelerometer_rotation', '0'); sh('shell', 'wm', 'size', '720x1280'); sh('shell', 'wm', 'density', '160')
sh('shell', 'settings', 'put', 'global', 'auto_time', '0'); sh('shell', 'date', '122712002026.00')
catat('3.8', sh('install', '-r', '-g', 'lama.apk')); buka(8); catat('update', sh('install', '-r', '-g', 'app/build/outputs/apk/debug/app-debug.apk'))
SR = (1.8286, 103.3096)
r = json.load(urllib.request.urlopen(urllib.request.Request('https://router.project-osrm.org/route/v1/driving/103.3060,1.8240;103.3230,1.8420?overview=full&geometries=geojson', headers={'User-Agent': 'uji'}), timeout=30))
g = r['routes'][0]['geometry']['coordinates']; catat('jalan', (len(g), r['routes'][0]['distance']))
# titik setiap 13 m (47 km/j), dengan ralat GPS sisi 9 m
def ikut(m):
    s = 0
    for (x1, y1), (x2, y2) in zip(g, g[1:]):
        k = math.cos(math.radians(y1)); d = math.hypot((x2 - x1) * k, y2 - y1) * 111320
        if s + d >= m and d > 0:
            t = (m - s) / d; return y1 + (y2 - y1) * t, x1 + (x2 - x1) * t, (-(x2 - x1) * k / d * 111320, (y2 - y1) / d * 111320)
        s += d
    return g[-1][1], g[-1][0], (0, 0)
def pandu(a, b, ralat):
    for i in range(a, b):
        la, lo, _ = ikut(i * 13); geo(la + random.uniform(-ralat, ralat) / 111320, lo + random.uniform(-ralat, ralat) / 111320, 13); time.sleep(1)
K = {'z': (680, 531), 'u': (910, 420), 's': (660, 475), 'k': (1005, 475)}
geo(*SR); buka(12); prefs('awal'); sh('shell', 'am', 'force-stop', P)
f = f'/data/data/{P}/shared_prefs/jazz.xml'; x = sh('shell', 'cat', f).decode()
x = x.replace('</map>', '<string name="wa_nombor">600000000000</string><string name="wa_kunci">000000</string><boolean name="parkir_wa" value="true" /></map>')
open('/tmp/j.xml', 'w').write(x); sh('push', '/tmp/j.xml', '/data/local/tmp/j.xml'); sh('shell', f'cat /data/local/tmp/j.xml > {f}')
buka(10); pandu(0, 14, 3); la, lo, _ = ikut(13 * 13)
for _ in range(4): geo(la, lo); time.sleep(1)
sh('shell', 'input', 'keyevent', '223'); time.sleep(35); prefs('selepas kunci mati'); catat('parkir sebenar', (la, lo))
sh('shell', 'input', 'keyevent', '224'); sh('shell', 'wm', 'dismiss-keyguard'); time.sleep(4); geo(la, lo); snap('1bangun')
tap(1008, 679, 3); tap(1122, 223, 3); snap('2driving'); sh('shell', 'input', 'swipe', '640', '560', '640', '60', '400'); time.sleep(2); snap('3parkir'); sh('shell', 'input', 'swipe', '640', '560', '640', '60', '400'); time.sleep(2); snap('4parkir_b')
tap(170, 679, 14); geo(*SR); time.sleep(3); snap('5peta')
tap(250, 85, 2); snap('6senarai')
for c in 'zus': tap(*K[c])
time.sleep(6); snap('7zus'); tap(490, 85, 2); tap(250, 85, 2)
for c in 'kk': tap(*K[c])
time.sleep(6); snap('8kk'); tap(250, 190, 8); snap('9pratonton')
prefs('akhir')
catat('servis', b'\n'.join(sh('shell', 'dumpsys', 'activity', 'services', P).splitlines()[:25]))
catat('log', sh('logcat', '-d', '-s', 'AndroidRuntime:E', 'Peta:*'))
open('gambar/log.txt', 'w').write('\n'.join(log))
