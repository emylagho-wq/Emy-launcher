"""Pintu dan but yang boleh dibuka: garis potong, muka dalam, dan kabin. Paksi: x sisi, y atas, z depan. Separuh kiri kereta (x > 0)."""
import numpy as np
from bentuk import G, had, xbut
from badan import PELAN  # noqa: F401
from potong import sdf
from alat import sapu, kotak

_a, _b, _c, _t = (np.array(G[n], float) for n in ('pintuA', 'pintuB', 'pintuC', 'tingkap'))
_t = _t[[i for i in range(len(_t)) if i != 10]]                       # titik jejak yang berpatah balik
B_ATAS = [(-.405, .955), (-.478, 1.316)]                              # tiang B: antara dua cermin
atas = lambda z0, z1: [tuple(p) for p in _t if z0 < p[0] < z1 and p[1] > .97]
DPN = [tuple(p) for p in _a[:-1]] + [(.758, .305), (.31, .297), (-.226, .299)] + [tuple(p) for p in _b[::-1][1:]] + B_ATAS + atas(-.47, .70)[::-1]
BLK = [tuple(p) for p in _b[:-1]] + [(-.226, .299), (-.31, .302), (-.941, .332)] + [tuple(p) for p in _c[::-1][1:] if p[1] < .95] + [(-1.4349, .9639)] + [tuple(p) for p in _t[::-1] if p[0] < -.49 and p[1] > .97] + B_ATAS[::-1]
sisi_ = lambda P: P[:, [2, 1]]
# topeng jauh dari garis supaya kontur tak menyentuh sisi lain kereta
_m = lambda P: (P[:, 0] > .40) & (P[:, 2] < .95) & (P[:, 2] > -1.75)
pintu_dpn, pintu_blk = (lambda P: np.where(_m(P), sdf(sisi_(P), np.array(DPN)), .9)), (lambda P: np.where(_m(P), sdf(sisi_(P), np.array(BLK)), .9))
_s = np.array(G['but_sisi'])[::-1]
z_dpn = lambda x: np.interp(x, [0, .21, .40, .5376], [-1.914, -1.901, -1.859, -1.7968])
def but(P):
    x, y, z = P.T; xs = np.where(y > .945, np.interp(z, _s[:, 1], _s[:, 0]), xbut(np.minimum(y, .945)))
    return np.where((z < -1.70) & (y > .50) & (y < 1.12), np.maximum(np.maximum(x - xs, .601 - y), np.where(y > .90, z - z_dpn(x), -1)), .9)
BAHAGIAN = [pintu_dpn, pintu_blk, but]
def kumpul(C):
    """Bahagian setiap titik: 0 badan, 1 pintu depan, 2 pintu belakang, 3 but."""
    o = np.zeros(len(C), int)
    for i, f in enumerate(BAHAGIAN): o[f(C) < 0] = i + 1
    return o

def tepi_pintu(kum, pts, sisi, dalam, mat, luar=-.005):
    """Jalur tebal pintu (atau bingkai badan) sepanjang garis potong."""
    L = np.array(pts + pts[:1], float); d = np.r_[0, np.cumsum(np.hypot(*np.diff(L, axis=0).T))]; n = int(d[-1] / .03)
    def t(u): z, y = np.interp(u * d[-1], d, L[:, 0]), np.interp(u * d[-1], d, L[:, 1]); p = sisi(z, y, luar); return [p, p - np.array([dalam, 0, 0])]
    sapu(kum, mat, n, t, 50, tutup=False, gelung=False)

def kabin(k, sisi):
    sek = lambda x0, x1, f, mat, n=6: sapu(k, mat, n, lambda t: f(x0 + (x1 - x0) * t), 50)
    kotak(k, 'karpet', (.37, .285, -.15), (.76, .03, 2.0), 0); kotak(k, 'karpet', (.0, .40, .0), (.20, .22, 1.7), .02)         # lantai, terowong
    kotak(k, 'dalam', (.36, .86, .66), (.74, .20, .26), .03, seg=3); kotak(k, 'dalam', (.0, .62, .50), (.22, .34, .20), .02)     # papan pemuka, konsol
    # kerusi depan: tempat duduk, sandaran dengan sayap sisi, kepala
    bulat = lambda u: 1 - .25 * abs(2 * u - 1) ** 4
    sek(.13, .63, lambda x: (lambda u: [(x, .36, .30), (x, .50 + .045 * abs(2 * u - 1) ** 2, .33 * bulat(u)), (x, .47 + .05 * abs(2 * u - 1) ** 2, -.20), (x, .36, -.24)])((x - .13) / .5), 'kerusi', 12)
    sek(.13, .63, lambda x: (lambda u, w: [(x, .44, -.17 + w), (x, .80, -.27 + w), (x, 1.05 - .08 * abs(2 * u - 1) ** 4, -.37 + w * .4), (x, 1.04 - .08 * abs(2 * u - 1) ** 4, -.45), (x, .76, -.40), (x, .42, -.28)])((x - .13) / .5, .05 * abs(2 * (x - .13) / .5 - 1) ** 2), 'kerusi', 12)
    kotak(k, 'kerusi', (.38, 1.13, -.425), (.24, .16, .09), .035, seg=3)
    # kerusi belakang
    sek(0, .66, lambda x: [(x, .36, -.72), (x, .545, -.72), (x, .50, -1.16), (x, .36, -1.18)], 'kerusi', 4)
    sek(0, .64, lambda x: [(x, .46, -1.12), (x, 1.00, -1.32), (x, .99, -1.40), (x, .44, -1.24)], 'kerusi', 4)
    kotak(k, 'karpet', (.25, .955, -1.60), (.50, .02, .36), 0)
    # tiang B, dan bingkai pintu pada badan
    q = np.array([(-.245, .30), (-.262, .60), (-.36, .91), (-.44, 1.10), (-.482, 1.29)])
    def tiang(t): y = .30 + .99 * t; z = np.interp(y, q[:, 1], q[:, 0]); p = sisi(z, y, -.030); return [p + np.array([a, 0, b]) for a, b in ((0, .055), (0, -.055), (-.05, -.05), (-.05, .05))]
    sapu(k, 'dalam', 16, tiang, 40)
    for pts in (DPN, BLK): tepi_pintu(k, pts, sisi, .085, 'dalam', -.006)
    # ruang but: dinding, lantai, bibir
    kotak(k, 'karpet', (.255, .600, -1.86), (.51, .012, .64), 0); kotak(k, 'karpet', (.505, .750, -1.80), (.012, .30, .50), 0); kotak(k, 'karpet', (.25, .755, -1.55), (.50, .31, .012), 0)
