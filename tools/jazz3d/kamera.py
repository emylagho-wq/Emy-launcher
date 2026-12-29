"""Kamera gambar rujukan (hasil penyelarasan titik sepadan pada tiga gambar). a: render kelabu 2500x1406, b: 600x600, c: Jazz Mugen 547x365."""
import numpy as np
C = dict(a=[0.64827, 0.13838, -0.15754, -0.08723, 0.73096, 12.69825, 8.91517],
         b=[0.68104, 0.11672, 0.00689, -0.41239, 0.49331, 5.5869, 6.73352],
         c=[0.51205, 0.04456, -0.00584, -0.28409, 0.68885, 8.74938, 7.09102],
         e=[2.49179, 0.10359, 0.00586, -0.38004, 0.57092, 5.87001, 7.32734])   # yaw, pitch, roll, sasaran x, y, jarak, ln(fokus px)
SAIZ = dict(a=(2500, 1406), b=(600, 600), c=(547, 365), e=(1000, 1000))   # e: gambar belakang, dicerminkan kiri-kanan
def paksi(k):
    y, p, r = C[k][:3]; cy, sy, cp, sp, cr, sr = np.cos(y), np.sin(y), np.cos(p), np.sin(p), np.cos(r), np.sin(r)
    f = np.array([-sy * cp, -sp, -cy * cp]); rt = np.cross(f, [0, 1, 0]); rt /= np.linalg.norm(rt); up = np.cross(rt, f)
    return cr * rt + sr * up, cr * up - sr * rt, f
asal = lambda k: np.array([C[k][3], C[k][4], 0]) - C[k][5] * paksi(k)[2]
def arah(k, u, v):
    rt, up, f = paksi(k); w, h = SAIZ[k]; F = np.exp(C[k][6]); d = f + rt * (u - w / 2) / F - up * (v - h / 2) / F; return d / np.linalg.norm(d)
