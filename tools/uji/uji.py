import subprocess, time, os
os.makedirs('gambar', exist_ok=True); P = 'com.aku.launcher'
def sh(*a): return subprocess.run(['adb', *a], capture_output=True).stdout
def snap(n): open(f'gambar/{n}.png', 'wb').write(sh('exec-out', 'screencap', '-p'))
sh('shell', 'settings', 'put', 'system', 'accelerometer_rotation', '0'); sh('shell', 'wm', 'size', '720x1280'); sh('shell', 'wm', 'density', '160')
sh('install', '-r', '-g', 'app/build/outputs/apk/debug/app-debug.apk')
sh('shell', 'am', 'start', '-n', f'{P}/.MainActivity'); time.sleep(25); snap('home')
for n, x, y in (('control', 1008, 679), ('vehicle', 1150, 159)): sh('shell', 'input', 'tap', str(x), str(y)); time.sleep(8); snap(n)
sh('shell', 'input', 'swipe', '1150', '600', '1150', '100', '300'); time.sleep(1); sh('shell', 'input', 'tap', '1150', '600'); time.sleep(8); snap('trip')
sh('shell', 'input', 'tap', '1215', '679'); time.sleep(5)
for i in range(14): sh('emu', 'geo', 'fix', f'{101.6118+i*.0002:.5f}', '3.1556', '40', '10', '43'); time.sleep(.8)
snap('gerak')
open('gambar/log.txt', 'wb').write(sh('logcat', '-d', '-s', 'AndroidRuntime:E', 'Adegan3D:*'))
