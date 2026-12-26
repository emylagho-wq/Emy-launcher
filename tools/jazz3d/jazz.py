"""Bina Honda Jazz (GK facelift, bodykit Mugen) dalam Blender dan eksport ke app.
Guna:  python jazz.py            (perlukan: pip install bpy numpy)
Hasil: ../../app/src/main/assets/kereta/jazz.bin dan jazz.blend"""
import os, sys, struct
import bpy, numpy as np
from math import sin, cos, pi
from mathutils import Vector
from mathutils.bvhtree import BVHTree
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import badan, bentuk as K
from potong import haluskan, kontur, bulatkan
DIR = os.path.dirname(os.path.abspath(__file__)); ASET = os.path.join(DIR, '../../app/src/main/assets/kereta')
lic = lambda a, b, x: (lambda t: t * t * (3 - 2 * t))(np.clip((x - a) / (b - a), 0, 1))

# bahan: warna linear, cat badan, kilat, cahaya sendiri, logam
BAHAN = dict(cat=((1, 1, 1), 1, .9, 0, 0), plastik=((.012, .012, .013), 0, .25, 0, 0), hitam=((.006, .006, .007), 0, .85, 0, 0), kaca=((.004, .005, .006), 0, 1, 0, 0),
    krom=((.62, .64, .67), 0, .95, 0, 1), satin=((.36, .37, .39), 0, .6, 0, 1), celah=((.002, .002, .002), 0, 0, 0, 0), reflektor=((.20, .21, .23), 0, .85, 0, 1), garis=((.075, .080, .090), 0, .1, 0, 0), rumah=((.020, .022, .025), 0, .5, 0, 0), led=((.85, .92, 1), 0, .5, 1, 0),
    merah=((.16, .006, .008), 0, .6, .12, 0), merah_led=((1, .02, .02), 0, .5, 1, 0), oren=((.75, .22, .02), 0, .5, .05, 0), putih=((.75, .76, .78), 0, .2, 0, 0), tayar=((.010, .010, .011), 0, .10, 0, 0),
    aloi=((.62, .63, .65), 0, .75, 0, .55), aloi_hitam=((.008, .008, .009), 0, .6, 0, 0), cakera=((.25, .25, .26), 0, .5, 0, 1), kanta=((.6, .7, .8), 0, 1, 0, 0), kanta_merah=((.40, .012, .016), 0, 1, .10, 1))
NAMA = list(BAHAN); RX = .728   # tengah roda dari garis tengah kereta

class Kumpul:
    def __init__(s): s.b = []
    def tambah(s, P, N, T, m): s.b.append((np.asarray(P, float), np.asarray(N, float), np.asarray(T, int), m))

def sapu(kum, mat, n, titik, keras=35, tutup=True, gelung=True):
    """Sapu keratan sepanjang laluan. titik(t) -> [(x,y,z)...]"""
    R = np.array([titik(i / n) for i in range(n + 1)], float); m = R.shape[1]; F = []
    for i in range(n):
        for j in range(m if gelung else m - 1): F.append((i * m + j, i * m + (j + 1) % m, (i + 1) * m + (j + 1) % m, (i + 1) * m + j))
    if tutup and gelung: F += [tuple(range(m)), tuple(n * m + j for j in range(m))[::-1]]
    dari_muka(kum, mat, R.reshape(-1, 3), F, keras)

def dari_muka(kum, mat, V, F, keras=35):
    me = bpy.data.meshes.new('t'); me.from_pydata([(p[0], -p[2], p[1]) for p in V], [], F); me.validate(); dari_mesh(kum, mat, me, keras)

def dari_mesh(kum, mat, me, keras=35, geser=(0, 0, 0)):
    import bmesh
    b = bmesh.new(); b.from_mesh(me); bmesh.ops.remove_doubles(b, verts=b.verts, dist=1e-5); bmesh.ops.recalc_face_normals(b, faces=b.faces); bmesh.ops.triangulate(b, faces=b.faces); b.to_mesh(me); b.free()
    for p in me.polygons: p.use_smooth = True
    me.set_sharp_from_angle(angle=np.radians(keras)); cn = me.corner_normals; n = len(me.loops)
    vi = np.zeros(n, int); me.loops.foreach_get('vertex_index', vi); co = np.zeros(len(me.vertices) * 3); me.vertices.foreach_get('co', co); co = co.reshape(-1, 3)[vi]
    no = np.zeros(n * 3); cn.foreach_get('vector', no); no = no.reshape(-1, 3)
    tukar = lambda a: np.c_[a[:, 0], a[:, 2], -a[:, 1]]
    kum.tambah(tukar(co) + np.array(geser), tukar(no), np.arange(n).reshape(-1, 3), mat); bpy.data.meshes.remove(me)

def objek_mesh(ob):
    d = bpy.context.evaluated_depsgraph_get(); me = bpy.data.meshes.new_from_object(ob.evaluated_get(d)); bpy.data.objects.remove(ob); return me

def kotak(kum, mat, c, s, bevel=.004, fungsi=None, seg=2, sub=0):
    bpy.ops.mesh.primitive_cube_add(size=1); ob = bpy.context.object; ob.scale = (s[0], s[2], s[1]); bpy.ops.object.transform_apply(scale=True)
    if sub:
        m = ob.modifiers.new('s', 'SUBSURF'); m.levels = sub
    elif bevel:
        m = ob.modifiers.new('b', 'BEVEL'); m.width = bevel; m.segments = seg
    me = objek_mesh(ob)
    for v in me.vertices:
        p = [v.co.x, v.co.z, -v.co.y]
        if fungsi: p = fungsi(*p)
        v.co = (p[0] + c[0], -(p[2] + c[2]), p[1] + c[1])
    dari_mesh(kum, mat, me)

def paip(kum, mat, pts, r, seg=6):
    pts = np.array(pts, float); n = len(pts)
    def t(u):
        i = int(round(u * (n - 1))); d = pts[min(n - 1, i + 1)] - pts[max(0, i - 1)]; d /= np.linalg.norm(d); a = np.cross(d, (0, 1, 0) if abs(d[1]) < .9 else (1, 0, 0)); a /= np.linalg.norm(a); b = np.cross(d, a)
        return [pts[i] + r * (cos(k * 2 * pi / seg) * a + sin(k * 2 * pi / seg) * b) for k in range(seg)]
    sapu(kum, mat, n - 1, t, 60)

def pusing(kum, mat, prof, seg=48, keras=30, pusat=(0, 0, 0), paksi='x', a0=0, a1=2 * pi):
    """Badan putaran. prof: [(jejari, sepanjang paksi)]"""
    def t(u):
        a = a0 + (a1 - a0) * u; c = pusat
        return [((x + c[0], r * cos(a) + c[1], r * sin(a) + c[2]) if paksi == 'x' else (r * sin(a) + c[0], r * cos(a) + c[1], x + c[2])) for r, x in prof]
    sapu(kum, mat, seg, t, keras, tutup=False, gelung=False)

# ---------------------------------------------------------------- badan
bpy.ops.wm.read_factory_settings(use_empty=True)
ob = badan.bina_sangkar()
me = bpy.data.meshes.new_from_object(ob.evaluated_get(bpy.context.evaluated_depsgraph_get()))
import bmesh
b = bmesh.new(); b.from_mesh(me)
b.normal_update(); bmesh.ops.delete(b, geom=[f for f in b.faces if f.calc_center_median().x < 0], context='FACES')
bmesh.ops.triangulate(b, faces=b.faces); b.verts.index_update()
P = np.array([(v.co.x, v.co.z, -v.co.y) for v in b.verts]); N = np.array([(v.normal.x, v.normal.z, -v.normal.y) for v in b.verts]); T = np.array([[v.index for v in f.verts] for f in b.faces]); b.free()
N[np.abs(P[:, 0]) < 1e-5, 0] = 0; N /= np.linalg.norm(N, axis=1)[:, None]
pokok = BVHTree.FromPolygons([Vector(p) for p in P], T.tolist())
print('badan asas', len(T))

# (sdf, bahan, dalam, lebar dinding)
KAWASAN = [('gril', K.gril, 'celah', .034, .0055), ('lampu', K.lampu, 'rumah', .034, .0055), ('mulut', K.mulut, 'celah', .050, .008), ('kabus', K.kabus, 'plastik', .040, .008),
    ('kaca_dpn', K.kaca_dpn, 'kaca', 0, 0), ('cermin_dpn', K.cermin_dpn, 'hitam', .003, .0055), ('kaca_blk', K.kaca_blk, 'kaca', 0, 0), ('cermin_blk', K.cermin_blk, 'hitam', .003, .0055),
    ('kaca_sisi', K.kaca_sisi, 'kaca', .006, .006), ('tingkap', K.tingkap, 'hitam', .003, .0055), ('lampu_blk', K.lampu_blk, 'rumah', .026, .0055), ('jalur_blk', K.jalur_blk, 'merah', 0, 0),
    ('poket', K.poket, 'plastik', .028, .008), ('lekuk', K.lekuk, 'cat', .022, .020), ('difuser', K.difuser, 'plastik', .010, .006)]
semua = lambda Q: (lambda A: A[np.arange(len(Q)), np.abs(A).argmin(1)])(np.array([K.roda(Q)] + [f(Q) for _, f, *_ in KAWASAN] + [f(Q) for f in K.LIPATAN]).T)
P, N, T = haluskan(P, N, T, semua, .022, 2)
P, N, T = kontur(P, N, T, K.roda); T = T[K.roda(P[T].mean(1)) > 0]
for f in K.LIPATAN: P, N, T = kontur(P, N, T, f)
for nama, f, mat, dalam, w in KAWASAN:
    P, N, T = kontur(P, N, T, f)
    if w: P, N, T = kontur(P, N, T, lambda Q: f(Q) + w)
C = P[T].mean(1); milik = np.full(len(T), -1)
for i in range(len(KAWASAN) - 1, -1, -1): milik[KAWASAN[i][1](C) < 0] = i
kulit, kum, kanta, unik = Kumpul(), Kumpul(), Kumpul(), Kumpul()
# relief: anjak permukaan, normal dikira tepat bagi setiap bucu segi tiga supaya lipatan kekal tajam
P2 = P + N * K.relief(P)[:, None]; pokok0 = pokok
def normal_relief(q):
    Q = (P[q] * .8 + P[q].mean(1)[:, None] * .2).reshape(-1, 3); n = N[q].reshape(-1, 3); e = 4e-4
    a = np.where(np.abs(n[:, 1:2]) < .9, [[0, 1, 0]], [[1, 0, 0]]); X = np.cross(a, n); X /= np.linalg.norm(X, axis=1)[:, None]; Y = np.cross(n, X)
    d0 = K.relief(Q); g = X * ((K.relief(Q + X * e) - d0) / e).clip(-2.5, 2.5)[:, None] + Y * ((K.relief(Q + Y * e) - d0) / e).clip(-2.5, 2.5)[:, None]
    n = n - g; n /= np.linalg.norm(n, axis=1)[:, None]; r = q.reshape(-1)
    for _ in range(2):      # satukan normal bucu yang hampir sama (kawasan licin); lipatan kekal berasingan
        m = np.zeros_like(P); np.add.at(m, r, n); m /= np.linalg.norm(m, axis=1)[:, None] + 1e-12; k = (n * m[r]).sum(1) > .992; n[k] = m[r][k]
    return n
sudut = lambda A, q: (A[q].reshape(-1, 3), np.arange(q.size).reshape(-1, 3))
# kanta jernih ialah permukaan asal, sebelum lampu dibenamkan
for i, m in ((1, 'kanta'), (10, 'kanta_merah'), (11, 'kanta_merah')):
    q = T[milik == i]; kanta.tambah(P2 + N * (.0015 if i == 11 else -.0015), N, q, m)
geser = np.zeros(len(P)); dinding = np.zeros(len(T), bool)
for i, (nama, f, mat, dalam, w) in enumerate(KAWASAN):
    if not dalam: continue
    v = f(P); geser = np.maximum(geser, dalam * np.clip((-v - 1.1e-3) / (w - 2.2e-3), 0, 1)); dinding |= (milik == i) & (f(C) > -w)
D = P2 - N * geser[:, None]
for i in range(-1, len(KAWASAN)):
    for d in (False, True):
        q = T[(milik == i) & (dinding == d)]
        if not len(q): continue
        m = 'cat' if i < 0 else KAWASAN[i][2]
        if d and i >= 0:
            m = {'gril': 'hitam', 'lampu': 'hitam', 'mulut': 'hitam', 'kabus': 'hitam', 'lampu_blk': 'hitam', 'kaca_sisi': 'hitam', 'poket': 'cat'}.get(KAWASAN[i][0], m)
            A = D[q]; n = np.cross(A[:, 1] - A[:, 0], A[:, 2] - A[:, 0]); s = np.sign((n * N[q].mean(1)).sum(1)); acc = np.zeros_like(D); n *= s[:, None]
            for k in range(3): np.add.at(acc, q[:, k], n)
            acc /= np.linalg.norm(acc, axis=1)[:, None] + 1e-15; kulit.tambah(D, acc, q, m)
        else: A, t = sudut(D, q); kulit.tambah(A, normal_relief(q), t, m)
pokok = BVHTree.FromPolygons([Vector(p) for p in P2], T.tolist())   # permukaan siap untuk letak bahagian kecil
print('badan dipotong', len(T))

# ---------------------------------------------------------------- pembantu letak atas permukaan
def sinar(o, d, jauh=False):
    o, d = Vector(o), Vector(d).normalized(); h = pokok.ray_cast(o, d); return h if h[0] else (o + d * .3, -d, 0, .3)
PEL = np.array(badan.PELAN)
def pelan(u, blk=False):
    pl = PEL[::-1] if blk else PEL; s = np.r_[0, np.cumsum(np.hypot(*np.diff(pl, axis=0).T))]
    p = np.array([np.interp(u, s, pl[:, 0]), np.interp(u, s, pl[:, 1])]); a = np.array([np.interp(max(0, u - .05), s, pl[:, 0]), np.interp(max(0, u - .05), s, pl[:, 1])]); c = np.array([np.interp(u + .05, s, pl[:, 0]), np.interp(u + .05, s, pl[:, 1])])
    t = c - a; n = np.array([-t[1], t[0]]) if not blk else np.array([t[1], -t[0]]);
    if u < 1e-6: n = np.array([0, -1. if blk else 1.])
    return p, n / np.linalg.norm(n)
def muka(u, y, luar=0., blk=False):
    p, n = pelan(u, blk); h = sinar((max(p[0] + n[0] * .3, .004), max(y, .33 if blk else .225), p[1] + n[1] * .3), (-n[0], 0, -n[1])); q = np.array(h[0]) + np.array([n[0], 0, n[1]]) * luar; q[1] = y
    if u < 1e-6: q[0] = 0
    return q
sisi = lambda z, y, luar=0.: np.array([sinar((1.5, max(y, .27), z), (-1, 0, 0))[0][0] + luar, y, z])
bumbung = lambda x, z, luar=0.: np.array(sinar((max(x, .004), 2, z), (0, -1, 0))[0]) + np.array([0, luar, 0])
jln = lambda pts, t: tuple(np.interp(t * (len(pts) - 1), range(len(pts)), [p[k] for p in pts]) for k in range(len(pts[0])))
def jalur(k, mat, pts, tinggi, luar, tebal, n=24, blk=False):
    """Bar mendatar mengikut lengkung muka: pts (u, y)."""
    def t(s):
        u, y = jln(pts, s); h = (tinggi(s) if callable(tinggi) else tinggi) / 2
        return [muka(u, y - h, luar - tebal, blk), muka(u, y - h, luar, blk), muka(u, y + h, luar, blk), muka(u, y + h, luar - tebal, blk)]
    sapu(k, mat, n, t)

# garis panel
def letak(jenis, p, e):
    if jenis == 'sisi': return sisi(p[0], p[1], e)
    if jenis == 'atas': return bumbung(p[0], p[1], e)
    return muka(max(p[0], 0), p[1], e, jenis == 'buntut')
for jenis, pts in K.celah_:
    L = K.garis_bulat(pts); o = [L[0]]
    for a, b2 in zip(L, L[1:]):
        k = max(1, int(np.hypot(*(b2 - a)) / .025)); o += [a + (b2 - a) * (i + 1) / k for i in range(k)]
    L = np.array(o); D2 = np.gradient(L, axis=0); D2 /= np.linalg.norm(D2, axis=1)[:, None]; G = np.c_[-D2[:, 1], D2[:, 0]] * .0043
    sapu(kum, 'garis', len(L) - 1, lambda t: [letak(jenis, L[int(round(t * (len(L) - 1)))] + s * G[int(round(t * (len(L) - 1)))], .0018) for s in (-1, 1)], tutup=False, gelung=False)
# gril, mulut bumper
def sarang(kaw, jarak, sel, y0, y1, u1, blk=False, lebar=.0028, mat='plastik', u0=0):
    """Jaring sarang lebah (heksagon melebar) di dalam kawasan."""
    a, h = sel; g = []
    for r_ in range(-1, int((y1 - y0) / h) + 2):
        for c_ in range(-1, int((u1 - u0) / (1.5 * a)) + 2):
            x, y = u0 + c_ * 1.5 * a, y0 + (r_ + .5 * (c_ % 2)) * h; g += [((x - a / 2, y), (x + a / 2, y)), ((x + a / 2, y), (x + a, y + h / 2)), ((x + a, y + h / 2), (x + a / 2, y + h))]
    V, F = [], []
    for p, q in g:
        p, q = np.array(p), np.array(q); m = (p + q) / 2
        if m[0] < 0: continue
        w = np.array([-(q - p)[1], (q - p)[0]]); w = w / np.linalg.norm(w) * lebar; t = [muka(max(0, e[0]), e[1], -jarak, blk) for e in (p - w, q - w, q + w, p + w)]
        if kaw(np.array([muka(max(m[0], .002), m[1], 0, blk)]))[0] > -.004: continue
        F.append(tuple(range(len(V), len(V) + 4))); V += t
    dari_muka(kum, mat, V, F, 60)
sarang(K.gril, .020, (.0125, .0135), .535, .645, .47)
sarang(K.mulut, .030, (.017, .019), .285, .44, .46)
def bar_tengah(s):     # panel hitam berkilat di belakang lambang
    u, y = jln([(0, .678), (.285, .678), (.40, .692), (.575, .690)], s); h = np.interp(s, [0, .5, .72, 1], [.026, .024, .014, .003])
    return [muka(u, y - h, -.020), muka(u, y - h * .85, -.004), muka(u, y + h * .8, .000), muka(u, y + h, -.018)]
sapu(kum, 'hitam', 24, bar_tengah)
def sayap(s):          # sayap krom atas
    u, y = jln([(0, .7125), (.14, .714), (.278, .719), (.354, .735), (.412, .756)], s); h = np.interp(s, [0, .6, 1], [.0085, .0085, .004]); return [muka(u, y - h, -.012), muka(u, y - h * .8, .005), muka(u, y + h * .7, .007), muka(u, y + h, .001), muka(u, y + h, -.012)]
sapu(kum, 'krom', 28, sayap)
BK = [(0, .5455), (.150, .5475), (.268, .556), (.366, .606), (.436, .639), (.590, .672), (.70, .684)]
sapu(kum, 'krom', 40, lambda s: (lambda u, y, h: [muka(u, y - h, -.006), muka(u, y - h * .7, .004), muka(u, y + h * .7, .004), muka(u, y + h, -.006)])(*jln(BK, s), .0052 if s < .7 else .0035))
jalur(kum, 'hitam', [(0, .300), (.27, .304)], .010, -.016, .02, 10)
# lampu depan: mentol isyarat, dua mangkuk reflektor, garis V krom, LED
def bola(k, mat, c, r, n, gepeng=1.):
    bpy.ops.mesh.primitive_uv_sphere_add(segments=18, ring_count=10, radius=r); me = objek_mesh(bpy.context.object)
    for v in me.vertices: x, y, z = v.co.x, v.co.z, -v.co.y; v.co = (x + c[0], -(z * gepeng + c[2]), y + c[1])
    dari_mesh(k, mat, me, 80)
def cincin(mat, u, y, r, luar, t=.005, blk=False, ry=None):
    p, n = pelan(u, blk); c = muka(u, y, luar, blk); a = np.array([n[1], 0, -n[0]])
    paip(kum, mat, [c + r * cos(k * pi / 14) * a + (ry or r) * sin(k * pi / 14) * np.array([0, 1, 0]) for k in range(29)], t)
def mangkuk(pts, dalam, mat='reflektor', garis=0):
    """Reflektor cekung: poligon (u,y) dengan titik tengah dibenamkan; garis = bilangan rusuk menegak."""
    pts = np.array(bulatkan([(*p, .012) for p in pts], 4)); c = pts.mean(0); R = [[muka(*(c + (p - c) * k), -d) for p in pts] for k, d in ((1, .008), (.82, dalam * .75), (.45, dalam))]; m = len(pts); V = sum(R, []) + [muka(*c, -dalam)]
    F = [(a * m + j, a * m + (j + 1) % m, (a + 1) * m + (j + 1) % m, (a + 1) * m + j) for a in (0, 1) for j in range(m)] + [(2 * m + j, 2 * m + (j + 1) % m, 3 * m) for j in range(m)]; dari_muka(kum, mat, V, F, 25)
mangkuk([(.425, .745), (.560, .763), (.590, .728), (.555, .694), (.432, .709)], .026); 
bola(kum, 'oren', muka(.470, .728, -.016), .011, 0); bola(kum, 'oren', muka(.520, .730, -.016), .011, 0)
mangkuk([(.640, .773), (.800, .789), (.835, .748), (.790, .716), (.655, .698), (.628, .728)], .032); mangkuk([(.850, .796), (.985, .808), (.965, .765), (.880, .738), (.850, .757)], .032)
for u, y, q in ((.725, .742, .024), (.905, .772, .021)): cincin('satin', u, y, q, -.016, .0035); bola(kum, 'kaca', muka(u, y, -.024), q * .86, 0); bola(kum, 'led', muka(u, y, -.0075), q * .22, 0)
paip(kum, 'krom', [muka(u, y, -.007) for u, y in ((.588, .776), (.598, .755), (.628, .722), (.612, .702), (.606, .690))], .0045)
jalur(kum, 'led', [(.622, .700), (.665, .6935), (.788, .712), (.925, .743), (1.005, .771), (1.080, .809)], lambda s: .0055 - .002 * s, -.007, .010, 30)
jalur(kum, 'satin', [(.420, .751), (.595, .776), (.784, .793), (.985, .813)], .003, -.005, .006, 20)
# lampu kabus LED dan garis C
jalur(kum, 'hitam', [(.575, .375), (.775, .395)], .066, -.024, .010, 10); jalur(kum, 'led', [(.622, .383), (.728, .393)], .013, -.018, .010, 8)
jalur(kum, 'satin', [(.600, .357), (.755, .372)], .004, -.020, .010, 8)
# lampu belakang: bar LED luar, sel dalam, isyarat; jalur menegak keliling cermin
G3 = lambda n: np.array(K.G[n + '_3d'])
jalur(kum, 'merah_led', [(.752, 1.128), (.862, 1.080), (.908, 1.034), (.880, .985), (.800, .902)], .015, -.006, .010, 24, True)
jalur(kum, 'merah_led', [(.725, 1.100), (.800, 1.060), (.830, 1.030), (.812, .990), (.742, .912)], .008, -.008, .010, 20, True)
for a, b2, t, mt in (((.700, 1.066), (.765, 1.040), .040, 'merah'), ((.675, 1.000), (.765, .990), .050, 'putih'), ((.650, .940), (.735, .930), .050, 'oren'), ((.610, .868), (.730, .880), .034, 'merah')): jalur(kum, mt, [a, b2], t, -.014, .010, 5, True)
blkxy = lambda x, y, l: np.array(sinar((x, y, -3), (0, 0, 1))[0]) + np.array([0, 0, -l])
for g in (.30, .66):
    A = [(.510, 1.352), (.548, 1.245), (.572, 1.185), (.612, 1.128)]; Z = [(.534, 1.355), (.583, 1.262), (.604, 1.205), (.620, 1.140)]
    L2 = [(a[0] + (z[0] - a[0]) * g, a[1] + (z[1] - a[1]) * g) for a, z in zip(A, Z)]
    sapu(kum, 'merah_led', 18, lambda s: (lambda x, y: [blkxy(x - .0035, y, -.004), blkxy(x - .0035, y, .003), blkxy(x + .0035, y, .003), blkxy(x + .0035, y, -.004)])(*jln(L2, s)))
sarang(K.poket, .020, (.013, .015), .39, .62, .72, True, u0=.53)
sapu(kum, 'krom', 16, lambda s: (lambda u: [muka(u, .986 + .012 * s, -.004, True), muka(u, .986 + .012 * s, .004, True), muka(u, 1.000 + .012 * s, .006, True), muka(u, 1.000 + .012 * s, -.004, True)])(s * .36))
# lambang H (separuh; dicerminkan)
def lambang(y0, k, blk):
    f = lambda pts, r: paip(kum, 'krom', [muka(x * k, y0 + y * k, .013 if not blk else .012, blk) for x, y in pts], r * k, 8)
    f([(0, -.052), (.030, -.053), (.052, -.050), (.060, -.040), (.068, .010), (.071, .040), (.064, .052), (.035, .055), (0, .055)], .0065)
    f([(.043, .044), (.039, .012), (.034, -.012), (.028, -.041)], .0085); f([(0, 0), (.036, 0)], .0085)
lambang(.668, 1.24, False); lambang(1.044, .72, True)
# bodykit: bibir depan, bilah penjuru, skirt sisi dan belakang
sapu(kum, 'cat', 34, lambda t: [muka(t * .935, y, e) for y, e in ((.258, -.012), (.236, .010), (.205, .020), (.192, .018), (.190, -.06))])
def bilah(t):          # bilah hitam Mugen: mula runcing di tengah, tebal, runcing semula di spatbor
    u = .345 + t * .585; at = np.interp(t, [0, .10, .36, .70, 1], [.232, .252, .269, .271, .302]); bw = np.interp(t, [0, .10, .60, .80, 1], [.214, .206, .199, .210, .292]); k = .034 * float(lic(0, .25, t) * lic(1.0, .72, t))
    return [muka(u, at, .004), muka(u, at - .004, .022 + k * .55), muka(u, bw + .012 * (1 - t), .030 + k), muka(u, bw, .026 + k), muka(u, bw - .003, -.03)]
sapu(kum, 'hitam', 30, bilah)
def skirt(t):
    z = .900 - t * 1.80; h = .03 * float(lic(.08, 0, t) + lic(.92, 1, t)); return [sisi(z, y - h * a, e - h * c) for y, a, e, c in ((.282, .4, -.004, 0), (.262, .4, .012, .4), (.215, 0, .024, .5), (.178, 0, .016, .4))] + [np.array([.70, .174, z])]
sapu(kum, 'cat', 40, skirt)
sapu(kum, 'cat', 24, lambda t: [muka(.56 + t * .325, y + .03 * float(lic(.25, 0, t)), e * float(lic(-.15, .3, t)), True) for y, e in ((.375, -.01), (.325, .014), (.262, .022), (.248, .016), (.246, -.05))])
# sayap bumbung Mugen: bilah terapung dengan plat hujung
def aero(t):
    x = t * .530; e = float(lic(.80, 1, t)); y0 = lambda z: bumbung(min(x, .50), max(z, -1.44))[1]; zb = .10 * t * t; o = []
    for z, h in ((-1.30, -.006), (-1.38, .010), (-1.48, .020), (-1.58, .027), (-1.655, .032), (-1.663, .022), (-1.58, .006), (-1.51, -.008), (-1.46, -.026), (-1.36, -.026)):
        yy = y0(z) + h * (1 - .4 * e) - e * (.008 if h > .015 else .035 if z < -1.45 else .025); o.append(np.array([x, yy, z + zb * (z < -1.45)]))
    return o
sapu(kum, 'cat', 34, aero, 40)
sapu(kum, 'merah_led', 6, lambda t: [np.array([t * .15, bumbung(0, -1.44)[1] + h, z]) for z, h in ((-1.640, .006), (-1.652, .014), (-1.640, .020), (-1.62, .010))])
# visor tingkap
V = [(.735, 1.212), (.641, 1.252), (.542, 1.294), (.390, 1.343), (.203, 1.394), (.036, 1.429), (-.256, 1.450), (-.560, 1.452), (-.875, 1.430), (-1.02, 1.410)]
def visor(t):
    z, y = jln(V, t); h = .050 * float(lic(0, .22, t) * lic(1, .9, t)) + .006; return [sisi(z, y + .006, -.004), sisi(z, y, .007), sisi(z, y - h, .013), sisi(z, y - h - .001, .009), sisi(z, y - .004, .001)]
sapu(kum, 'hitam', 60, visor)
# cermin sisi
def rupa(x, y, z):
    z2 = max(z, -.052); return (x * (1 + .10 * z / .08), y * (1 - .16 * (x / .11)) + x * .16, z2 - abs(x) * .22 * (z > 0))
kotak(kum, 'hitam', (.945, 1.010, .770), (.300, .172, .200), fungsi=rupa, sub=3)
kotak(kum, 'krom', (.935, 1.012, .716), (.165, .098, .004), .001, lambda x, y, z: (x, y * (1 - .16 * x / .11) + x * .16, z))
sapu(kum, 'hitam', 8, lambda t: [np.array([.80 + t * .10, .905 + t * .055 + a * (1 - .3 * t), .752 + b * (1 - .35 * t)]) for a, b in ((-.026, -.03), (.020, -.040), (.030, .03), (-.018, .040))])
jalur_c = [(x, .981 + .10 * (x - .83), .770 + .098 * (1 - ((x - .935) / .13)**2)**.5 - abs(x - .935) * .22) for x in np.linspace(.83, 1.04, 10)]
paip(kum, 'krom', jalur_c, .0028, 5)
# pemegang pintu
for z, y in ((.044, .887), (-.907, .990)):
    sapu(kum, 'cat', 14, lambda t: [sisi(z - .088 + .176 * t, y - (t - .5) * .016 + .0125 * cos(k * pi / 5), -.006 + .030 * sin(pi * t) ** .4 * max(0, sin(k * pi / 5))) for k in range(6)], 60)
    q = [(z + .082 * cos(a), y - .082 * cos(a) * .09 + .034 * sin(a)) for a in np.linspace(0, 2 * pi, 25)[:-1]]; dari_muka(kum, 'rumah', [sisi(*p, .0014) for p in q], [tuple(range(24))])
# antena, lantai bawah, ruang roda
paip(kum, 'hitam', [np.array([0, 1.484, -1.31]) + np.array([0, .16, -.10]) * t for t in np.linspace(0, 1, 5)], .0038); bola(kum, 'hitam', (0, 1.480, -1.300), .024, 0, 1.5)
dari_muka(kum, 'celah', [(0, .20, 1.85), (.55, .20, 1.70), (.55, .20, -1.60), (0, .30, -1.75)], [(0, 1, 2, 3)])
for w in (1.265, -1.265):
    a0 = -.06; pusing(kum, 'celah', [(.352, .835), (.352, .46), (.05, .46)], 30, 60, (0, .305, w), a0=-pi / 2 + a0, a1=pi / 2 - a0)
    def bibir(t):
        a = -pi / 2 - .12 + (pi + .24) * t; y, z = .305 + .3475 * cos(a), w + .3475 * sin(a); x = pokok0.ray_cast(Vector((1.5, max(y, .27), z)), Vector((-1, 0, 0)))[0][0] + .003; q = np.array([x, y, z]); return [q, q - np.array([.05, 0, 0])]
    sapu(kum, 'cat', 44, bibir, tutup=False, gelung=False)
    pusing(kum, 'satin', [(.080, .680), (.125, .680), (.125, .735), (.080, .735)], 8, 30, (0, .305, w), a0=pi * .30, a1=pi * .62)   # angkup brek
# plat nombor (tidak dicermin)
MUGEN = '/usr/share/fonts/opentype/ipafont-gothic/ipag.ttf'
def teks(k, tulis, saiz, geser, c, s, fon=None, condong=.22, tebal=.002, mat='putih'):
    cu = bpy.data.curves.new('p', 'FONT'); cu.body = tulis; cu.size = saiz; cu.align_x = 'CENTER'; cu.align_y = 'CENTER'; cu.extrude = .0008; cu.resolution_u = 3; cu.offset = tebal; cu.shear = condong
    if fon and os.path.exists(fon): cu.font = bpy.data.fonts.load(fon)
    o = bpy.data.objects.new('p', cu); bpy.context.collection.objects.link(o); m = objek_mesh(o)
    for v in m.vertices: x, yy, z = v.co; v.co = ((x + geser) * s, -(c[2] + s * (.0075 + z)), yy + c[1])
    dari_mesh(k, mat, m, 30)
def plat(y, blk):      # plat hitam 330 x 165 seperti gambar
    c = muka(0, y, .010, blk); s = -1 if blk else 1
    kotak(unik, 'plastik', c, (.345, .175, .010), .004); kotak(unik, 'hitam', c, (.330, .160, .014), .003)
    teks(unik, '無限', .050, -.106, c, s, MUGEN, 0, .0016); teks(unik, 'MUGEN', .056, .036, c, s)
    for x in (-.105, .105): bola(unik, 'krom', c + np.array([x, .060, s * .006]), .006, 0)
plat(.405, False); plat(.880, True)
pusing(unik, 'krom', [(.024, -1.86), (.029, -1.86), (.029, -1.66)], 18, 40, (-.46, .268, 0), 'z')
# pengelap cermin
for x0, x1, z0 in ((-.52, .06, .02), (.0, .50, .0)):
    q = [np.array(sinar((x, 1.2 + 0 * x, 3), (0, 0, -1))[0]) for x in (0,)]
    def lap(t):
        x = x0 + (x1 - x0) * t; y = 1.022 + .045 * t; h = sinar((abs(x), y, 3), (0, 0, -1)); p = np.array(h[0]); p[0] = x; return p + np.array([0, .004, .010])
    paip(unik, 'celah', [lap(t) for t in np.linspace(0, 1, 12)], .006, 5)

# ---------------------------------------------------------------- roda (x keluar)
rd = Kumpul()
pusing(rd, 'tayar', [(.222, -.092), (.262, -.100), (.290, -.092), (.302, -.072), (.305, -.045), (.305, .045), (.302, .072), (.290, .092), (.268, .099), (.246, .098), (.233, .090)], 56)
for x in (-.03, .0, .03): pusing(rd, 'celah', [(.3055, x - .003), (.3058, x), (.3055, x + .003)], 56)
pusing(rd, 'aloi_hitam', [(.228, .088), (.216, .070), (.205, .02), (.205, -.09)], 48); pusing(rd, 'aloi', [(.234, .090), (.236, .094), (.231, .096), (.226, .093), (.223, .086)], 56, 50)
pusing(rd, 'cakera', [(.150, -.005), (.150, .004), (.070, .004)], 40); pusing(rd, 'aloi_hitam', [(.070, .004), (.066, .028), (.0, .028)], 24)
def jejari(a):
    """Jejari lurus: muka dimesin perak, sisi hitam, melebar di rim."""
    ca, sa = cos(a), sin(a); L = lambda t: .0088 - .0022 * sin(pi * min(1, t * 1.1)) + .0060 * float(lic(.80, 1, t))
    def p(t, w, d): r = .026 + .200 * t; return np.array([.060 + .030 * float(lic(0, .9, t)) + d, r * ca - w * sa, r * sa + w * ca])
    sapu(rd, 'aloi', 8, lambda t: [p(t, -L(t), 0), p(t, L(t), 0)], tutup=False, gelung=False)
    H = lambda t: .010 + .004 * float(lic(.7, 1, t)) + .010 * float(lic(.35, 0, t))
    sapu(rd, 'aloi_hitam', 8, lambda t: [p(t, L(t), 0), p(t, L(t) + H(t), -.012), p(t, L(t) + H(t), -.040), p(t, -L(t) - H(t), -.040), p(t, -L(t) - H(t), -.012), p(t, -L(t), 0)], tutup=False, gelung=False)
for i in range(8): jejari(i * pi / 4)
pusing(rd, 'aloi_hitam', [(.036, .030), (.036, .066), (.031, .070), (.0, .072)], 28); paip(rd, 'krom', [(.0725, .013, y) for y in np.linspace(-.007, .007, 3)], .002, 5)
for i in range(4): pusing(rd, 'celah', [(.007, .0560), (.0, .0600)], 8, pusat=(0, .048 * cos(i * pi / 2 + .4), .026 * sin(i * pi / 2 + .4)))

# ---------------------------------------------------------------- gabung, bayang sekeliling, eksport
def padat(k):
    o = {}; 
    P, N, M, T = [], [], [], []; n = 0
    for p, nn, t, m in k.b:
        g, inv = np.unique(t, return_inverse=True); q = np.c_[np.round(p[g] / 2e-5), np.round(nn[g] * 100)]
        _, i, j = np.unique(q, axis=0, return_index=True, return_inverse=True); t = j.reshape(-1)[inv.reshape(-1)].reshape(-1, 3); t = t[(t[:, 0] != t[:, 1]) & (t[:, 1] != t[:, 2]) & (t[:, 0] != t[:, 2])]
        P.append(p[g][i]); N.append(nn[g][i]); M.append(np.full(len(i), NAMA.index(m))); T.append(t + n); n += len(i)
    return np.vstack(P), np.vstack(N), np.concatenate(M), np.vstack(T)
J = [padat(k) for k in (kulit, rd, kanta, unik, kum)]
def dunia():
    V, F, n = [], [], 0
    def t(p, f):
        nonlocal n; V.append(p); F.append(f + n); n += len(p)
    for s in (1, -1):
        t(J[0][0] * [s, 1, 1], J[0][3]); t(J[4][0] * [s, 1, 1], J[4][3])
        for w in (1.265, -1.265): t(J[1][0] * [s, 1, 1] + [s * RX, .305, w], J[1][3])
    t(J[3][0], J[3][3]); t(np.array([[-9, 0, -9], [9, 0, -9], [9, 0, 9], [-9, 0, 9.]]), np.array([[0, 1, 2], [0, 2, 3]]))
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
nama = ['badan', 'roda', 'kanta', 'lain', 'butiran']; buf = [struct.pack('<i', len(J))]
for i, (P, N, M, T) in enumerate(J):
    print(nama[i], len(P), len(T), {NAMA[k]: int((M == k).sum()) for k in np.unique(M)}); assert len(P) < 65536; A = np.ones(len(P)) if i == 2 or '--laju' in sys.argv else ao(P + ([RX, .305, 1.265] if i == 1 else [0, 0, 0]), N)
    W = np.array([BAHAN[n][0] for n in NAMA])[M]; E = np.array([[BAHAN[n][1], BAHAN[n][2], BAHAN[n][3], BAHAN[n][4]] for n in NAMA], float)[M]
    Z = np.zeros(len(P), dtype=[('p', '<f4', 3), ('n', 'i1', 4), ('w', 'u1', 4), ('b', 'u1', 4)]); Z['p'] = P; Z['n'][:, :3] = np.clip(np.round(N / (np.linalg.norm(N, axis=1)[:, None] + 1e-12) * 127), -127, 127)
    Z['w'][:, :3] = np.round(np.sqrt(W) * 255); Z['w'][:, 3] = np.round(A * 255); Z['b'] = np.round(E * 255)
    buf += [struct.pack('<ii', len(P), T.size), Z.tobytes(), T.astype('<u2').tobytes()]; print(nama[i], 'bucu', len(P), 'segi tiga', len(T))
    m = bpy.data.meshes.new(nama[i]); m.from_pydata([(p[0], -p[2], p[1]) for p in P], [], T.tolist())
    for n in NAMA:
        mt = bpy.data.materials.get(n) or bpy.data.materials.new(n); mt.diffuse_color = (*BAHAN[n][0], 1); mt.use_nodes = True; bs = mt.node_tree.nodes['Principled BSDF']; bs.inputs['Base Color'].default_value = (*BAHAN[n][0], 1); bs.inputs['Roughness'].default_value = 1 - .9 * BAHAN[n][2]; bs.inputs['Metallic'].default_value = BAHAN[n][4] * (n != 'kanta_merah'); m.materials.append(mt)
    m.polygons.foreach_set('material_index', M[T[:, 0]]); m.polygons.foreach_set('use_smooth', np.ones(len(T), bool)); m.normals_split_custom_set_from_vertices([(n[0], -n[2], n[1]) for n in N])
    for s, x, w in ([(1, 0, 0), (-1, 0, 0)] if i in (0, 2, 4) else [(1, 0, 0)] if i == 3 else [(s, s * RX, w) for s in (1, -1) for w in (1.265, -1.265)]):
        o = bpy.data.objects.new(nama[i], m); bpy.context.collection.objects.link(o); o.scale.x = s; o.location = (x, -w, .305 if i == 1 else 0)
open(os.path.join(ASET, 'jazz.bin'), 'wb').write(b''.join(buf)); ob.hide_set(True); ob.hide_render = True; ob.name = 'Sangkar (subdivision)'
if 1: bpy.ops.wm.save_as_mainfile(filepath=os.path.join(DIR, 'jazz.blend'), compress=True)
