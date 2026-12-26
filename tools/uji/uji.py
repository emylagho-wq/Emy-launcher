# Uji dalam emulator CI: buka setiap halaman, navigasi laluan sebenar, ambil gambar skrin.
import json, subprocess, time, urllib.request, os
os.makedirs('gambar', exist_ok=True)
def sh(*a, **k): return subprocess.run(['adb', *a], capture_output=True, **k).stdout
def tap(x, y, t=1.5): sh('shell', 'input', 'tap', str(x), str(y)); time.sleep(t)
def snap(n): open(f'gambar/{n}.png', 'wb').write(sh('exec-out', 'screencap', '-p'))
def gps(lat, lon, v=0): sh('emu', 'geo', 'fix', f'{lon:.6f}', f'{lat:.6f}', '40', '10', f'{v:.1f}')
P = 'com.aku.launcher'
A, T = (3.15560, 101.61180), (3.15790, 101.71160)
sh('shell', 'settings', 'put', 'global', 'window_animation_scale', '0')
sh('shell', 'settings', 'put', 'system', 'accelerometer_rotation', '0')
sh('shell', 'wm', 'size', '720x1280'); sh('shell', 'wm', 'density', '160')
print(sh('install', '-r', '-g', 'app/build/outputs/apk/debug/app-debug.apk'))
sh('shell', 'cmd', 'notification', 'allow_listener', f'{P}/{P}.PendengarMedia')
sh('shell', 'settings', 'put', 'secure', 'location_mode', '3')
gps(*A)
sh('shell', 'am', 'start', '-n', f'{P}/.MainActivity'); time.sleep(12)
for _ in range(4): gps(*A); time.sleep(1.5)
time.sleep(5); snap('01-home')
tap(1008, 679, 4); snap('02-control')
for i, n in enumerate(['vehicle', 'driving', 'lighting', 'adas', 'vr', 'appearance', 'prayer']): tap(1150, 60 + 66 * (i + 1) + 33, 3); snap(f'{i+3:02d}-{n}')
sh('shell', 'input', 'swipe', '1150', '600', '1150', '100', '300'); time.sleep(1); tap(1150, 600, 3); snap('10-trip')
tap(1150, 466, 3); tap(700, 95, 5); snap('10b-zon'); tap(640, 330, 10); snap('10c-solat'); sh('shell', 'input', 'keyevent', '4'); time.sleep(1)
tap(1111, 679, 4); snap('11-apps')
tap(169, 679, 1); gps(*A); time.sleep(45); snap('12-maps')
tap(250, 85, 3); snap('13-search')
sh('shell', 'input', 'text', 'pavilion%sbukit%sjalil'); time.sleep(6); snap('14-results')
sh('shell', 'input', 'keyevent', '4'); time.sleep(1)
sh('shell', 'input', 'keyevent', '4'); time.sleep(1); tap(250, 85, 2); sh('shell', 'input', 'keyevent', '4'); time.sleep(1); tap(150, 135, 12); snap('15-petrol')
sh('shell', f'am start -a android.intent.action.VIEW -d "geo:0,0?q={T[0]},{T[1]}(KLCC)" -n {P}/.MainActivity'); time.sleep(16); snap('16-preview')
tap(1099, 203, 12); snap('17-nav')
u = f'https://routing.openstreetmap.de/routed-car/route/v1/driving/{A[1]},{A[0]};{T[1]},{T[0]}?overview=full&geometries=geojson'
c = json.load(urllib.request.urlopen(urllib.request.Request(u, headers={'User-Agent': 'CarLauncher/3.0'})))['routes'][0]['geometry']['coordinates']
# gerak ~14 m setiap saat (50 km/j)
import math
pts = [c[0]]
for a, b in zip(c, c[1:]):
    d = math.hypot((b[0]-a[0])*111000, (b[1]-a[1])*111000); n = max(1, int(d // 14))
    pts += [[a[0]+(b[0]-a[0])*k/n, a[1]+(b[1]-a[1])*k/n] for k in range(1, n+1)]
for i, p in enumerate(pts[:75]):
    gps(p[1], p[0], 27); time.sleep(0.9)
    if i in (25, 50, 74): snap(f'18-drive-{i}')
time.sleep(10); snap('18z'); sh('shell', 'input', 'swipe', '500', '300', '900', '500', '600'); time.sleep(8); snap('19-pan'); tap(640, 595, 10); snap('19b-sambung'); time.sleep(20); snap('19c-lama')
tap(1215, 679, 5); snap('20-home-nav')
tap(169, 679, 3)
# jauh dari laluan: mesti kira semula
for i in range(8): gps(pts[75][1] + 0.0025, pts[75][0] + 0.0025, 20); time.sleep(1.2)
time.sleep(6); snap('21-reroute')
pid = sh('shell', 'pidof', P).decode().strip()
open('gambar/log.txt', 'wb').write(sh('logcat', '-d', '--pid', pid)[-400000:] + sh('logcat', '-d', '-b', 'crash'))
print(open('gambar/log.txt').read()[-6000:])
print(sh('shell', 'dumpsys', 'meminfo', P).decode()[:3000])
