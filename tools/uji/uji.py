import subprocess, time, os
os.makedirs('gambar', exist_ok=True); P = 'com.emy.jazz'; log = []
def sh(*a):
    r = subprocess.run(['adb', *a], capture_output=True); return r.stdout + (r.stderr if a[0] == 'install' else b'')
def snap(n): open(f'gambar/{n}.png', 'wb').write(sh('exec-out', 'screencap', '-p'))
def catat(n, d): log.append(f'{n}: {d.decode(errors="replace").strip()}')
def tap(x, y, t=.6): sh('shell', 'input', 'tap', str(x), str(y)); time.sleep(t)
def buka(t): sh('shell', 'am', 'force-stop', P); sh('shell', 'am', 'start', '-n', f'{P}/com.aku.launcher.MainActivity'); time.sleep(t)
sh('root'); time.sleep(3); sh('wait-for-device')
sh('shell', 'settings', 'put', 'system', 'accelerometer_rotation', '0'); sh('shell', 'wm', 'size', '720x1280'); sh('shell', 'wm', 'density', '160')
catat('3.6', sh('install', '-r', '-g', 'lama.apk')); catat('update', sh('install', '-r', '-g', 'app/build/outputs/apk/debug/app-debug.apk'))
for n, jam in (('1auto_siang', '122612002026.00'), ('2auto_malam', '122621002026.00')):
    sh('shell', 'settings', 'put', 'global', 'auto_time', '0'); sh('shell', 'date', jam); catat(n, sh('shell', 'date')); buka(20); snap(n)
for n, x, y in (('3fajar', 556, 227), ('4senja', 920, 227)):
    tap(1008, 679, 3); tap(1150, 488, 4); tap(x, y, 4)
    if n == '3fajar': snap('5rupa')
    tap(1215, 679, 6); snap(n)
sh('emu', 'geo', 'fix', '101.6118', '3.1556', '40', '10', '0'); time.sleep(2)
tap(170, 679, 12); tap(250, 85, 2)
for x, y in ((1027, 477), (1088, 477), (786, 532), (786, 532)): tap(x, y)
time.sleep(7); tap(300, 187, 9); tap(1100, 215, 1); tap(1100, 245, 4)
for i in range(16): sh('emu', 'geo', 'fix', f'{101.6118+i*.0002:.5f}', '3.1556', '40', '10', '43'); time.sleep(1.6)
snap('6nav'); time.sleep(4)
catat('log', sh('logcat', '-d', '-s', 'AndroidRuntime:E', 'Suara:*', 'Adegan3D:*', 'Peta:*'))
open('gambar/log.txt', 'w').write('\n'.join(log))
