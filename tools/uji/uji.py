import re, subprocess, time, os, json, math, random, urllib.request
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
sh('shell', 'settings', 'put', 'system', 'accelerometer_rotation', '0'); sh('shell', 'wm', 'size', '800x1280'); sh('shell', 'wm', 'density', '160')
sh('shell', 'settings', 'put', 'global', 'auto_time', '0'); sh('shell', 'date', '122712002026.00')
catat('4.1', sh('install', '-r', '-g', 'lama.apk')); buka(8); catat('update', sh('install', '-r', '-g', 'app/build/outputs/apk/debug/app-debug.apk'))

f = f'/data/data/{P}/shared_prefs/jazz.xml'; L = [1.8240, 103.3060]
def jalan(n, m):
    for _ in range(n): L[0] += m / 111320; geo(L[0], L[1], m); time.sleep(1)
geo(*L); buka(28); snap('1henti')
for n, m in (('2v10', 2.8), ('3v30', 8.4), ('4v50', 14), ('5v90', 25)): jalan(7, m); snap(n + 'a'); geo(L[0], L[1], m); snap(n + 'b')
geo(*L); time.sleep(4); tap(1008, 759, 6); tap(1122, 223, 14); snap('6driving')
catat('log', sh('logcat', '-d', '-s', 'AndroidRuntime:E', 'Adegan3D:*'))
open('gambar/log.txt', 'w').write('\n'.join(log))
