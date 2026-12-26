import subprocess, time, os
os.makedirs('gambar', exist_ok=True); P = 'com.aku.launcher'
def sh(*a): return subprocess.run(['adb', *a], capture_output=True).stdout
def snap(n): open(f'gambar/{n}.png', 'wb').write(sh('exec-out', 'screencap', '-p'))
def tap(x, y, t=.6): sh('shell', 'input', 'tap', str(x), str(y)); time.sleep(t)
sh('shell', 'settings', 'put', 'system', 'accelerometer_rotation', '0'); sh('shell', 'wm', 'size', '720x1280'); sh('shell', 'wm', 'density', '160')
sh('install', '-r', '-g', 'app/build/outputs/apk/debug/app-debug.apk')
sh('shell', 'am', 'start', '-n', f'{P}/.MainActivity'); time.sleep(22)
# wallpaper: tiap suasana, kemudian gambar sendiri di belakang kereta
tap(1008, 679, 5); tap(1150, 488, 6); snap('7rupa')
for n, x, y in (('8fajar', 556, 227), ('9siang', 735, 227), ('10malam', 556, 292)):
    tap(1008, 679, 3); tap(1150, 488, 3); tap(x, y, 3)
    if n == '9siang': snap('7siang')
    tap(1215, 679, 6); snap(n)
import zlib, struct
W, H = 1600, 900
def ch(t, d): return struct.pack('>I', len(d)) + t + d + struct.pack('>I', zlib.crc32(t + d))
raw = b''.join(b'\0' + b''.join(bytes((40 + 190 * y // H, 90 + 90 * y // H, 170 - 90 * y // H)) if (x // 100 + y // 100) % 2 else bytes((60, 110, 150)) for x in range(W)) for y in range(H))
open('/tmp/d.png', 'wb').write(b'\x89PNG\r\n\x1a\n' + ch(b'IHDR', struct.pack('>IIBBBBB', W, H, 8, 2, 0, 0, 0)) + ch(b'IDAT', zlib.compress(raw)) + ch(b'IEND', b''))
sh('push', '/tmp/d.png', '/data/local/tmp/d.png'); sh('shell', 'am', 'force-stop', P)
sh('shell', f"run-as {P} cp /data/local/tmp/d.png files/dinding.jpg")
sh('shell', f"run-as {P} sed -i 's#</map>#<string name=\"dinding\">ya</string></map>#' shared_prefs/jazz.xml")
sh('shell', 'am', 'start', '-n', f'{P}/.MainActivity'); time.sleep(12); snap('11gambar')
open('gambar/log.txt', 'wb').write(sh('logcat', '-d', '-v', 'time', '-s', 'AndroidRuntime:E', 'Suara:*', 'Peta:*', 'MediaPlayer:*', 'Lokasi:*', 'Adegan3D:*'))
