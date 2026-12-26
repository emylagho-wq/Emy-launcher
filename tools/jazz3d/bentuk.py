"""Garis potongan badan. Koordinat: muka/buntut = (panjang lengkok pelan dari tengah, y); sisi = (z, y); atas = (x, z)."""
import numpy as np
from badan import PELAN, belt
from potong import bulatkan as B, sdf

def lengkok(P, belakang=False):
    pl = np.array(PELAN[::-1] if belakang else PELAN); pl = pl[:12]
    s = np.r_[0, np.cumsum(np.hypot(*np.diff(pl, axis=0).T))]; Q = P[:, [0, 2]]; d = np.full(len(P), 9.); o = np.zeros(len(P))
    for i in range(len(pl) - 1):
        e = pl[i + 1] - pl[i]; w = Q - pl[i]; t = np.clip(w @ e / (e @ e), 0, 1); q = np.hypot(*(w - t[:, None] * e).T); k = q < d
        d[k], o[k] = q[k], (s[i] + t * (s[i + 1] - s[i]))[k]
    return o
muka = lambda P: np.c_[lengkok(P), P[:, 1]]
buntut = lambda P: np.c_[lengkok(P, True), P[:, 1]]
sisi, atas, xy = (lambda P: P[:, [2, 1]]), (lambda P: P[:, [0, 2]]), (lambda P: P[:, [0, 1]])
g_depan, g_blkg = (lambda P: P[:, 2] > .85), (lambda P: P[:, 2] < -1.25)
g_sisi = lambda P: (P[:, 0] > .5) & (P[:, 2] < 1.2) & (P[:, 2] > -1.75)
g_cermin = lambda P: (P[:, 2] > -.02) & (P[:, 1] > .955) & (P[:, 2] < 1.15)
g_kbel = lambda P: (P[:, 2] < -1.56) & (P[:, 1] > .98)

def kawasan(uv, had, L): return lambda P: np.where(had(P), sdf(uv(P), L), .9)
def garis_bulat(pts):   # garis terbuka dengan bucu bulat
    o = [np.array(pts[0][:2], float)]
    for i in range(1, len(pts) - 1): o += list(B([pts[i - 1][:2], pts[i], pts[i + 1][:2]])[1:-1])
    return np.array(o + [np.array(pts[-1][:2], float)])

gril = kawasan(muka, g_depan, B([(0, .752), (.17, .750, .1), (.375, .722, .015), (.375, .658, .015), (.20, .597, .05), (0, .592)], cermin=True))
lampu = kawasan(muka, g_depan, B([(.385, .652, .015), (.385, .724, .015), (.60, .752, .1), (.88, .803, .1), (1.12, .852, .1), (1.335, .895, .006), (1.17, .782, .08), (.99, .705, .1), (.82, .664, .1), (.60, .640, .1)]))
mulut = kawasan(muka, g_depan, B([(0, .535), (.44, .535, .03), (.545, .43, .035), (.455, .275, .03), (0, .262)], cermin=True))
kabus = kawasan(muka, g_depan, B([(.590, .322, .025), (.665, .455, .035), (.875, .502, .022), (.925, .455, .03), (.860, .322, .04)]))
cermin_dpn = kawasan(xy, g_cermin, B([(0, 1.018), (.40, 1.008, .1), (.705, .978, .03), (.553, 1.372, .05), (.36, 1.412, .1), (0, 1.424)], cermin=True))
kaca_dpn = kawasan(xy, g_cermin, B([(0, 1.052), (.40, 1.042, .1), (.662, 1.015, .04), (.525, 1.352, .05), (.34, 1.388, .1), (0, 1.400)], cermin=True))
cermin_blk = kawasan(xy, g_kbel, B([(0, 1.052), (.50, 1.058, .05), (.605, 1.078, .05), (.507, 1.318, .05), (.34, 1.338, .1), (0, 1.346)], cermin=True))
kaca_blk = kawasan(xy, g_kbel, B([(0, 1.080), (.48, 1.085, .05), (.568, 1.102, .05), (.483, 1.294, .05), (.33, 1.312, .1), (0, 1.320)], cermin=True))
SISI = B([(.840, .960, .012), (.52, 1.183, .2), (.20, 1.340, .2), (-.05, 1.386, .1), (-.45, 1.400, .2), (-.95, 1.388, .2), (-1.33, 1.342, .1), (-1.545, 1.225, .05), (-1.475, 1.135, .04), (-.90, 1.082, .2), (.20, 1.000, .3)])
tingkap = kawasan(sisi, g_sisi, SISI)
PANEL = [[(.765, .978, .008), (.605, 1.095, .008), (.605, .990, .008)],
         [(.562, .990, .015), (.562, 1.128, .015), (.20, 1.312, .15), (-.05, 1.356, .1), (-.145, 1.362, .012), (-.150, 1.040, .012)],
         [(-.222, 1.046, .012), (-.215, 1.366, .012), (-.50, 1.374, .2), (-.955, 1.360, .012), (-1.000, 1.112, .02)],
         [(-1.052, 1.118, .012), (-1.018, 1.354, .012), (-1.31, 1.318, .08), (-1.490, 1.222, .05), (-1.435, 1.158, .03)]]
_p = [kawasan(sisi, g_sisi, B(q)) for q in PANEL]
kaca_sisi = lambda P: np.min([f(P) for f in _p], 0)
_b = kawasan(buntut, g_blkg, B([(.455, .842, .02), (.470, .985, .02), (.66, 1.035, .03), (.86, 1.040, .1), (1.10, 1.072, .1), (1.300, 1.090, .008), (1.13, .930, .06), (.94, .835, .06), (.66, .812, .06)]))
_t = kawasan(xy, lambda P: (P[:, 2] < -1.42) & (P[:, 1] > .9), B([(.640, .98), (.632, 1.10, .05), (.538, 1.318, .012), (.590, 1.312, .012), (.712, 1.10, .08), (.76, .98)]))
lampu_blk = lambda P: np.minimum(_b(P), _t(P))
pemantul = kawasan(buntut, g_blkg, B([(.62, .405, .01), (.62, .440, .01), (.95, .452, .01), (.95, .415, .01)]))
difuser = kawasan(buntut, g_blkg, B([(0, .385), (.46, .385, .05), (.62, .285, .04), (.80, .255, .03), (.80, .15), (0, .15)], cermin=True))
RD = 1.265
roda = lambda P: np.where(P[:, 0] > .45, np.minimum(np.hypot(P[:, 2] - RD, P[:, 1] - .305), np.hypot(P[:, 2] + RD, P[:, 1] - .305)) - .347, .9)
_k = lambda z: belt(z) + .004
# garis panel: diletak sebagai jalur nipis atas permukaan
celah_ = [
    ('sisi', [(.905, _k(.905)), (.935, .78, .08), (.905, .50, .08), (.885, .345, .05), (-.165, .335, .05), (-.200, .62, .15), (-.186, 1.03)]),
    ('sisi', [(-.165, .335), (-.86, .345, .10), (-.915, .54, .12), (-1.115, .82, .18), (-1.030, 1.10)]),
    ('atas', [(.748, .955), (.742, 1.20, .1), (.728, 1.32)]),
    ('muka', [(0, .768), (.20, .766, .1), (.385, .735)]),
    ('muka', [(1.155, .785), (1.100, .66, .04), (1.075, .57)]),
    ('buntut', [(1.105, .87), (1.085, .70, .05), (1.075, .60)]),
    ('buntut', [(.60, .822), (.560, .640, .05), (0, .628)]),
    ('buntut', [(.572, .665), (1.09, .690)]),
    ('sisi', [(-1.300, .875), (-1.300, .945, .025), (-1.425, .950, .025), (-1.425, .820, .025), (-1.300, .815, .025), (-1.300, .876)]),
]
