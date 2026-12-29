"""Selaraskan kamera tiga gambar rujukan M3 F80 dan ukur titik 3D (bundle adjustment).
Paksi: x kiri kereta (kereta simetri), y atas, z depan. Asal: tengah antara gandar, di atas jalan. Meter.
Gambar: f = depan 3/4, r = belakang 3/4 (dicerminkan supaya sisi x>0 kelihatan), h = depan dari atas."""
import json, os, sys
import numpy as np
from scipy.optimize import least_squares
SAIZ = dict(f=(851, 545), r=(1025, 658), h=(516, 516))
RODA_Z, RIM, TAYAR = 1.406, .254, .333
# nama: {gambar: (u, v)}. '-' di hujung gambar = titik pantulan (x<0). '0' di hujung nama = pada garis tengah
T = {
 'tingkap_blk': dict(f=(738, 166), r=(565, 269)), 'pemegang_d': dict(f=(656, 215), r=(780, 235)), 'pemegang_b': dict(f=(729, 188), r=(632, 288)),
 'pintuB_garis': dict(f=(671, 209), r=(763, 240)), 'pintuB_bawah': dict(f=(661, 319), r=(766, 358)), 'pintuC_garis': dict(f=(743, 190), r=(599, 298)),
 'bahagi_bawah': dict(f=(711, 168), r=(633, 240)), 'bahagi_atas': dict(f=(693, 113), r=(592, 157)), 'pintuA_garis': dict(f=(556, 248), r=(879, 203)),
 'pintuA_bawah': dict(f=(550, 355), r=(870, 295)), 'skirt_blk': dict(f=(717, 321), r=(653, 459)), 'corong_atas': dict(f=(521, 262), r=(904, 198)),
 'cermin_atas': {'f': (573, 104), 'h': (356, 40), 'h-': (143, 40)}, 'cermin_bawah': {'f': (537, 182), 'h': (397, 126), 'h-': (97, 125)},
 'bonet_hujung': {'f': (327, 279), 'h': (437, 291), 'h-': (39, 282)}, 'lampu_hujung': {'f': (416, 275), 'h': (478, 262), 'h-': (2, 272)},
 'emblem0': dict(f=(173, 266), h=(232, 311)), 'bibir': {'f': (235, 408), 'h': (354, 455), 'h-': (112, 446)}, 'dagu': {'f': (290, 424), 'h': (386, 456), 'h-': (82, 445)},
 'kubah0': dict(f=(290, 197), h=(246, 178)), 'sisi_cermin': {'f': (643, 184), 'r': (868, 176), 'h': (441, 115), 'h-': (54, 112)}, 'cowl0': dict(f=(400, 178), h=(248, 131)),
 'antena0': dict(r=(428, 98), h=(248, 8)), 'kb_bawah': {'r': (411, 272), 'r-': (184, 210)}, 'kb_atas': {'r': (537, 148), 'r-': (327, 113)},
 'plat_atas': {'r': (223, 363), 'r-': (121, 325)}, 'plat_bawah': {'r': (218, 402), 'r-': (117, 360)}, 'gril_dalam_atas': {'f': (167, 279), 'f-': (153, 270), 'h': (243, 330), 'h-': (222, 328)},
 'gril_luar': {'f': (244, 291), 'h': (364, 331), 'h-': (104, 323)}, 'B_atas': dict(f=(634, 100), r=(697, 110)), 'B_bawah': dict(f=(662, 178), r=(735, 205))}
RIMK = dict(f=[(1, 430.5, 511.5, 298.5, 441), (-1, 736, 777, 237, 338)], r=[(-1, 541, 649, 386, 552), (1, 905, 951, 200, 304)])   # (tanda z, u min, u max, v min, v max)
cermin = lambda k, u: 1025 - u if k == 'r' else u
nama = list(T); KAM = ['f', 'r', 'h']
def unjur(c, P):
    yaw, pit, tx, ty, tz, jar, lf, cx, cy = c; cyw, syw, cp, sp = np.cos(yaw), np.sin(yaw), np.cos(pit), np.sin(pit)
    F = np.array([-syw * cp, -sp, -cyw * cp]); R = np.array([cyw, 0, -syw]); U = np.cross(R, F); o = np.array([tx, ty, tz]) - F * jar
    d = np.asarray(P) - o; w = d @ F; f = np.exp(lf); return np.stack([cx + f * (d @ R) / w, cy - f * (d @ U) / w], -1)
a = np.linspace(0, 2 * np.pi, 73)
def urai(x): return x[:27].reshape(3, 9), x[27:27 + 3 * len(nama)].reshape(-1, 3), x[-2:]
def baki(x):
    C, P, rx = urai(x); r = []
    for k, c in zip(KAM, C):
        for n, p in zip(nama, P):
            for g, uv in T[n].items():
                if g[0] != k: continue
                q = p * [-1, 1, 1] if g.endswith('-') else p; r += list(unjur(c, q) - (cermin(k, uv[0]), uv[1]))
        for s, u0, u1, v0, v1 in RIMK.get(k, []):
            q = unjur(c, np.c_[np.full(73, rx[0 if s > 0 else 1]), TAYAR + RIM * np.cos(a), s * RODA_Z + RIM * np.sin(a)]); w = sorted((cermin(k, u0), cermin(k, u1)))
            r += [q[:, 0].min() - w[0], q[:, 0].max() - w[1], q[:, 1].min() - v0, q[:, 1].max() - v1]
        W, H = SAIZ[k]; r += [(c[7] - W / 2) / 25, (c[8] - H / 2) / 25, (c[6] - np.log(.72 * W)) / .15]
    for n, p in zip(nama, P):
        if n.endswith('0'): r.append(p[0] * 1000)
    i = nama.index; r += [(P[i('plat_atas'), 0] - .26) * 300, (rx[0] - .895) * 200, (rx[1] - .905) * 200]
    return np.array(r)
if __name__ == '__main__':
    A = dict(f=[.65, .16], r=[2.35, .30], h=[0.02, .45]); x0 = []
    for k in KAM: W, H = SAIZ[k]; x0 += A[k] + [0, .6, .3, 7.5, np.log(.72 * W), W / 2, H / 2]
    x0 += list(np.tile([.7, .8, 0.], len(nama))) + [.895, .905]; x0 = np.array(x0, float)
    for n in nama:
        if n.endswith('0'): x0[27 + 3 * nama.index(n)] = 0
    # peringkat 1: kamera f dan r dari roda; peringkat 2: semua
    for los in ('soft_l1', 'soft_l1'): s = least_squares(baki, x0, loss=los, f_scale=3, x_scale='jac', max_nfev=600); x0 = s.x
    C, P, rx = urai(s.x); b = baki(s.x); print('rms px', np.sqrt((b ** 2).mean()), 'maks', np.abs(b).max(), 'rim x', rx)
    for k, c in zip(KAM, C): print(k, np.round(c, 4).tolist())
    for n, p in zip(nama, P):
        e = [np.round(unjur(C[KAM.index(g[0])], p * [-1 if g.endswith('-') else 1, 1, 1]) - (cermin(g[0], uv[0]), uv[1]), 1).tolist() for g, uv in T[n].items()]; print('%-16s' % n, np.round(p, 3).tolist(), e)
    json.dump({k: c.tolist() for k, c in zip(KAM, C)}, open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'kamera.json'), 'w'))
