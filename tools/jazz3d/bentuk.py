"""Bentuk badan: relief (lipatan, baji, spatbor) dan garis potongan. Garisan sisi/lampu datang dari garis.json (dijejak dari gambar)."""
import os, json, numpy as np
from bentuk0 import lengkok
from potong import bulatkan as B, sdf
G = json.load(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'garis.json')))
lic = lambda a, b, x: (lambda t: t * t * (3 - 2 * t))(np.clip((x - a) / (b - a), 0, 1))
muka = lambda P: np.c_[lengkok(P), P[:, 1]]
buntut = lambda P: np.c_[lengkok(P, True), P[:, 1]]
sisi, xy = (lambda P: P[:, [2, 1]]), (lambda P: P[:, [0, 1]])
g_depan, g_blkg = (lambda P: P[:, 2] > .85), (lambda P: P[:, 2] < -1.12)
g_sisi = lambda P: (P[:, 0] > .45) & (P[:, 2] < 1.35) & (P[:, 2] > -1.5)
g_cermin = lambda P: (P[:, 2] > .33) & (P[:, 1] > .96) & (P[:, 2] < 1.6)
g_kbel = lambda P: (P[:, 2] < -1.50) & (P[:, 1] > .96)

def garis(nama, i=0):       # lengkung y(z) licin melalui titik jejak
    p = np.array(sorted(map(tuple, G[nama]))); z, y = p[:, 0], p[:, 1]
    m = np.gradient(y, z)
    def f(q):
        q = np.clip(q, z[0], z[-1]); k = np.clip(np.searchsorted(z, q) - 1, 0, len(z) - 2); h = z[k + 1] - z[k]; t = (q - z[k]) / h
        return (2 * t**3 - 3 * t**2 + 1) * y[k] + (t**3 - 2 * t**2 + t) * h * m[k] + (-2 * t**3 + 3 * t**2) * y[k + 1] + (t**3 - t**2) * h * m[k + 1]
    return f
aA, aB, bA, bB = (garis(n) for n in ('alurA', 'alurB', 'bajiA', 'bajiB'))
def bawahA(z): return np.where(z < -1.13, .936 - (z + 1.13) * .09, aB(z))
def atasA(z): return np.where(z < -1.30, 1.030 - (z + 1.30) * .03, aA(z))
_h = np.array(G['bonet_lipat_3d']); _h = _h[_h[:, 2].argsort()]
xh = lambda z: np.interp(z, np.r_[_h[:, 2], 1.93], np.r_[_h[:, 0], .36])
RAK = np.array([(.30, .424), (.440, .433), (.546, .456), (.674, .477), (.789, .490), (.88, .495), (1.05, .488)])
rak = lambda u: np.interp(u, RAK[:, 0], RAK[:, 1])
RD, RF = 1.265, .425
_bt = np.array(G['but_tepi_3d'])[::-1]; _bt = _bt[_bt[:, 1].argsort()]
xbut = lambda y: np.interp(y, _bt[:, 1], _bt[:, 0])   # tepi pintu but
jj = lambda P: np.minimum(np.hypot(P[:, 2] - RD, P[:, 1] - .305), np.hypot(P[:, 2] + RD, P[:, 1] - .305))

def relief(P):
    """Anjakan (meter) ke arah luar permukaan."""
    x, y, z = P.T; d = np.zeros(len(P)); S = (x > .45)
    # alur V di bawah pemegang pintu
    a, b = atasA(z), bawahA(z); h = np.maximum(a - b, 1e-4); t = (y - b) / h; k = np.clip(h / .05, 0, 1.15) * lic(.95, .70, z) * lic(-1.52, -1.36, z) * S
    d += k * (-.013 * np.clip(np.minimum(t / .60, (1 - t) / .40), 0, 1) + .005 * lic(-3.2, 0, t) * lic(1.0, .6, t))
    # baji di bawah pintu
    a, b = bA(z), bB(z); m = S * (z < .85) * (z > -.867); h = np.maximum(a - b, 1e-4); e = .34 * np.maximum(a - b, 0) * m
    d += e * np.where(y > b, np.clip((a - y) / h, 0, 1), 1 - lic(0, 1, (b - y) / np.maximum(b - .27, .05)))
    # bibir spatbor
    r = jj(P); d += S * lic(.10, .22, y) * (.016 * lic(RF + .085, RF, r) - .16 * np.maximum(0, RF - r))
    # garis bonet
    m = (z > 1.15) & (y > .72); q = x - xh(z); t = np.clip(q / .11, 0, 1)
    d -= m * .017 * (1 - (1 - t)**2) * (1 - lic(.11, .24, q)) * lic(1.90, 1.79, z) * lic(1.17, 1.26, z)
    # rak bumper di atas lampu kabus
    u = lengkok(P); f = (z > .9) * lic(.33, .45, u) * lic(1.02, .84, u); q = rak(u) - y
    d += f * np.where(q > 0, (.010 - .036 * np.clip(q / .012, 0, 1)) * (1 - lic(.03, .20, q)), .010 * lic(.14, .0, -q)) * (y > .2)
    # belakang: bumper menonjol keliling pintu but
    m = (z < -1.42) * lic(-1.40, -1.62, z) * lic(.90, .80, y)
    d += m * (.030 * lic(0, .035, x - xbut(y)) * np.clip((y - .585) / .008, 0, 1) + .030 * np.clip((.593 - y) / .008, 0, 1) - .016 * lic(.555, .475, y) * lic(.52, .40, x))
    return d

def had(f, m): return lambda P: np.where(m(P), f(P), .9)
LIPATAN = [had(lambda P: P[:, 1] - atasA(P[:, 2]), lambda P: g_sisi(P) & (P[:, 2] < .92) & (P[:, 2] > -1.5)), had(lambda P: P[:, 1] - bawahA(P[:, 2]), lambda P: g_sisi(P) & (P[:, 2] < .92) & (P[:, 2] > -1.5)),
    had(lambda P: P[:, 1] - bawahA(P[:, 2]) * .4 - atasA(P[:, 2]) * .6, lambda P: g_sisi(P) & (P[:, 2] < .92) & (P[:, 2] > -1.5)),
    had(lambda P: P[:, 1] - bA(P[:, 2]), lambda P: g_sisi(P) & (P[:, 2] < .845) & (P[:, 2] > -.862)), had(lambda P: P[:, 1] - bB(P[:, 2]), lambda P: g_sisi(P) & (P[:, 2] < .845) & (P[:, 2] > -.862)),
    had(lambda P: jj(P) - RF, lambda P: (P[:, 0] > .45) & (P[:, 1] > .1)), had(lambda P: P[:, 0] - xh(P[:, 2]), lambda P: (P[:, 2] > 1.25) & (P[:, 1] > .74)),
    had(lambda P: P[:, 1] - rak(lengkok(P)), lambda P: (P[:, 2] > 1.0) & (lengkok(P) > .34) & (P[:, 1] < .7)), had(lambda P: P[:, 1] - rak(lengkok(P)) + .012, lambda P: (P[:, 2] > 1.0) & (lengkok(P) > .34) & (P[:, 1] < .7)),
    had(lambda P: P[:, 1] - .555, lambda P: (P[:, 2] < -1.6) & (P[:, 0] < .53)), had(lambda P: P[:, 1] - .515, lambda P: (P[:, 2] < -1.6) & (P[:, 0] < .53)), had(lambda P: P[:, 1] - .475, lambda P: (P[:, 2] < -1.6) & (P[:, 0] < .53)), had(lambda P: P[:, 1] - .593, lambda P: (P[:, 2] < -1.6) & (P[:, 0] < .43)), had(lambda P: P[:, 1] - .585, lambda P: (P[:, 2] < -1.6) & (P[:, 0] < .43)), had(lambda P: P[:, 0] - xbut(P[:, 1]), lambda P: (P[:, 2] < -1.6) & (P[:, 1] > .585) & (P[:, 1] < .93))]

def kawasan(uv, m, L): return lambda P: np.where(m(P), sdf(uv(P), L), .9)
def garis_bulat(pts):   # garis terbuka licin (Catmull-Rom) melalui titik jejak
    p = np.array([q[:2] for q in pts], float)
    if len(p) < 3: return p
    q = np.vstack([2 * p[0] - p[1], p, 2 * p[-1] - p[-2]]); o = []
    for i in range(1, len(q) - 2):
        a, b, c, d = q[i - 1:i + 3]
        for t in np.linspace(0, 1, 6)[:-1]: o.append(.5 * (2 * b + (c - a) * t + (2 * a - 5 * b + 4 * c - d) * t**2 + (3 * b - a - 3 * c + d) * t**3))
    return np.array(o + [p[-1]])
T = lambda nama, j=.02: B([(a, b, j) for a, b in G[nama]], 5)

gril = kawasan(muka, g_depan, B([(0, .748), (.20, .750, .1), (.392, .758), (.405, .699, .004), (.585, .675, .004), (.580, .666), (.437, .632, .05), (.370, .599, .05), (.275, .550, .05), (0, .539)], cermin=True))
lampu = kawasan(muka, g_depan, B([(.405, .757, .004), (.595, .784, .1), (.784, .801, .1), (.985, .821, .1), (1.122, .835, .010), (1.094, .804, .03), (1.010, .761, .06), (.930, .733, .06), (.788, .702, .05), (.66, .684, .05), (.583, .681, .02), (.416, .702, .004)]))
mulut = kawasan(muka, g_depan, B([(0, .433), (.442, .435, .008), (.393, .393, .04), (.329, .341, .04), (.282, .301, .03), (0, .293)], cermin=True))
kabus = kawasan(muka, g_depan, B([(.498, .341, .022), (.549, .397, .05), (.646, .429, .06), (.782, .470, .015), (.816, .449, .02), (.832, .382, .04), (.800, .348, .03), (.690, .319, .06), (.561, .308, .02)]))
_c = [(.632, 1.032, .02), (.646, 1.062, .04), (.650, 1.100, .04), (.637, 1.172, .06), (.610, 1.264, .06), (.577, 1.332, .06), (.529, 1.392, .012), (.382, 1.408, .08), (.084, 1.415, .05)]
cermin_dpn = kawasan(xy, g_cermin, B([(0, .980), (.24, .986, .1), (.46, 1.002, .08)] + _c + [(0, 1.4155)], cermin=True))
kaca_dpn = kawasan(xy, g_cermin, B([(0, 1.016), (.24, 1.022, .1), (.46, 1.037, .08), (.612, 1.062, .02)] + [(a - .018, b, c) for a, b, c in _c[2:6]] + [(.512, 1.378, .02), (.375, 1.391, .08), (.084, 1.399, .05), (0, 1.399)], cermin=True))
cermin_blk = kawasan(xy, g_kbel, B([(0, 1.056), (.46, 1.066, .05), (.556, 1.085, .03), (.548, 1.20, .1), (.505, 1.335, .03), (.40, 1.366, .1), (0, 1.374)], cermin=True))
kaca_blk = kawasan(xy, g_kbel, B([(0, 1.088), (.36, 1.095, .05), (.478, 1.108, .06), (.480, 1.200, .1), (.464, 1.328, .025), (.33, 1.343, .1), (0, 1.347)], cermin=True))
tingkap = kawasan(sisi, g_sisi, T('tingkap', .015))
_p = [kawasan(sisi, g_sisi, T(n, .012)) for n in ('kaca1', 'kacaD', 'kacaB', 'kaca3')]
kaca_sisi = lambda P: np.min([f(P) for f in _p], 0)
lampu_blk = kawasan(buntut, g_blkg, T('lampu_blk', .008))
_j = np.array(G['jalur_blk_3d']); jalur_blk = kawasan(xy, lambda P: (P[:, 2] < -1.40) & (P[:, 1] > 1.10), B([(a, b, .01) for a, b, _ in _j], 5))
lekuk = kawasan(buntut, g_blkg, B([(0, .982), (.375, .993, .02), (.262, .845, .03), (.215, .800, .03), (.150, .779, .03), (0, .779)], cermin=True))
poket = kawasan(buntut, g_blkg, T('poket', .012))
difuser = kawasan(buntut, g_blkg, B([(0, .335), (.52, .335, .03), (.60, .30, .03), (.80, .28, .03), (.80, .15), (0, .15)], cermin=True))
roda = lambda P: np.where(P[:, 0] > .45, jj(P) - .348, .9)
_l = lambda n, j=.05: [(a, b, j) for a, b in G[n]]
celah_ = [('sisi', _l('bumbung_pintu')), ('sisi', _l('pintuD') + _l('bawah')[1:]), ('sisi', _l('pintuT')), ('sisi', _l('pintuB')), ('sisi', _l('minyak', .03) + [G['minyak'][0]]),
    ('muka', [(0, .764), (.20, .766, .1), (.405, .775)]), ('muka', _l('bonetF')), ('muka', [(1.006, .754), (1.127, .621)]),
    ('buntut', [(0, .990), (.324, 1.001, .1), (.672, 1.022)]), ('buntut', _l('but_tepi', .03)), ('buntut', _l('seam_blk'))]
