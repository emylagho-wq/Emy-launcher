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
catat('3.9', sh('install', '-r', '-g', 'lama.apk')); buka(8); catat('update', sh('install', '-r', '-g', 'app/build/outputs/apk/debug/app-debug.apk'))
import re, cv2, urllib.parse
f = f'/data/data/{P}/shared_prefs/jazz.xml'
geo(1.8286, 103.3096); buka(12)
x = sh('shell', 'cat', f).decode().replace('</map>', '<string name="wa_nombor">600000000000</string><string name="wa_kunci">000000</string><boolean name="parkir_wa" value="true" /></map>')
sh('shell', 'am', 'force-stop', P); open('/tmp/j.xml', 'w').write(x); sh('push', '/tmp/j.xml', '/data/local/tmp/j.xml'); sh('shell', f'cat /data/local/tmp/j.xml > {f}')
buka(12); prefs('kemas CallMeBot')
tap(1008, 679, 3); tap(1122, 223, 3)
for _ in range(2): sh('shell', 'input', 'swipe', '640', '560', '640', '60', '400'); time.sleep(2)
snap('1menu')
sh('shell', 'uiautomator', 'dump', '/data/local/tmp/u.xml'); d = sh('shell', 'cat', '/data/local/tmp/u.xml').decode(errors='replace')
m = re.search(r'text="Connect Telegram"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', d); catat('butang', m and m.groups())
y = (int(m[2]) + int(m[4])) // 2 if m else 520
tap(620, y, 4); snap('2qr')
url = cv2.QRCodeDetector().detectAndDecode(cv2.resize(cv2.imread('gambar/2qr.png'), None, fx=2, fy=2))[0]; catat('qr', url)
if url:
    q = urllib.parse.urlparse(url); sh('forward', 'tcp:9911', f'tcp:{q.port}'); L = f'http://127.0.0.1:9911{q.path}'
    h = urllib.request.urlopen(L, timeout=20).read().decode(); open('gambar/laman.html', 'w').write(h)
    b = urllib.parse.urlencode({'t': 'Use this token:\n1234567890:AAabcdefghijklmnopqrstuvwxyz_-12345'}).encode()
    catat('token palsu', re.findall('<p class=r>.*?</p>', urllib.request.urlopen(L, b, timeout=40).read().decode()))
    sh('shell', 'input', 'keyevent', '4'); time.sleep(1); snap('3selepas_back')
    try: catat('salah', urllib.request.urlopen('http://127.0.0.1:9911/', timeout=10).status)
    except Exception as e: catat('salah', e)
prefs('akhir')
catat('log', sh('logcat', '-d', '-s', 'AndroidRuntime:E'))
open('gambar/log.txt', 'w').write('\n'.join(log))
