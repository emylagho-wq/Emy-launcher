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
sh('shell', 'settings', 'put', 'system', 'accelerometer_rotation', '0'); sh('shell', 'wm', 'size', '720x1280'); sh('shell', 'wm', 'density', '160')
sh('shell', 'settings', 'put', 'global', 'auto_time', '0'); sh('shell', 'date', '122712002026.00')
catat('4.0', sh('install', '-r', '-g', 'lama.apk')); buka(16); snap('0lama'); catat('update', sh('install', '-r', '-g', 'app/build/outputs/apk/debug/app-debug.apk'))

f = f'/data/data/{P}/shared_prefs/jazz.xml'; L = [1.8240, 103.3060]
def jalan(n, m=13):
    for _ in range(n): L[0] += m / 111320; geo(L[0], L[1], m); time.sleep(1)
def fps(n): catat(n, sh('shell', f"grep k3d2 {f}"))
geo(*L); buka(20); snap('1henti'); fps('lepas ukur'); jalan(8); snap('2laju'); jalan(1, 2); snap('3brek'); jalan(3, 13); fps('laju')
tap(1008, 679, 4); snap('4kawalan'); sh('shell', 'input', 'swipe', '150', '350', '330', '350', '300'); snap('5seret'); tap(1122, 223, 4); snap('6driving'); tap(1122, 283, 4); snap('7lampu')
sh('shell', 'am', 'force-stop', P); x = sh('shell', 'cat', f).decode()
x = re.sub(r'<int name="k3d2"[^>]*>', '<int name="k3d2" value="4" />', x); open('/tmp/j.xml', 'w').write(x); sh('push', '/tmp/j.xml', '/data/local/tmp/j.xml'); sh('shell', f'cat /data/local/tmp/j.xml > {f}')
geo(*L); buka(12); jalan(6); snap('8terendah'); fps('terendah')
sh('shell', 'am', 'force-stop', P); sh('shell', 'wm', 'size', '1080x1920'); sh('shell', 'wm', 'density', '240'); sh('shell', f'sed -i /k3d2/d {f}'); geo(*L); buka(22); jalan(5); snap('9hd'); fps('hd')
catat('ingatan', b'\n'.join(sh('shell', 'dumpsys', 'meminfo', P).splitlines()[:45]))
catat('log', sh('logcat', '-d', '-s', 'AndroidRuntime:E', 'Adegan3D:*', 'libEGL:E'))
open('gambar/log.txt', 'w').write('\n'.join(log))
