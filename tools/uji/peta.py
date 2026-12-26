# Ujian ringkas: adakah label dan penanda keluar pada peta?
import subprocess, sys, time, os
os.makedirs('gambar/peta', exist_ok=True)
n = sys.argv[1]; P = 'com.aku.launcher'
def sh(*a): return subprocess.run(['adb', *a], capture_output=True).stdout
def gps(): sh('emu', 'geo', 'fix', '101.61180', '3.15560', '40', '10', '0')
for a in (('system', 'accelerometer_rotation', '0'), ('secure', 'location_mode', '3')): sh('shell', 'settings', 'put', *a)
if n != 'animasi': sh('shell', 'settings', 'put', 'global', 'window_animation_scale', '0')
sh('shell', 'wm', 'size', '720x1280'); sh('shell', 'wm', 'density', '160')
print(sh('install', '-r', '-g', 'app/build/outputs/apk/debug/app-debug.apk'))
gps(); sh('shell', 'am', 'start', '-n', f'{P}/.MainActivity'); time.sleep(12); gps(); time.sleep(4)
sh('shell', 'input', 'tap', '169', '679')
for i in range(12): gps(); time.sleep(3)
open(f'gambar/peta/{n}.png', 'wb').write(sh('exec-out', 'screencap', '-p'))
pid = sh('shell', 'pidof', P).decode().strip()
open(f'gambar/peta/{n}.txt', 'wb').write(sh('logcat', '-d', '--pid', pid)[-200000:])
