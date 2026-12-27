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
catat('3.7', sh('install', '-r', '-g', 'lama.apk')); buka(8); catat('update', sh('install', '-r', '-g', 'app/build/outputs/apk/debug/app-debug.apk'))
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
geo(*SR); buka(22); pandu(0, 14, 0); snap('1pandu')
tap(1008, 679, 3); tap(1150, 616, 4); snap('2system')
geo(*SR); time.sleep(1); tap(170, 679, 14); geo(*SR); time.sleep(2)
tap(250, 85, 2)
for x, y in ((1005, 475), (682, 420), (727, 475), (603, 475), (1051, 420)): tap(x, y)
time.sleep(5); snap('3kedai'); tap(490, 85, 2); time.sleep(20)
tap(250, 85, 2); tap(310, 137, 5); snap('4food'); tap(490, 85, 2)
pandu(0, 14, 9); snap('5lekat_a'); pandu(14, 26, 9); snap('6lekat_b')
la, lo, _ = ikut(26 * 13); geo(la, lo, 13)
sh('shell', 'am', 'start', '-a', 'android.intent.action.VIEW', '-d', f'geo:{g[-1][1]},{g[-1][0]}', '-n', f'{P}/com.aku.launcher.MainActivity'); time.sleep(12); snap('7pratonton')
tap(1100, 215, 1); tap(1100, 245, 2)
pandu(27, 40, 5); snap('8nav_a'); pandu(40, 50, 5); snap('9nav_b')
prefs('akhir')
catat('ingatan', b'\n'.join(sh('shell', 'dumpsys', 'meminfo', P).splitlines()[:45]))
catat('log', sh('logcat', '-d', '-s', 'AndroidRuntime:E', 'Suara:*', 'Adegan3D:*', 'Peta:*', 'libEGL:E'))
open('gambar/log.txt', 'w').write('\n'.join(log))
