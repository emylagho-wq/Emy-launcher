"""Bentuk badan M3 F80: relief (lipatan, spatbor, bonet) dan garis potongan. Garisan datang dari garis.json (dijejak dari gambar)."""
import os, json, numpy as np
from badan import garis_bahu
from bentuk0 import lengkok
from potong import bulatkan as B, sdf
G = json.load(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'garis.json')))
lic = lambda a, b, x: (lambda t: t * t * (3 - 2 * t))(np.clip((x - a) / (b - a), 0, 1))
muka = lambda P: np.c_[lengkok(P), P[:, 1]]
buntut = lambda P: np.c_[lengkok(P, True), P[:, 1]]
sisi, atas = (lambda P: P[:, [2, 1]]), (lambda P: P[:, [0, 2]])
g_depan, g_blkg = (lambda P: (P[:, 2] > 1.0) & (P[:, 1] < .80)), (lambda P: P[:, 2] < -1.60)
g_sisi = lambda P: (P[:, 0] > .36) & (P[:, 2] < 1.35) & (P[:, 2] > -1.9)
g_cermin = lambda P: (P[:, 2] > -.10) & (P[:, 1] > .925) & (P[:, 2] < 1.0) & (P[:, 0] < .72)
g_kbel = lambda P: (P[:, 2] < -1.10) & (P[:, 1] > .97) & (P[:, 0] < .66)

RODA_Z, RF, TENGAH = 1.420, .372, .325       # lengkung roda
jj = lambda P: np.minimum(np.hypot(P[:, 2] - RODA_Z, P[:, 1] - TENGAH), np.hypot(P[:, 2] + 1.434, P[:, 1] - TENGAH))
_h = np.array([(.63, .640), (.80, .634), (1.05, .632), (1.25, .640), (1.40, .628), (1.58, .580), (1.756, .503), (1.884, .432), (2.02, .385)])
xh = lambda z: np.interp(z, _h[:, 0], _h[:, 1])                      # lipatan bonet: tiang A ke gril
ysill = lambda z: np.interp(z, [-.95, -.31, .31, 1.03], [.312, .293, .286, .279])
_bt = np.array([p for p in G['but_tepi_3d'] if p[0] > .30]); _bt = _bt[_bt[:, 1].argsort()]
xbut = lambda y: np.interp(y, _bt[:, 1], _bt[:, 0])                  # tepi pintu but
yrak = lambda x: np.interp(x, [0, .30, .60], [.553, .548, .553])

def relief(P):
    """Anjakan (meter) ke arah luar permukaan."""
    x, y, z = P.T; d = np.zeros(len(P)); S = (x > .45); u = lengkok(P); ub = lengkok(P, True)
    # garis bahu tajam melalui pemegang pintu, badan melengkung masuk di bawahnya
    q = garis_bahu(z) - y; m = S * lic(1.07, .98, z) * lic(-1.90, -1.62, z)
    d += m * np.where(q > 0, -.015 * lic(0, .020, q) * (1 - lic(.03, .30, q)) + .003 * lic(.020, 0, q), .003 * lic(-.05, 0, q))
    # skirt sisi
    q = ysill(z) - y; m = S * lic(1.06, 1.02, z) * lic(-1.02, -.98, z)
    d += m * np.where(q > 0, -.007 * lic(.018, 0, q) + .016 * lic(.0, .018, q), -.007 * lic(-.05, 0, q))
    # bibir dan bengkak spatbor
    r = jj(P); d += S * lic(.12, .22, y) * (.007 * lic(RF + .040, RF + .030, r) + .010 * lic(RF + .20, RF + .03, r) - .16 * np.maximum(0, RF - r))
    # bonet: bahagian tengah terangkat, dan kubah kuasa
    m = (z > .72) & (y > .70); q = xh(z) - x; f = lic(2.00, 1.86, z) * lic(.70, .95, z)
    d += m * f * (.011 * lic(-.004, .075, q) - .007 * lic(-.11, -.004, q) * lic(.004, -.014, q))
    k = np.maximum(np.abs(x) - .150, 0); e = np.hypot(k, np.maximum(z - 1.165, 0)); d += m * .013 * lic(.098, .045, e) * lic(.76, 1.10, z)
    # bumper depan: kening di atas lubang sisi, tebing lubang tengah
    f = (z > 1.45) * (y < .52); q = np.interp(u, [.40, .44, .51, .72, .80], [.362, .388, .401, .407, .39]) - y
    d += f * lic(.385, .43, u) * lic(.86, .74, u) * np.where(q > 0, -.018 * lic(0, .016, q) * (1 - lic(.10, .20, q)) + .006 * lic(.016, 0, q), .006 * lic(-.09, 0, q))
    d += f * .012 * lic(.055, .0, np.abs(u - np.interp(y, [.24, .30, .39], [.410, .430, .395]))) * lic(.42, .36, y)
    d += (z > 1.5) * .010 * lic(.262, .225, y) * lic(.42, .36, u)
    # belakang: bumper menonjol keliling pintu but, rak di atasnya
    m = (z < -1.62) * lic(-1.62, -1.86, z) * lic(.86, .72, y)
    q = lic(0, 1, (.602 - y) / (.602 - yrak(x))); e = .024 * lic(0, .030, x - xbut(np.maximum(y, .602)))
    d += m * (e * (1 - q) + (.024 + .010 * lic(.62, .50, x)) * q) * (1 - .55 * lic(.50, .38, y))
    # poket reflektor di penjuru bumper belakang
    d -= (z < -1.9) * .022 * lic(.30, .36, ub) * lic(.628, .620, ub) * lic(.398, .384, y)
    # muka but melengkung masuk di bawah bibir
    d -= (z < -2.0) * .008 * lic(.62, .70, y) * lic(.93, .86, y) * lic(.60, .50, x)
    return d

def had(f, m): return lambda P: np.where(m(P), f(P), .9)
_ds = lambda P: g_sisi(P) & (P[:, 2] < 1.08) & (P[:, 2] > -1.85); _sk = lambda P: g_sisi(P) & (P[:, 2] < 1.06) & (P[:, 2] > -1.02); _bk = lambda P: (P[:, 2] < -1.95) & (P[:, 1] < .66)
_bn = lambda P: (P[:, 2] > .75) & (P[:, 2] < 1.98) & (P[:, 1] > .71)
LIPATAN = [had(lambda P: P[:, 1] - garis_bahu(P[:, 2]), _ds), had(lambda P: P[:, 1] - garis_bahu(P[:, 2]) + .020, _ds), had(lambda P: P[:, 1] - ysill(P[:, 2]), _sk), had(lambda P: P[:, 1] - ysill(P[:, 2]) + .018, _sk),
    had(lambda P: jj(P) - RF, lambda P: (P[:, 0] > .45) & (P[:, 1] > .1)), had(lambda P: jj(P) - RF - .035, lambda P: (P[:, 0] > .45) & (P[:, 1] > .1)), had(lambda P: P[:, 0] - xh(P[:, 2]), _bn), had(lambda P: P[:, 0] - xh(P[:, 2]) + .06, _bn), had(lambda P: P[:, 0] - xh(P[:, 2]) - .014, _bn),
    had(lambda P: np.hypot(np.maximum(P[:, 0] - .15, 0), np.maximum(P[:, 2] - 1.165, 0)) - .072, _bn),
    had(lambda P: P[:, 1] - .602, lambda P: _bk(P) & (P[:, 0] < .50)), had(lambda P: P[:, 1] - yrak(P[:, 0]), lambda P: _bk(P) & (P[:, 0] < .47)), had(lambda P: P[:, 0] - xbut(P[:, 1]), lambda P: (P[:, 2] < -1.95) & (P[:, 1] > .60) & (P[:, 1] < .86)), had(lambda P: P[:, 0] - xbut(P[:, 1]) - .030, lambda P: (P[:, 2] < -1.95) & (P[:, 1] > .60) & (P[:, 1] < .80)),
    had(lambda P: P[:, 1] - .391, lambda P: (P[:, 2] < -1.9) & (lengkok(P, True) > .30) & (lengkok(P, True) < .63)), had(lambda P: lengkok(P, True) - .624, lambda P: (P[:, 2] < -1.8) & (P[:, 1] < .40)),
*[had(lambda P, k=k: P[:, 1] - np.interp(lengkok(P), [.40, .44, .51, .72, .80], [.362, .388, .401, .407, .39]) + k, lambda P: (P[:, 2] > 1.4) & (P[:, 1] < .5) & (lengkok(P) > .37) & (lengkok(P) < .87)) for k in (0, .008, .016)]]

def kawasan(uv, m, L): return lambda P: np.where(m(P), sdf(uv(P), L), .9)
def garis_bulat(pts):   # garis terbuka licin (Catmull-Rom) melalui titik jejak
    p = np.array([q[:2] for q in pts], float)
    if len(p) < 3: return p
    q = np.vstack([2 * p[0] - p[1], p, 2 * p[-1] - p[-2]]); o = []
    for i in range(1, len(q) - 2):
        a, b, c, d = q[i - 1:i + 3]
        for t in np.linspace(0, 1, 6)[:-1]: o.append(.5 * (2 * b + (c - a) * t + (2 * a - 5 * b + 4 * c - d) * t**2 + (3 * b - a - 3 * c + d) * t**3))
    return np.array(o + [p[-1]])
_l = lambda n, j=.05: [(a, b, j) for a, b in G[n]]
T = lambda nama, j=.02: B(_l(nama, j), 5)

GRIL = [(.026, .640, .02), (.044, .661, .02), (.136, .663, .06), (.300, .660, .06), (.385, .650, .03), (.402, .625, .03), (.392, .580, .04), (.350, .547, .04), (.268, .533, .06), (.099, .526, .05), (.060, .531, .03), (.034, .560, .04)]
gril = kawasan(muka, g_depan, B(GRIL, 5))
LAMPU = [(.408, .646, .004), (.557, .660, .1), (.708, .681, .1), (.867, .697, .1), (1.054, .692, .008), (1.010, .661, .05), (.953, .627, .05), (.890, .599, .05), (.819, .574, .05), (.751, .557, .05), (.661, .550, .04), (.605, .553, .03), (.555, .573, .03), (.520, .589, .03), (.462, .590, .03), (.404, .578, .004)]
lampu = kawasan(muka, g_depan, B(LAMPU, 5))
mulut = kawasan(muka, g_depan, B([(0, .412), (.199, .404, .08), (.300, .386, .05), (.345, .347, .03), (.374, .290, .015), (0, .288)], cermin=True))
kabus = kawasan(muka, g_depan, B([(.462, .350, .012), (.578, .360, .05), (.645, .369, .04), (.700, .392, .02), (.752, .398, .008), (.745, .338, .05), (.733, .242, .012), (.645, .234, .05), (.560, .242, .05), (.503, .275, .04)]))
tirai = kawasan(muka, g_depan, B([(.768, .392, .008), (.806, .330, .05), (.846, .232, .008), (.750, .230, .008), (.764, .321, .05)]))
_cd = [(.672, .640, .02), (.655, .560, .04), (.632, .440, .06), (.600, .270, .06), (.562, .120, .03), (.530, .078, .02), (.440, .112, .06), (.24, .150, .08)]
cermin_dpn = kawasan(atas, g_cermin, B([(0, .800), (.23, .784, .08), (.45, .734, .08), (.600, .678, .05)] + _cd + [(0, .165)], cermin=True))
kaca_dpn = kawasan(atas, g_cermin, B([(0, .772), (.23, .757, .08), (.45, .708, .08), (.590, .655, .03)] + [(a - .020, b - .004, c) for a, b, c in _cd[1:5]] + [(.505, .110, .02), (.435, .138, .06), (.24, .176, .08), (0, .190)], cermin=True))
cermin_blk = kawasan(atas, g_kbel, B([(0, -1.905), (.21, -1.892, .08), (.40, -1.850, .08), (.545, -1.788, .04), (.572, -1.715, .04), (.566, -1.60, .06), (.540, -1.40, .08), (.506, -1.215, .015), (.35, -1.222, .08), (0, -1.236)], cermin=True))
kaca_blk = kawasan(atas, g_kbel, B([(0, -1.878), (.21, -1.866, .08), (.395, -1.826, .08), (.528, -1.768, .04), (.550, -1.710, .04), (.544, -1.60, .06), (.518, -1.41, .08), (.486, -1.238, .012), (.35, -1.244, .08), (0, -1.258)], cermin=True))
bumbung = kawasan(atas, lambda P: (P[:, 1] > 1.18) & (P[:, 0] < .62), B([(0, .158), (.24, .143, .08), (.44, .105, .06), (.508, .078, .01), (.528, -.08, .1), (.536, -.40, .1), (.532, -.75, .1), (.515, -1.03, .1), (.494, -1.205, .01), (.35, -1.216, .08), (0, -1.230)], cermin=True))
_t = G['tingkap']
tingkap = kawasan(sisi, g_sisi, B([(a, b, .015) for a, b in _t], 5))
_p = [kawasan(sisi, g_sisi, T(n, .012)) for n in ('kaca1', 'kaca2', 'kaca3')]
kaca_sisi = lambda P: np.min([f(P) for f in _p], 0)
lampu_blk = kawasan(buntut, g_blkg, B([(.302, .792, .015), (.554, .829, .004), (.574, .876, .010), (.687, .885, .05), (.824, .882, .05), (.869, .872, .02), (.898, .858, .010), (.874, .809, .05), (.840, .765, .05), (.812, .731, .04), (.786, .717, .03), (.703, .702, .05), (.622, .694, .05), (.540, .692, .02), (.447, .694, .05), (.370, .699, .04), (.331, .720, .03), (.303, .751, .03)], 5))
corong = kawasan(sisi, g_sisi, B([(1.066, .672, .012), (.880, .684, .02), (.862, .600, .05), (.880, .505, .03), (.950, .497, .03), (1.006, .570, .05)], 5))
pantul = kawasan(buntut, g_blkg, B([(.374, .383, .004), (.600, .380, .006), (.614, .372, .006), (.612, .354, .006), (.401, .351, .01), (.381, .365, .006)], 5))
difuser = kawasan(buntut, g_blkg, B([(0, .335), (.21, .335, .02), (.30, .300, .03), (.38, .275, .03), (.38, .15), (0, .15)], cermin=True))
roda = lambda P: np.where(P[:, 0] > .45, jj(P) - .352, .9)
celah_ = [('sisi', _l('pintuA')[:-1] + [(.758, .305)] + [(a, b + .014, j) for a, b, j in _l('bawah')[1:]]), ('sisi', _l('pintuB')), ('sisi', [(a, b) for a, b in G['pintuC'] if a > -1.41] + [(-.941, .332)]), ('sisi', _l('minyak', .03) + [G['minyak'][0]]),
    ('muka', [(0, .726), (.374, .713), (.698, .686)]), ('muka', _l('sambung_dpn')[:2] + [(1.20, .676)]), ('atas', G['bonet_sisi']), ('atas', G['but_sisi']), ('buntut', G['but_tepi'][1:] + [(0, .603)]), ('buntut', G['bampar_sisi'][:4] + [(1.20, .640)])]
