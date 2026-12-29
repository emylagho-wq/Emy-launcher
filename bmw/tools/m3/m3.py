"""Bina BMW M3 F80 dalam Blender dan eksport ke app.
Guna:  python m3.py            (perlukan: pip install bpy numpy)   --laju = tanpa bayang sekeliling
Hasil: ../../app/src/main/assets/kereta/m3.bin dan m3.blend"""
import os, sys, struct
import bpy, bmesh, numpy as np
from math import sin, cos, pi
from mathutils import Vector
from mathutils.bvhtree import BVHTree
DIR = os.path.dirname(os.path.abspath(__file__)); sys.path.insert(0, DIR)
import badan, bentuk as K, pintu
from alat import *
from bentuk import lic
from potong import haluskan, kontur, bulatkan
ASET = os.path.join(DIR, '../../app/src/main/assets/kereta')

# bahan: warna linear, cat badan, kilat, cahaya sendiri, logam
BAHAN = dict(cat=((1, 1, 1), 1, .9, 0, 0), plastik=((.012, .012, .013), 0, .25, 0, 0), hitam=((.006, .006, .007), 0, .85, 0, 0), kaca=((.004, .005, .006), 0, 1, 0, 0), karbon=((.013, .013, .015), 0, .95, 0, 0),
    krom=((.62, .64, .67), 0, .95, 0, 1), satin=((.36, .37, .39), 0, .6, 0, 1), celah=((.002, .002, .002), 0, 0, 0, 0), garis=((.075, .080, .090), 0, .1, 0, 0), rumah=((.014, .015, .017), 0, .6, 0, 0), led=((.85, .92, 1), 0, .5, 1, 0),
    merah=((.16, .006, .008), 0, .6, .12, 0), merah_led=((1, .02, .02), 0, .5, 1, 0), putih=((.75, .76, .78), 0, .2, 0, 0), biru=((.02, .12, .50), 0, .7, 0, 0), biru_muda=((.10, .38, .80), 0, .5, 0, 0), merah_m=((.70, .02, .03), 0, .5, 0, 0),
    tayar=((.021, .021, .022), 0, .30, 0, 0), dinding=((.026, .026, .027), 0, .30, 0, 0), alur=((.0035, .0035, .0035), 0, .10, 0, 0), aloi=((.50, .51, .53), 0, .80, 0, .65), aloi_gelap=((.030, .031, .034), 0, .7, 0, .3), cakera=((.25, .25, .26), 0, .5, 0, 1), angkup=((.02, .10, .42), 0, .7, 0, 0),
    dalam=((.040, .040, .043), 0, .45, 0, 0), kerusi=((.085, .078, .074), 0, .35, 0, 0), karpet=((.012, .012, .013), 0, .05, 0, 0),
    kanta=((.6, .7, .8), 0, 1, 0, 0), kanta_merah=((.30, .010, .013), 0, 1, .08, .8))
NAMA = list(BAHAN); RX, RY, RZ = .772, K.TENGAH, 1.406      # tengah roda

# ---------------------------------------------------------------- badan
bpy.ops.wm.read_factory_settings(use_empty=True)
ob = badan.bina_sangkar(); me = bpy.data.meshes.new_from_object(ob.evaluated_get(bpy.context.evaluated_depsgraph_get()))
b = bmesh.new(); b.from_mesh(me); b.normal_update(); bmesh.ops.delete(b, geom=[f for f in b.faces if f.calc_center_median().x < 0], context='FACES')
bmesh.ops.triangulate(b, faces=b.faces); b.verts.index_update()
P = np.array([(v.co.x, v.co.z, -v.co.y) for v in b.verts]); N = np.array([(v.normal.x, v.normal.z, -v.normal.y) for v in b.verts]); T = np.array([[v.index for v in f.verts] for f in b.faces]); b.free()
N[np.abs(P[:, 0]) < 1e-5, 0] = 0; N /= np.linalg.norm(N, axis=1)[:, None]; pokok = BVHTree.FromPolygons([Vector(p) for p in P], T.tolist())

# (nama, sdf, bahan, dalam, lebar dinding, bahan dinding)
KAWASAN = [('gril', K.gril, 'celah', .040, .006, 'hitam'), ('lampu', K.lampu, 'rumah', .036, .0055, 'hitam'), ('mulut', K.mulut, 'celah', .050, .010, 'hitam'), ('kabus', K.kabus, 'celah', .045, .008, 'hitam'), ('tirai', K.tirai, 'plastik', .030, .010, 'cat'),
    ('kaca_dpn', K.kaca_dpn, 'kaca', 0, 0, ''), ('cermin_dpn', K.cermin_dpn, 'hitam', .003, .0055, 'hitam'), ('kaca_blk', K.kaca_blk, 'kaca', 0, 0, ''), ('cermin_blk', K.cermin_blk, 'hitam', .003, .0055, 'hitam'), ('bumbung', K.bumbung, 'karbon', .003, .006, 'hitam'),
    ('kaca_sisi', K.kaca_sisi, 'kaca', .006, .006, 'hitam'), ('tingkap', K.tingkap, 'hitam', .004, .0055, 'hitam'), ('lampu_blk', K.lampu_blk, 'rumah', .026, .0055, 'hitam'), ('corong', K.corong, 'plastik', .024, .008, 'cat'), ('pantul', K.pantul, 'merah', .002, .003, 'hitam'), ('difuser', K.difuser, 'plastik', .012, .006, 'plastik')]
semua = lambda Q: (lambda A: A[np.arange(len(Q)), np.abs(A).argmin(1)])(np.array([K.roda(Q)] + [k[1](Q) for k in KAWASAN] + [f(Q) for f in K.LIPATAN + pintu.BAHAGIAN]).T)
P, N, T = haluskan(P, N, T, semua, .022, 2); P, N, T = kontur(P, N, T, K.roda); T = T[K.roda(P[T].mean(1)) > 0]
for f in K.LIPATAN: P, N, T = kontur(P, N, T, f)
for nama, f, mat, dalam, w, _ in KAWASAN:
    P, N, T = kontur(P, N, T, f)
    if w: P, N, T = kontur(P, N, T, lambda Q: f(Q) + w)
for f in pintu.BAHAGIAN: P, N, T = kontur(P, N, T, f)
C = P[T].mean(1); BHG = pintu.kumpul(C); milik = np.full(len(T), -1)
for i in range(len(KAWASAN) - 1, -1, -1): milik[KAWASAN[i][1](C) < 0] = i
kulit, kum, kanta, unik = [Kumpul() for _ in range(4)], Kumpul(), [Kumpul(), Kumpul()], Kumpul()      # kulit: badan, pintu depan, pintu belakang, but
# relief: anjak permukaan, normal dikira tepat bagi setiap bucu segi tiga supaya lipatan kekal tajam
P2 = P + N * K.relief(P)[:, None]; pokok0 = pokok
def normal_relief(q):
    Q = (P[q] * .8 + P[q].mean(1)[:, None] * .2).reshape(-1, 3); n = N[q].reshape(-1, 3); e = 4e-4
    a = np.where(np.abs(n[:, 1:2]) < .9, [[0, 1, 0]], [[1, 0, 0]]); X = np.cross(a, n); X /= np.linalg.norm(X, axis=1)[:, None]; Y = np.cross(n, X); d0 = K.relief(Q)
    n = n - X * ((K.relief(Q + X * e) - d0) / e).clip(-2.5, 2.5)[:, None] - Y * ((K.relief(Q + Y * e) - d0) / e).clip(-2.5, 2.5)[:, None]; n /= np.linalg.norm(n, axis=1)[:, None]; r = q.reshape(-1)
    for _ in range(3):      # satukan normal bucu yang hampir sama (kawasan licin); lipatan kekal berasingan
        m = np.zeros_like(P); np.add.at(m, r, n); m /= np.linalg.norm(m, axis=1)[:, None] + 1e-12; k = (n * m[r]).sum(1) > .985; n[k] = m[r][k]
    return n
sudut = lambda A, q: (A[q].reshape(-1, 3), np.arange(q.size).reshape(-1, 3)); IDX = {k[0]: i for i, k in enumerate(KAWASAN)}
for n_, m in (('lampu', 'kanta'), ('lampu_blk', 'kanta_merah')): 
    for b_ in (0, 1): q = T[(milik == IDX[n_]) & ((BHG == 3) == b_)]; kanta[b_].tambah(P2 - N * .0015, N, q, m) if len(q) else None     # kanta jernih = permukaan asal
geser = np.zeros(len(P)); dinding = np.zeros(len(T), bool)
for i, (nama, f, mat, dalam, w, _) in enumerate(KAWASAN):
    if dalam: v = f(P); geser = np.maximum(geser, dalam * np.clip((-v - 1.1e-3) / (w - 2.2e-3), 0, 1)); dinding |= (milik == i) & (f(C) > -w)
D = P2 - N * geser[:, None]
for i in range(-1, len(KAWASAN)):
    for d in (False, True):
        pilih = (milik == i) & (dinding == d); q = T[pilih]; bq = BHG[pilih]
        if not len(q): continue
        if d and i >= 0:
            A = D[q]; n = np.cross(A[:, 1] - A[:, 0], A[:, 2] - A[:, 0]); s = np.sign((n * N[q].mean(1)).sum(1)); acc = np.zeros_like(D); n *= s[:, None]
            for k in range(3): np.add.at(acc, q[:, k], n)
            acc /= np.linalg.norm(acc, axis=1)[:, None] + 1e-15; ltk = (D, acc, q, KAWASAN[i][5])
        else: A, t = sudut(D, q); ltk = (A, normal_relief(q), t, 'cat' if i < 0 else KAWASAN[i][2])
        for b_ in np.unique(bq): kulit[b_].tambah(ltk[0], ltk[1], ltk[2][bq == b_], ltk[3])
pokok = BVHTree.FromPolygons([Vector(p) for p in P2], T.tolist()); print('badan dipotong', len(T))

# ---------------------------------------------------------------- pembantu letak atas permukaan
def sinar(o, d): o, d = Vector(o), Vector(d).normalized(); h = pokok.ray_cast(o, d); return h if h[0] else (o + d * .3, -d, 0, .3)
PEL = np.array(badan.PELAN)
def pelan(u, blk=False):
    pl = PEL[::-1] if blk else PEL; s = np.r_[0, np.cumsum(np.hypot(*np.diff(pl, axis=0).T))]; at = lambda w: np.array([np.interp(w, s, pl[:, 0]), np.interp(w, s, pl[:, 1])]); t = at(u + .05) - at(max(0, u - .05))
    n = np.array([-t[1], t[0]]) if not blk else np.array([t[1], -t[0]])
    if u < 1e-6: n = np.array([0, -1. if blk else 1.])
    return at(u), n / np.linalg.norm(n)
def muka(u, y, luar=0., blk=False):
    p, n = pelan(u, blk); h = sinar((max(p[0] + n[0] * .3, .004), max(y, .30 if blk else .245), p[1] + n[1] * .3), (-n[0], 0, -n[1])); q = np.array(h[0]) + np.array([n[0], 0, n[1]]) * luar; q[1] = y
    if u < 1e-6: q[0] = 0
    return q
sisi = lambda z, y, luar=0.: np.array([sinar((1.5, max(y, .245), z), (-1, 0, 0))[0][0] + luar, y, z])
bumbung = lambda x, z, luar=0.: np.array(sinar((max(x, .004), 2, z), (0, -1, 0))[0]) + np.array([0, luar, 0])
jln = lambda pts, t: tuple(np.interp(t * (len(pts) - 1), range(len(pts)), [p[k] for p in pts]) for k in range(len(pts[0])))
def jalur(k, mat, pts, tinggi, luar, tebal, n=24, blk=False):
    """Bar mengikut lengkung muka: pts (u, y)."""
    def t(s): u, y = jln(pts, s); h = (tinggi(s) if callable(tinggi) else tinggi) / 2; return [muka(u, y - h, luar - tebal, blk), muka(u, y - h, luar, blk), muka(u, y + h, luar, blk), muka(u, y + h, luar - tebal, blk)]
    sapu(k, mat, n, t)
def letak(jenis, p, e): return sisi(p[0], p[1], e) if jenis == 'sisi' else bumbung(p[0], p[1], e) if jenis == 'atas' else muka(max(p[0], 0), p[1], e, jenis == 'buntut')
def garis(jenis, pts, lebar=.0026, mat='garis', luar=.0018):
    L = K.garis_bulat(pts); o = [L[0]]
    for a, b2 in zip(L, L[1:]): k = max(1, int(np.hypot(*(b2 - a)) / .025)); o += [a + (b2 - a) * (i + 1) / k for i in range(k)]
    L = np.array(o); D2 = np.gradient(L, axis=0); D2 /= np.linalg.norm(D2, axis=1)[:, None]; g = np.c_[-D2[:, 1], D2[:, 0]] * lebar; n = len(L) - 1
    sapu(kum, mat, n, lambda t: [letak(jenis, L[int(round(t * n))] + s * g[int(round(t * n))], luar) for s in (-1, 1)], tutup=False, gelung=False)
for jenis, pts in K.celah_: garis(jenis, pts)
def sarang(kaw, jarak, sel, y0, y1, u0, u1, lebar=.0026, mat='plastik'):
    """Jaring sarang lebah di dalam kawasan."""
    a, h = sel; g = []; V, F = [], []
    for r_ in range(-1, int((y1 - y0) / h) + 2):
        for c_ in range(-1, int((u1 - u0) / (1.5 * a)) + 2): x, y = u0 + c_ * 1.5 * a, y0 + (r_ + .5 * (c_ % 2)) * h; g += [((x - a / 2, y), (x + a / 2, y)), ((x + a / 2, y), (x + a, y + h / 2)), ((x + a, y + h / 2), (x + a / 2, y + h))]
    for p, q in g:
        p, q = np.array(p), np.array(q); m = (p + q) / 2
        if m[0] < 0 or kaw(np.array([muka(max(m[0], .002), m[1])]))[0] > -.004: continue
        w = np.array([-(q - p)[1], (q - p)[0]]); w = w / np.linalg.norm(w) * lebar; F.append(tuple(range(len(V), len(V) + 4))); V += [muka(max(0, e[0]), e[1], -jarak) for e in (p - w, q - w, q + w, p + w)]
    dari_muka(kum, mat, V, F, 60)
sarang(K.mulut, .030, (.017, .019), .285, .41, 0, .40, mat='aloi_gelap'); sarang(K.kabus, .026, (.017, .019), .235, .40, .455, .76, mat='aloi_gelap')
# gril buah pinggang: bingkai hitam berkilat dan bilah berkembar
gg = K.B(K.GRIL, 6); gg = np.vstack([gg, gg[:1]]); gc = gg.mean(0)
def bingkai(t):
    i = t * (len(gg) - 1); a = np.array([np.interp(i, range(len(gg)), gg[:, k]) for k in (0, 1)]); d = (a - gc) * [.6, 1.4]; d /= np.linalg.norm(d)
    return [muka(max(.004, u), y, e) for (u, y), e in ((a + d * .001, -.012), (a + d * .001, .006), (a - d * .005, .010), (a - d * .010, .004), (a - d * .010, -.016))]
sapu(kum, 'krom', len(gg) - 1, bingkai, 50, tutup=False)
for i in range(8):
    u0 = .068 + i * .042
    for du in (-.0062, .0062):
        u = u0 + du; ys = [y for y in np.linspace(.50, .68, 60) if K.gril(np.array([muka(u, y)]))[0] < -.004]
        if ys: sapu(kum, 'hitam', 8, lambda t: (lambda y: [muka(u - .0032, y, -.034), muka(u - .0032, y, -.007), muka(u + .0032, y, -.007), muka(u + .0032, y, -.034)])(ys[0] + (ys[-1] - ys[0]) * t))
# lampu depan: dua mata LED (atas bulat, bawah leper), projektor, bilah atas
def mata(u, y, r):
    a = np.radians(np.linspace(-52, 232, 30)); bu = [(r * .94 * cos(x), r * 1.04 * sin(x)) for x in a]; bu += [(-r * .55, -r * 1.02), (r * .55, -r * 1.02)]; bu.append(bu[0])
    q = [muka(u + p[0], y + p[1], -.006) for p in bu]; paip(kum, 'led', q, .0034, 5); c = muka(u, y, 0); n = np.r_[pelan(u)[1], 0][[0, 2, 1]]
    pts = np.array(bu[:-1]); V = [muka(u + p[0] * k, y + p[1] * k, -e) for k, e in ((.93, .010), (.70, .026)) for p in pts]; m = len(pts); dari_muka(kum, 'aloi_gelap', V, [(j, (j + 1) % m, m + (j + 1) % m, m + j) for j in range(m)], 40)
    bola(kum, 'kaca', c - n * .030, r * .66); ring = [muka(u + r * .70 * cos(x), y + r * .72 * sin(x), -.020) for x in np.linspace(0, 2 * pi, 25)]; paip(kum, 'satin', ring, .0028, 5)
mata(.626, .610, .040); mata(.788, .624, .048)
jalur(kum, 'led', [(.500, .641), (.557, .650), (.708, .669), (.867, .684), (.985, .685)], lambda s: .0055 - .003 * s, -.005, .010, 30)
jalur(kum, 'satin', [(.415, .612), (.500, .612), (.560, .606)], .014, -.020, .010, 8)
for k in range(4): y = .664 - k * .013; jalur(kum, 'satin', [(.862 + k * .002, y - .004), (.955 - k * .016, y + .004)], .0050, -.012, .010, 6)
jalur(kum, 'aloi_gelap', [(.535, .580), (.620, .562), (.751, .567), (.860, .598), (.945, .634)], .010, -.010, .010, 20)
# lampu belakang: bar LED bentuk L, bahagian luar dan dalam terpisah di tepi but
for p, h in (([(.592, .858), (.720, .862), (.812, .852), (.845, .822), (.812, .775)], .011), ([(.588, .782), (.700, .786), (.778, .788)], .010), ([(.584, .744), (.700, .746), (.766, .752)], .010), ([(.345, .776), (.440, .772), (.535, .772)], .010), ([(.352, .742), (.440, .736), (.533, .734)], .010)): jalur(kum, 'merah_led', p, h, -.007, .010, 24, True)
jalur(kum, 'putih', [(.395, .806), (.525, .814)], .018, -.012, .008, 6, True); jalur(kum, 'merah', [(.592, .824), (.740, .826)], .030, -.013, .008, 10, True); jalur(kum, 'merah', [(.36, .712), (.530, .708)], .014, -.012, .008, 8, True)
jalur(kum, 'cat', [(.563, .853), (.552, .765), (.545, .700)], .070, .0005, .012, 8, True) if 0 else None
garis('buntut', [(.565, .880), (.556, .829), (.549, .745), (.541, .690)], .0032, 'celah', .0008)
# lambang: cincin krom, empat suku biru dan putih
def lambang(c, n, r, kk):
    n = np.array(n, float); n /= np.linalg.norm(n); X = np.array([1., 0, 0]); Y = np.cross(n, X); Y = Y if Y[1] > 0 else -Y; g = lambda a, k, e: np.array(c) + X * r * k * cos(a) + Y * r * k * sin(a) + n * e
    a = np.linspace(0, 2 * pi, 41); sapu(kk, 'krom', 40, lambda t: [g(t * 2 * pi, k, e) for k, e in ((1, -.004), (1, .003), (.95, .005), (.90, .003))], 40, tutup=False, gelung=False); sapu(kk, 'hitam', 40, lambda t: [g(t * 2 * pi, k, .0032) for k in (.91, .62)], tutup=False, gelung=False)
    sapu(kk, 'krom', 40, lambda t: [g(t * 2 * pi, k, .0036) for k in (.64, .59)], tutup=False, gelung=False)
    for i in range(4): dari_muka(kk, 'biru_muda' if i % 2 else 'putih', [g(0, 0, .0040)] + [g(i * pi / 2 + j * pi / 16, .60, .0036) for j in range(9)], [(0, j + 1, j + 2) for j in range(8)])
h = sinar((0.004, 2, 2.012), (0, -1, 0)); lambang((0, h[0][1] + .001, 2.012), h[1], .041, unik); h = sinar((.004, .872, -3), (0, 0, 1)); lambang((0, .872, h[0][2] - .001), h[1], .041, unik)
# bibir bumper depan, skirt, penjuru bumper belakang, bibir but
def bibir_dpn(t):
    u = t * .93; y0 = np.interp(u, [0, .36, .42, .50, .72, .80, .93], [.232, .226, .222, .196, .188, .182, .180]); return [muka(u, y0 + a, e) for a, e in ((.022, -.010), (.006, .008), (-.006, .008), (-.014, -.004), (-.014, -.07))]
sapu(kum, 'cat', 44, bibir_dpn)
def skirt(t): z = 1.045 - t * 2.055; return [sisi(z, .245, .004), sisi(z, .222, .007), sisi(z, .200, .004), sisi(z, .186, -.010), np.array([.70, .186, z])]
sapu(kum, 'cat', 40, skirt)
def bibir_blk(t):
    u = .36 + t * .72; y0 = np.interp(u, [.36, .60, .66, .74, .90, 1.08], [.262, .246, .215, .196, .200, .206]); e0 = np.interp(u, [.36, .60, .63, .68, 1.08], [-.016, -.014, .004, .008, .002]); return [muka(u, y0 + a, e0 + e, True) for a, e in ((.075, -.004), (.030, .002), (.0, .002), (-.006, -.006), (-.006, -.09))]
sapu(kum, 'cat', 36, bibir_blk)
bz = lambda x: float(np.interp(x, [0, .15, .34, .48, .56], [-2.222, -2.214, -2.190, -2.146, -2.098])); by = lambda x: bumbung(x, bz(x) + .040)[1]
sapu(kum, 'cat', 30, lambda t: (lambda x, f: [np.array([x, by(x) + a * f - (1 - f) * .004, bz(x) + b2]) for a, b2 in ((-.004, .055), (.009, .012), (.017, -.010), (.012, -.017), (-.012, -.014))])(t * .575, 1 - float(lic(.86, 1, t)) * .9), 40)
garis('atas', [(x, bz(x) + .058) for x in np.linspace(0, .560, 9)], .0030, 'celah', .0015)
# difuser dan empat ekzos
for u in (.075, .165, .255): sapu(kum, 'hitam', 4, lambda t: [muka(u + s, .318 - .012 * (u > .2) - .050 * t, -.012 + e * t, True) for s, e in ((-.004, 0), (-.004, .020), (.004, .020), (.004, 0))])
for x in (.318, .428):
    pusing(kum, 'krom', [(.040, -2.05), (.0425, -2.262), (.0425, -2.272), (.039, -2.274), (.037, -2.262), (.036, -2.12)], 28, 40, (x, .232, 0), 'z'); pusing(kum, 'celah', [(.036, -2.12), (.0, -2.12)], 20, 40, (x, .232, 0), 'z')
# corong spatbor dengan bilah dan lencana M
sapu(kum, 'krom', 14, lambda t: (lambda z, h: [sisi(z, .604 - h, -.016), sisi(z, .604 - h * .7, .003), sisi(z, .604 + h * .7, .003), sisi(z, .604 + h, -.016)])(1.046 - .215 * t, .011 - .004 * t))
for i, m in enumerate(('biru_muda', 'biru', 'merah_m')): z = .955 - i * .016; dari_muka(kum, m, [sisi(z - a + b2, y, .0045) for a, b2, y in ((0, 0, .5965), (.013, 0, .5965), (.013, -.004, .6115), (0, -.004, .6115))], [(0, 1, 2, 3)])
# cermin sisi M: badan cat, bawah hitam, dua tangkai
def cermin_sisi(y0, y1, z1, kecut, mat):
    """Keratan (y, z) disapu dari badan ke hujung: muka belakang rata, depan melengkung."""
    def t(s):
        x = .772 + s * .222; f = 1 - kecut * s ** 2.6 - .10 * (1 - s) ** 3; h = .5 * (y1 - y0) * f; ym = .5 * (y0 + y1) + .010 * s - .012 * s ** 3; zb = .283 + .030 * s ** 2; d = (z1 - .283) * (1 - .62 * s ** 2.2)
        return [np.array([x, ym + h * np.sign(sin(a)) * abs(sin(a)) ** .62, zb + (d * cos(a) ** .75 if cos(a) > 0 else .006 * cos(a))]) for a in np.linspace(-pi, pi, 25)[:-1]]
    sapu(kum, mat, 14, t, 50)
cermin_sisi(.902, 1.034, .425, .42, 'cat'); cermin_sisi(.896, .926, .420, .30, 'hitam')
sapu(kum, 'krom', 10, lambda s: (lambda x, h: [np.array([x, .968 + .010 * s - h, .2765 + .030 * s * s]), np.array([x, .972 + .010 * s + h, .2765 + .030 * s * s])])(.795 + .175 * s, .046 * (1 - .40 * s ** 2.6)), tutup=False, gelung=False)
sapu(kum, 'hitam', 8, lambda t: [np.array([.735 + t * .105, .885 + t * .026 + a * (1 - .3 * t), .420 - t * .050 + b2 * (1 - .3 * t)]) for a, b2 in ((-.016, -.045), (.014, -.045), (.018, .040), (-.014, .045))])
# pemegang pintu pada garis bahu
for z, y in ((-.155, .787), (-.978, .846)):
    sapu(kum, 'cat', 14, lambda t: [sisi(z - .105 + .21 * t, y - (t - .5) * -.016 + 0.0185 * cos(k * pi / 5), -.004 + .046 * sin(pi * t) ** .4 * max(0, sin(k * pi / 5))) for k in range(6)], 60)
    q = [(z + .085 * cos(a), y - .085 * cos(a) * .09 + .031 * sin(a)) for a in np.linspace(0, 2 * pi, 25)[:-1]]; dari_muka(kum, 'rumah', [sisi(*p, .0014) for p in q], [tuple(range(24))])
# sirip antena
def sirip(t):
    z = -.985 - t * .165; h = .062 * float(lic(-.05, .95, t)) + .004; w = .026 * (1 - .45 * t) * float(lic(-.10, .25, t)); y = bumbung(0, z)[1] - .002; return [np.array([w * cos(a), y + h * sin(a) ** .8, z + .035 * t * sin(a) * -.3]) for a in np.linspace(0, pi / 2, 7)]
sapu(kum, 'karbon', 14, sirip, 40, gelung=False)
# lantai, ruang roda, bibir spatbor, angkup brek
dari_muka(kum, 'celah', [(0, .24, 1.95), (.60, .21, 1.80), (.60, .20, -1.80), (0, .27, -2.10)], [(0, 1, 2, 3)])
for w in (1.420, -1.434):
    def telaga(t):
        a = -pi / 2 - .06 + (pi + .12) * t; y, z = RY + .358 * cos(a), w + .358 * sin(a); x = pokok0.ray_cast(Vector((1.5, max(y, .245), z)), Vector((-1, 0, 0)))[0][0] - .012; return [np.array([x, y, z]), np.array([.50, y, z]), np.array([.50, RY + .05 * cos(a), w + .05 * sin(a)])]
    sapu(kum, 'celah', 40, telaga, 60, tutup=False, gelung=False)
    def bibir(t):
        a = -pi / 2 - .16 + (pi + .32) * t; y, z = RY + .3515 * cos(a), w + .3515 * sin(a); x = pokok0.ray_cast(Vector((1.5, max(y, .245), z)), Vector((-1, 0, 0)))[0][0] + .0165 * float(lic(.12, .22, y)); q = np.array([x, y, z]); return [q, q - np.array([.05, 0, 0])]
    sapu(kum, 'cat', 48, bibir, tutup=False, gelung=False); c = RZ if w > 0 else -RZ; s_ = -1 if w > 0 else 1
    pusing(kum, 'angkup', [(.118, .790), (.178, .790), (.190, .798), (.190, .812), (.176, .824), (.122, .824), (.118, .815)], 14, 40, (0, RY, c), a0=s_ * pi * .30, a1=s_ * pi * .66)
# plat nombor belakang, lencana M3 (tidak dicermin)
c = muka(0, .750, .016, True); kotak(unik, 'hitam', c + [0, 0, .004], (.520, .104, .020), .003); teks(unik, 'BMW  M3', .098, c + [0, -.002, -.0072], -1, .0022, lebar=.92)
q = muka(.292, .826, .003, True); teks(unik, 'M3', .040, np.array([.292, .826, q[2]]), -1, .003, 'krom', .25)
for i, m in enumerate(('biru_muda', 'biru', 'merah_m')): kotak(unik, m, np.array([.332 - i * .0085 + .012, .826, muka(.332, .826, .002, True)[2]]), (.0065, .026, .003), 0)
# pengelap cermin
for x0, x1, z0 in ((-.56, .08, .745), (-.02, .56, .735)):
    def lap(t): x = x0 + (x1 - x0) * t; z = .790 - abs(x) ** 2 * .30 - .030 * t - .012; p = bumbung(abs(x), z); return np.array([x, p[1] + .008, z])
    paip(unik, 'celah', [lap(t) for t in np.linspace(0, 1, 12)], .006, 5)

# ---------------------------------------------------------------- roda 19", lima jejari berkembar (x keluar)
rd = Kumpul(); NA = 64
luar = [(.258, .094), (.263, .101), (.268, .1035), (.272, .102), (.280, .1055), (.290, .1080), (.296, .1090), (.301, .1072), (.309, .1030), (.3165, .0965), (.3205, .088)]
pusing(rd, 'dinding', luar, NA); pusing(rd, 'tayar', [(a, -b) for a, b in luar[::-2]], NA); pusing(rd, 'alur', [(.3205, -.088), (.3214, -.06), (.3218, 0), (.3214, .06), (.3205, .088)], NA)
for a, b2 in ((-.058, -.031), (-.0245, -.003), (.003, .0245), (.031, .058)): hh = lambda x: .3265 - .45 * x * x; pusing(rd, 'tayar', [(.3215, a), (hh(a), a + .002), (hh(b2), b2 - .002), (.3215, b2)], NA)
for s in (-1, 1):       # blok bahu
    for i in range(NA):
        a0, a1 = (i + .10) * 2 * pi / NA, (i + .86) * 2 * pi / NA; V = []
        for R, x in ((.3250, .062), (.3235, .078), (.3200, .0895), (.3115, .0985)): V += [(s * x, R * cos(a + (x - .062) * 1.2), R * sin(a + (x - .062) * 1.2)) for a in (a0, a1)]
        V += [(x, y * .97, z * .97) for x, y, z in (V[0], V[1], V[4], V[5])]; dari_muka(rd, 'tayar', V, [(0, 1, 3, 2), (2, 3, 5, 4), (4, 5, 7, 6), (0, 2, 4, 10, 8), (1, 3, 5, 11, 9)], 30)
pusing(rd, 'aloi_gelap', [(.250, .090), (.238, .078), (.228, .03), (.228, -.095)], 56); pusing(rd, 'aloi', [(.2585, .094), (.2600, .1000), (.2555, .1030), (.2500, .1000), (.2465, .0900), (.2400, .0800)], 64, 50)
pusing(rd, 'cakera', [(.185, -.004), (.185, .006), (.085, .006)], 48); pusing(rd, 'aloi_gelap', [(.085, .006), (.080, .034), (.0, .034)], 24)
def jejari(a, s):
    """Satu bilah daripada pasangan: s = -1/+1, bengkok sedikit supaya pasangan membuka ke rim."""
    ca, sa = cos(a), sin(a); off = lambda t: s * (.0145 + .0150 * t ** 1.4); L = lambda t: .0098 - .0024 * sin(pi * min(1, t * 1.15)) + .0045 * float(lic(.82, 1, t))
    def p(t, w, d): r = .044 + .204 * t; w = w + off(t); return np.array([.052 + .040 * float(lic(0, 1, t)) - .010 * sin(pi * t) + d, r * ca - w * sa, r * sa + w * ca])
    sapu(rd, 'aloi', 9, lambda t: [p(t, -L(t) - .003, -.008), p(t, -L(t), 0), p(t, L(t), 0), p(t, L(t) + .003, -.008)], 40, tutup=False, gelung=False)
    sapu(rd, 'aloi_gelap', 9, lambda t: [p(t, L(t) + .003, -.008), p(t, L(t) + .006, -.040), p(t, -L(t) - .006, -.040), p(t, -L(t) - .003, -.008)], 40, tutup=False, gelung=False)
for i in range(5):
    a = i * 2 * pi / 5
    for s in (-1, 1): jejari(a, s)
    ca, sa = cos(a + pi / 5), sin(a + pi / 5); pusing(rd, 'celah', [(.0075, .0560), (.0, .0580)], 10, pusat=(0, .056 * ca, .056 * sa)); 
pusing(rd, 'aloi', [(.076, .030), (.074, .050), (.066, .0575), (.040, .0600)], 40, 40); pusing(rd, 'aloi_gelap', [(.040, .0600), (.038, .0560), (.034, .0560)], 32); pusing(rd, 'hitam', [(.034, .0560), (.033, .0640), (.029, .0660), (.0, .0665)], 32)
for i in range(4): dari_muka(rd, 'biru_muda' if i % 2 else 'putih', [(.0672, 0, 0)] + [(.0672, .020 * cos(i * pi / 2 + j * pi / 12), .020 * sin(i * pi / 2 + j * pi / 12)) for j in range(7)], [(0, j + 1, j + 2) for j in range(6)])

# ---------------------------------------------------------------- pintu dan but: muka dalam, tepi; butiran luar ikut panelnya
for b_, tebal in ((1, .060), (2, .060), (3, .030)):
    for m, k in (('kaca', milik == IDX['kaca_sisi']), ('dalam', milik != IDX['kaca_sisi'])):
        q = T[(BHG == b_) & k]
        if len(q): kulit[b_].tambah(D - N * (.004 if m == 'kaca' else tebal), -N, q, m)
for b_, pts in ((1, pintu.DPN), (2, pintu.BLK)): pintu.tepi_pintu(kulit[b_], pts, sisi, .058, 'cat')
kbn = Kumpul(); pintu.kabin(kbn, sisi)
def asing(k, boleh):
    """Pecahkan butiran ikut panel. Garis celah kekal pada badan."""
    o = [Kumpul() for _ in range(4)]
    for p, n, t, m in k.b:
        c = p[t].mean(1); bh = np.zeros(len(t), int) if m == 'garis' else pintu.kumpul(c)
        if m != 'garis': bh[(np.abs(c[:, 0]) < .60) & (c[:, 2] < -2.0) & (c[:, 1] > .615) & (np.abs(c[:, 0]) < np.where(c[:, 1] > .93, .60, K.xbut(c[:, 1])))] = 3
        for b_ in np.unique(bh): o[b_ if b_ in boleh else 0].tambah(p, n, t[bh == b_], m)
    return o
bt = asing(kum, (1, 2, 3)); un = asing(unik, (3,))
for b_ in (1, 2, 3): kulit[b_].b += bt[b_].b
kulit, kum, unik = kulit, bt[0], un[0]

# ---------------------------------------------------------------- gabung, bayang sekeliling, eksport
def padat(k):
    o = {}; 
    P, N, M, T = [], [], [], []; n = 0
    for p, nn, t, m in k.b:
        g, inv = np.unique(t, return_inverse=True); q = np.c_[np.round(p[g] / 2e-5), np.round(nn[g] * 100)]
        _, i, j = np.unique(q, axis=0, return_index=True, return_inverse=True); t = j.reshape(-1)[inv.reshape(-1)].reshape(-1, 3); t = t[(t[:, 0] != t[:, 1]) & (t[:, 1] != t[:, 2]) & (t[:, 0] != t[:, 2])]
        P.append(p[g][i]); N.append(nn[g][i]); M.append(np.full(len(i), NAMA.index(m))); T.append(t + n); n += len(i)
    return np.vstack(P), np.vstack(N), np.concatenate(M), np.vstack(T)
J = [padat(k) for k in (kulit[0], rd, kanta[0], unik, kum, kulit[1], kulit[2], kulit[3], kanta[1], un[3], kbn)]
def dunia():
    V, F, n = [], [], 0
    def t(p, f):
        nonlocal n; V.append(p); F.append(f + n); n += len(p)
    for s in (1, -1):
        t(J[0][0] * [s, 1, 1], J[0][3]); t(J[4][0] * [s, 1, 1], J[4][3])
        for i in (5, 6, 7): t(J[i][0] * [s, 1, 1], J[i][3])
        for w in (RZ, -RZ): t(J[1][0] * [s, 1, 1] + [s * RX, RY, w], J[1][3])
    t(J[3][0], J[3][3]); t(J[9][0], J[9][3]); t(np.array([[-9, 0, -9], [9, 0, -9], [9, 0, 9], [-9, 0, 9.]]), np.array([[0, 1, 2], [0, 2, 3]]))
    return BVHTree.FromPolygons(np.vstack(V).tolist(), np.vstack(F).tolist())
pd = dunia(); rng = np.random.default_rng(3); H = 40; u = (np.arange(H) + .5) / H; ph = pi * (1 + 5 ** .5) * np.arange(H); hemi = np.c_[np.sqrt(u) * np.cos(ph), np.sqrt(u) * np.sin(ph), np.sqrt(1 - u)]
def ao(P, N):
    o = np.ones(len(P)); N = N / (np.linalg.norm(N, axis=1)[:, None] + 1e-12); a = np.where(np.abs(N[:, 1:2]) < .9, [[0, 1, 0]], [[1, 0, 0]]); X = np.cross(a, N); X /= np.linalg.norm(X, axis=1)[:, None]; Y = np.cross(N, X)
    for i in range(len(P)):
        D = hemi[:, 0:1] * X[i] + hemi[:, 1:2] * Y[i] + hemi[:, 2:] * N[i]; s = P[i] + N[i] * .004; c = 0
        for d in D:
            h = pd.ray_cast(s, d, .9)
            if h[3] is not None: c += 1 - (h[3] / .9) ** .7
        o[i] = 1 - c / H
    return o
nama = ['badan', 'roda', 'kanta', 'lain', 'butiran', 'pintu_dpn', 'pintu_blk', 'but', 'kanta_but', 'lain_but', 'kabin']; buf = [struct.pack('<i', len(J))]
for i, (P, N, M, T) in enumerate(J):
    print(nama[i], len(P), len(T), {NAMA[k]: int((M == k).sum()) for k in np.unique(M)}); assert len(P) < 65536; A = np.ones(len(P)) if i in (2, 8) else np.full(len(P), .75) if i == 10 or '--laju' in sys.argv else ao(P + ([RX, RY, RZ] if i == 1 else [0, 0, 0]), N)
    A[np.isin(M, [NAMA.index('dalam')])] = .75
    W = np.array([BAHAN[n][0] for n in NAMA])[M]; E = np.array([[BAHAN[n][1], BAHAN[n][2], BAHAN[n][3], BAHAN[n][4]] for n in NAMA], float)[M]
    Z = np.zeros(len(P), dtype=[('p', '<f4', 3), ('n', 'i1', 4), ('w', 'u1', 4), ('b', 'u1', 4)]); Z['p'] = P; Z['n'][:, :3] = np.clip(np.round(N / (np.linalg.norm(N, axis=1)[:, None] + 1e-12) * 127), -127, 127)
    Z['w'][:, :3] = np.round(np.sqrt(W) * 255); Z['w'][:, 3] = np.round(A * 255); Z['b'] = np.round(E * 255)
    buf += [struct.pack('<ii', len(P), T.size), Z.tobytes(), T.astype('<u2').tobytes()]; print(nama[i], 'bucu', len(P), 'segi tiga', len(T))
    m = bpy.data.meshes.new(nama[i]); m.from_pydata([(p[0], -p[2], p[1]) for p in P], [], T.tolist())
    for n in NAMA:
        mt = bpy.data.materials.get(n) or bpy.data.materials.new(n); mt.diffuse_color = (*BAHAN[n][0], 1); mt.use_nodes = True; bs = mt.node_tree.nodes['Principled BSDF']; bs.inputs['Base Color'].default_value = (*BAHAN[n][0], 1); bs.inputs['Roughness'].default_value = 1 - .9 * BAHAN[n][2]; bs.inputs['Metallic'].default_value = BAHAN[n][4] * (n != 'kanta_merah'); m.materials.append(mt)
    m.polygons.foreach_set('material_index', M[T[:, 0]]); m.polygons.foreach_set('use_smooth', np.ones(len(T), bool)); m.normals_split_custom_set_from_vertices([(n[0], -n[2], n[1]) for n in N])
    for s, x, w in ([(1, 0, 0), (-1, 0, 0)] if i in (0, 2, 4, 5, 6, 7, 8, 10) else [(1, 0, 0)] if i in (3, 9) else [(s, s * RX, w) for s in (1, -1) for w in (RZ, -RZ)]):
        o = bpy.data.objects.new(nama[i], m); bpy.context.collection.objects.link(o); o.scale.x = s; o.location = (x, -w, RY if i == 1 else 0)
open(os.path.join(ASET, 'm3.bin'), 'wb').write(b''.join(buf)); ob.hide_set(True); ob.hide_render = True; ob.name = 'Sangkar (subdivision)'
if 1: bpy.ops.wm.save_as_mainfile(filepath=os.path.join(DIR, 'm3.blend'), compress=True)
