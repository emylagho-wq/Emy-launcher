"""Kamera gambar rujukan (hasil selaras.py): piksel <-> sinar 3D. Gambar r dalam koordinat yang sudah dicerminkan."""
import json, os
import numpy as np
from selaras import SAIZ, unjur
C = json.load(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'kamera.json')))
def paksi(k):
    y, p = C[k][:2]; cy, sy, cp, sp = np.cos(y), np.sin(y), np.cos(p), np.sin(p)
    f = np.array([-sy * cp, -sp, -cy * cp]); r = np.array([cy, 0, -sy]); return r, np.cross(r, f), f
asal = lambda k: np.array(C[k][2:5]) - paksi(k)[2] * C[k][5]
def arah(k, u, v):
    r, up, f = paksi(k); F = np.exp(C[k][6]); d = f + r * (u - C[k][7]) / F - up * (v - C[k][8]) / F; return d / np.linalg.norm(d)
def satah(k, u, v, paksi_, nilai):
    """Titik sinar pada satah x/y/z = nilai. u bagi r ialah piksel imej asal (tak dicermin)."""
    if k == 'r': u = 1025 - u
    o, d = asal(k), arah(k, u, v); i = 'xyz'.index(paksi_); return o + d * (nilai - o[i]) / d[i]
def piksel(k, P): return unjur(C[k], P)
