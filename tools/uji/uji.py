import subprocess, time, os
os.makedirs('gambar', exist_ok=True); P = 'com.aku.launcher'
def sh(*a): return subprocess.run(['adb', *a], capture_output=True).stdout
def snap(n): open(f'gambar/{n}.png', 'wb').write(sh('exec-out', 'screencap', '-p'))
def tap(x, y, t=.6): sh('shell', 'input', 'tap', str(x), str(y)); time.sleep(t)
sh('shell', 'settings', 'put', 'system', 'accelerometer_rotation', '0'); sh('shell', 'wm', 'size', '720x1280'); sh('shell', 'wm', 'density', '160')
sh('install', '-r', '-g', 'app/build/outputs/apk/debug/app-debug.apk')
sh('shell', 'am', 'start', '-n', f'{P}/.MainActivity'); time.sleep(22)
sh('emu', 'geo', 'fix', '101.6118', '3.1556', '40', '10', '0'); time.sleep(2)
tap(170, 679, 12); tap(250, 85, 2); snap('1papan')
for x, y in ((1027, 477), (1088, 477), (786, 532), (786, 532)): tap(x, y)
time.sleep(6); snap('2taip')
sh('shell', 'input', 'swipe', '300', '560', '300', '250', '400'); time.sleep(1.5); snap('3skrol')
tap(589, 532, 2); snap('4sorok')
sh('shell', 'input', 'swipe', '300', '250', '300', '600', '300'); time.sleep(1); tap(300, 187, 9); snap('5pilih')
tap(1100, 215, 1); tap(1100, 245, 4)
for i in range(25): sh('emu', 'geo', 'fix', f'{101.6118+i*.0002:.5f}', '3.1556', '40', '10', '43'); time.sleep(1.6)
time.sleep(6); snap('6nav')
open('gambar/log.txt', 'wb').write(sh('logcat', '-d', '-v', 'time', '-s', 'AndroidRuntime:E', 'Suara:*', 'Peta:*', 'MediaPlayer:*', 'Lokasi:*'))
