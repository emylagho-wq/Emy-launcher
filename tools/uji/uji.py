import subprocess, time, os
os.makedirs('gambar', exist_ok=True); P = 'com.emy.jazz'; log = []
def sh(*a):
    r = subprocess.run(['adb', *a], capture_output=True); return r.stdout + (r.stderr if a[0] == 'install' else b'')
def snap(n): open(f'gambar/{n}.png', 'wb').write(sh('exec-out', 'screencap', '-p'))
def catat(n, d): log.append(f'{n}: {d.decode(errors="replace").strip()}')
def ver(): return sh('shell', f'dumpsys package {P} | grep versionCode')
sh('shell', 'settings', 'put', 'system', 'accelerometer_rotation', '0'); sh('shell', 'wm', 'size', '720x1280'); sh('shell', 'wm', 'density', '160')
catat('lama', sh('install', '-r', '-g', 'lama.apk'))
catat('baru', sh('install', '-r', '-g', 'satu.apk')); catat('versi', ver())
sh('shell', 'am', 'start', '-n', f'{P}/com.aku.launcher.MainActivity'); time.sleep(20)
sh('shell', 'input', 'tap', '1008', '679'); time.sleep(4); sh('shell', 'input', 'tap', '1150', '488'); time.sleep(4); sh('shell', 'input', 'tap', '556', '292'); time.sleep(3); snap('1sebelum')
catat('update', sh('install', '-r', 'app/build/outputs/apk/debug/app-debug.apk')); catat('versi', ver())
sh('shell', 'am', 'start', '-n', f'{P}/com.aku.launcher.MainActivity'); time.sleep(18); snap('2selepas')
sh('shell', 'input', 'tap', '170', '679'); time.sleep(10); snap('3peta')
catat('tetapan', sh('shell', f'run-as {P} cat shared_prefs/jazz.xml')); catat('pakej', sh('shell', 'pm list packages | grep -E "aku|emy"'))
catat('ralat', sh('logcat', '-d', '-s', 'AndroidRuntime:E'))
open('gambar/log.txt', 'w').write('\n'.join(log))
