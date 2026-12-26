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
    krom=((.62, .64, .67), 0, .95, 0, 1), satin=((.36, .37, .39), 0, .6, 0, 1), celah=((.002, .002, .002), 0, 0, 0, 0), garis=((.085, .092, .105), 0, .1, 0, 0), rumah=((.020, .022, .025), 0, .5, 0, 0), led=((.85, .92, 1), 0, .5, 1, 0),
    merah=((.16, .006, .008), 0, .6, .12, 0), merah_led=((1, .02, .02), 0, .5, 1, 0), oren=((.75, .22, .02), 0, .5, .05, 0), putih=((.75, .76, .78), 0, .2, 0, 0), tayar=((.010, .010, .011), 0, .10, 0, 0),
    aloi=((.62, .63, .65), 0, .75, 0, .55), aloi_hitam=((.008, .008, .009), 0, .6, 0, 0), cakera=((.25, .25, .26), 0, .5, 0, 1), kanta=((.6, .7, .8), 0, 1, 0, 0), kanta_merah=((.40, .012, .016), 0, 1, .10, 1))
NAMA = list(BAHAN)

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
for v in b.verts:       # bibir spatbor
    x, y, z = abs(v.co.x), v.co.z, -v.co.y
    if x > .5:
        for w in (1.265, -1.265):
            d = np.hypot(z - w, y - .305); v.co.x += np.sign(v.co.x) * .013 * float(lic(.47, .36, d)) * float(lic(.12, .25, y))
b.normal_update(); bmesh.ops.delete(b, geom=[f for f in b.faces if f.calc_center_median().x < 0], context='FACES')
bmesh.ops.triangulate(b, faces=b.faces); b.verts.index_update()
P = np.array([(v.co.x, v.co.z, -v.co.y) for v in b.verts]); N = np.array([(v.normal.x, v.normal.z, -v.normal.y) for v in b.verts]); T = np.array([[v.index for v in f.verts] for f in b.faces]); b.free()
N[np.abs(P[:, 0]) < 1e-5, 0] = 0; N /= np.linalg.norm(N, axis=1)[:, None]
pokok = BVHTree.FromPolygons([Vector(p) for p in P], T.tolist())
print('badan asas', len(T))

# (sdf, bahan, dalam, lebar dinding)
KAWASAN = [('gril', K.gril, 'celah', .030, .003), ('lampu', K.lampu, 'rumah', .032, .003), ('mulut', K.mulut, 'celah', .045, .008), ('kabus', K.kabus, 'plastik', .034, .006),
    ('kaca_dpn', K.kaca_dpn, 'kaca', 0, 0), ('cermin_dpn', K.cermin_dpn, 'hitam', .003, .003), ('kaca_blk', K.kaca_blk, 'kaca', 0, 0), ('cermin_blk', K.cermin_blk, 'hitam', .003, .003),
    ('kaca_sisi', K.kaca_sisi, 'kaca', .003, .002), ('tingkap', K.tingkap, 'hitam', .003, .003), ('lampu_blk', K.lampu_blk, 'rumah', .022, .003), ('pemantul', K.pemantul, 'merah', 0, 0),
    ('difuser', K.difuser, 'plastik', .014, .008)]
semua = lambda Q: (lambda A: A[np.arange(len(Q)), np.abs(A).argmin(1)])(np.array([K.roda(Q)] + [f(Q) for _, f, *_ in KAWASAN]).T)
P, N, T = haluskan(P, N, T, semua, .015, 4)
P, N, T = kontur(P, N, T, K.roda); T = T[K.roda(P[T].mean(1)) > 0]
for nama, f, mat, dalam, w in KAWASAN:
    P, N, T = kontur(P, N, T, f)
    if w: P, N, T = kontur(P, N, T, lambda Q: f(Q) + w)
C = P[T].mean(1); milik = np.full(len(T), -1)
for i in range(len(KAWASAN) - 1, -1, -1): milik[KAWASAN[i][1](C) < 0] = i
kum, kanta, unik = Kumpul(), Kumpul(), Kumpul()
# kanta jernih ialah permukaan asal, sebelum lampu dibenamkan
for i, m in ((1, 'kanta'), (10, 'kanta_merah')):
    q = T[milik == i]; kanta.tambah(P - N * .0015, N, q, m)
geser = np.zeros(len(P)); dinding = np.zeros(len(T), bool)
for i, (nama, f, mat, dalam, w) in enumerate(KAWASAN):
    if not dalam: continue
    v = f(P); geser = np.maximum(geser, np.where(v <= -w + 1e-3, dalam, 0)); dinding |= (milik == i) & (f(C) > -w)
D = P - N * geser[:, None]
for i in range(-1, len(KAWASAN)):
    for d in (False, True):
        q = T[(milik == i) & (dinding == d)]
        if not len(q): continue
        m = 'cat' if i < 0 else KAWASAN[i][2]
        if d and i >= 0:
            m = {'gril': 'hitam', 'lampu': 'hitam', 'mulut': 'hitam', 'kabus': 'hitam', 'lampu_blk': 'hitam'}.get(KAWASAN[i][0], m)
            A = D[q]; n = np.cross(A[:, 1] - A[:, 0], A[:, 2] - A[:, 0]); s = np.sign((n * N[q].mean(1)).sum(1)); acc = np.zeros_like(D); n *= s[:, None]
            for k in range(3): np.add.at(acc, q[:, k], n)
            acc /= np.linalg.norm(acc, axis=1)[:, None] + 1e-15; kum.tambah(D, acc, q, m)
        else: kum.tambah(D, N, q, m)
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
    p, n = pelan(u, blk); h = sinar((max(p[0] + n[0] * .3, .004), max(y, .30 if blk else .225), p[1] + n[1] * .3), (-n[0], 0, -n[1])); q = np.array(h[0]) + np.array([n[0], 0, n[1]]) * luar; q[1] = y
    if u < 1e-6: q[0] = 0
    return q
sisi = lambda z, y, luar=0.: np.array([sinar((1.5, max(y, .24), z), (-1, 0, 0))[0][0] + luar, y, z])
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
        k = max(1, int(np.hypot(*(b2 - a)) / .03)); o += [a + (b2 - a) * (i + 1) / k for i in range(k)]
    L = np.array(o); D2 = np.gradient(L, axis=0); D2 /= np.linalg.norm(D2, axis=1)[:, None]; G = np.c_[-D2[:, 1], D2[:, 0]] * .0044
    sapu(kum, 'garis', len(L) - 1, lambda t: [letak(jenis, L[int(round(t * (len(L) - 1)))] + s * G[int(round(t * (len(L) - 1)))], .0010) for s in (-1, 1)], tutup=False, gelung=False)
# gril, mulut bumper
for i in range(4): jalur(kum, 'plastik', [(0, .735 - i * .026), (.18, .733 - i * .026), (.37, .712 - i * .017)], .007, -.012, .012)
def sayap(s):
    u, y = jln([(0, .622), (.10, .623), (.20, .634), (.31, .660), (.40, .678)], s); h = np.interp(s, [0, .6, 1], [.021, .017, .009])
    return [muka(u, y - h, -.012), muka(u, y - h * .8, .006), muka(u, y + h * .7, .010), muka(u, y + h, .004), muka(u, y + h, -.012)]
sapu(kum, 'satin', 26, sayap); jalur(kum, 'krom', [(0, .6405), (.10, .641), (.20, .650), (.31, .675), (.40, .686)], .004, .011, .008)
for i in range(5): jalur(kum, 'plastik', [(0, .312 + i * .045), (.46 + min(i, 5 - i) * .018, .312 + i * .045)], .009, -.022, .014, 14)
jalur(kum, 'hitam', [(0, .5), (.50, .5)], .020, -.012, .02, 14)
# lampu depan: projektor, pemantul, LED
def bola(k, mat, c, r, n, gepeng=1.):
    bpy.ops.mesh.primitive_uv_sphere_add(segments=18, ring_count=10, radius=r); me = objek_mesh(bpy.context.object)
    for v in me.vertices: x, y, z = v.co.x, v.co.z, -v.co.y; v.co = (x + c[0], -(z * gepeng + c[2]), y + c[1])
    dari_mesh(k, mat, me, 80)
def cincin(mat, u, y, r, luar, t=.005, blk=False):
    p, n = pelan(u, blk); c = muka(u, y, luar, blk); a = np.array([n[1], 0, -n[0]]); d = np.array([n[0], 0, n[1]])
    paip(kum, mat, [c + r * (cos(k * pi / 14) * a + sin(k * pi / 14) * np.array([0, 1, 0])) for k in range(29)], t)
cincin('krom', .505, .690, .036, -.012); cincin('hitam', .505, .690, .043, -.020, .006); bola(kum, 'kaca', muka(.505, .690, -.028), .031, 0); bola(kum, 'led', muka(.505, .690, -.0065), .011, 0)
for u0, y0 in ((.645, .703), (.755, .722)): jalur(kum, 'krom', [(u0 - .040, y0 - .002), (u0 + .040, y0 + .010)], .040, -.020, .010, 4); jalur(kum, 'putih', [(u0 - .028, y0 + .001), (u0 + .028, y0 + .009)], .022, -.018, .004, 3)
jalur(kum, 'led', [(.402, .661), (.60, .650), (.80, .673), (.97, .714), (1.13, .776), (1.285, .872)], lambda s: .011 - .004 * s, -.006, .012, 40)
jalur(kum, 'oren', [(1.08, .800), (1.20, .848)], lambda s: .026 - .016 * s, -.022, .006, 8)
jalur(kum, 'satin', [(.40, .722), (.62, .745), (.88, .795), (1.10, .842)], .003, -.004, .006, 24)
# lampu kabus LED
jalur(kum, 'krom', [(.690, .378), (.835, .392)], .046, -.020, .012, 8); jalur(kum, 'led', [(.700, .384), (.825, .396)], .012, -.016, .010, 8)
jalur(kum, 'satin', [(.655, .345), (.860, .345)], .006, -.004, .02, 10)
# lampu belakang
jalur(kum, 'merah_led', [(.475, .862), (.66, .832), (.94, .856), (1.10, .940)], .012, -.006, .01, 26, True)
jalur(kum, 'merah_led', [(1.27, 1.075), (1.08, 1.047), (.86, 1.016), (.735, 1.012)], .012, -.006, .01, 24, True)
jalur(kum, 'putih', [(.49, .915), (.64, .915)], .044, -.012, .01, 6, True); jalur(kum, 'oren', [(.68, .905), (.86, .920)], .036, -.014, .01, 8, True)
def tegak(s):
    x, y = jln([(.690, 1.012), (.672, 1.09), (.560, 1.305)], s); f = lambda x, l: np.array(sinar((x, y, -3), (0, 0, 1))[0]) + np.array([0, 0, -l])
    return [f(x - .005, -.018), f(x - .005, -.005), f(x + .006, -.005), f(x + .006, -.018)]
sapu(kum, 'merah_led', 18, tegak)
jalur(kum, 'satin', [(0, .905), (.44, .905)], .016, .010, .02, 16, True)
# lambang H (separuh; dicerminkan)
def lambang(y0, k, blk):
    f = lambda pts, r: paip(kum, 'krom', [muka(x * k, y0 + y * k, .013 if not blk else .012, blk) for x, y in pts], r * k, 8)
    f([(0, -.052), (.030, -.053), (.052, -.050), (.060, -.040), (.068, .010), (.071, .040), (.064, .052), (.035, .055), (0, .055)], .0065)
    f([(.043, .044), (.039, .012), (.034, -.012), (.028, -.041)], .0085); f([(0, 0), (.036, 0)], .0085)
lambang(.690, 1.06, False); lambang(.965, .78, True)
# bodykit: bibir depan, bilah penjuru, skirt sisi dan belakang
sapu(kum, 'cat', 30, lambda t: [muka(t * .80, y, e) for y, e in ((.262, -.01), (.225, .018), (.188, .030), (.178, .026), (.176, -.06))])
def bilah(t):
    u = .50 + t * .475; k = float(lic(0, .3, t)); y = .185 + .070 * t ** 2; return [muka(u, y + h, e) for h, e in ((.055 + .035 * t, -.012), (.040 + .03 * t, .010 + .012 * k), (.006, .024 + .044 * k), (-.006, .022 + .044 * k), (-.010, -.05))]
sapu(kum, 'hitam', 24, bilah)
def skirt(t):
    z = .925 - t * 1.85; h = .03 * float(lic(.08, 0, t) + lic(.92, 1, t)); return [sisi(z, y - h * a, e - h * c) for y, a, e, c in ((.330, .6, -.006, 0), (.292, .5, .012, .4), (.225, 0, .030, .5), (.180, 0, .022, .4))] + [np.array([.70, .176, z])]
sapu(kum, 'cat', 40, skirt)
sapu(kum, 'cat', 24, lambda t: [muka(.60 + t * .40, y + .03 * float(lic(.25, 0, t)), e * float(lic(-.15, .3, t)), True) for y, e in ((.375, -.01), (.325, .016), (.262, .026), (.248, .020), (.246, -.05))])
# sayap bumbung
def aero(t):
    x = t * .565; e = float(lic(.84, 1, t)); z1 = .055 * t * t
    y0 = lambda z: bumbung(x, max(z, -1.60))[1]
    return [np.array([x, y0(z) + h * (1 - .7 * e) - .012 * e, z + z1 + (.05 * e if z < -1.7 else 0)]) for z, h in ((-1.44, -.004), (-1.52, .012), (-1.66, .026), (-1.78, .034), (-1.862, .040), (-1.872, .028), (-1.78, .010), (-1.68, -.012), (-1.56, -.030), (-1.46, -.030))]
sapu(kum, 'cat', 30, aero, 40)
sapu(kum, 'merah_led', 6, lambda t: [np.array([t * .14, bumbung(0, -1.60)[1] + h, z]) for z, h in ((-1.848, .010), (-1.856, .022), (-1.836, .024), (-1.83, .010))])
# visor tingkap
V = [(.30, 1.302), (.12, 1.352), (-.08, 1.378), (-.45, 1.391), (-.95, 1.379), (-1.30, 1.337), (-1.42, 1.290)]
def visor(t):
    z, y = jln(V, t); h = .052 * float(lic(0, .12, t) * lic(1, .9, t)) + .004; return [sisi(z, y + .006, -.004), sisi(z, y, .007), sisi(z, y - h, .013), sisi(z, y - h - .001, .009), sisi(z, y - .004, .001)]
sapu(kum, 'hitam', 60, visor)
# cermin sisi
def rupa(x, y, z):
    z2 = max(z, -.052); return (x * (1 + .10 * z / .08), y * (1 - .16 * (x / .11)) + x * .16, z2 - abs(x) * .22 * (z > 0))
kotak(kum, 'hitam', (.945, 1.035, .735), (.255, .165, .205), fungsi=rupa, sub=3)
kotak(kum, 'krom', (.945, 1.035, .681), (.165, .098, .004), .001, lambda x, y, z: (x, y * (1 - .16 * x / .11) + x * .16, z))
sapu(kum, 'hitam', 6, lambda t: [np.array([.775 + t * .11, .972 + t * .032 + a, .745 + b]) for a, b in ((-.010, -.03), (.012, -.035), (.014, .03), (-.008, .035))])
# pemegang pintu
for z, y in ((.015, .868), (-.86, .926)):
    sapu(kum, 'cat', 12, lambda t: [sisi(z - .095 + .19 * t, y + (t - .5) * -.013 + .015 * cos(k * pi / 5), -.004 + .026 * sin(pi * t) ** .45 * max(0, sin(k * pi / 5))) for k in range(6)], 60)
    sapu(kum, 'celah', 10, lambda t: [sisi(z - .055 + .11 * t, y - .004 + .021 * sin(pi * t) ** .6 * a, .0012) for a in (-1, 1)], tutup=False, gelung=False)
# antena, lantai bawah, ruang roda
paip(kum, 'hitam', [np.array([0, 1.462, -1.40]) + np.array([0, .19, -.12]) * t for t in np.linspace(0, 1, 5)], .0038); bola(kum, 'hitam', (0, 1.462, -1.395), .026, 0, 1.5)
dari_muka(kum, 'celah', [(0, .20, 1.85), (.60, .20, 1.75), (.60, .20, -1.75), (0, .26, -1.80)], [(0, 1, 2, 3)])
for w in (1.265, -1.265):
    a0 = -.06; pusing(kum, 'celah', [(.352, .845), (.352, .46), (.05, .46)], 30, 60, (0, .305, w), a0=-pi / 2 + a0, a1=pi / 2 - a0)
    def bibir(t):
        a = -pi / 2 - .20 + (pi + .40) * t; y, z = .305 + .3475 * cos(a), w + .3475 * sin(a); q = sisi(z, max(y, .19)); q[1] = y; return [q, q + np.array([-.050, 0, 0])]
    sapu(kum, 'cat', 44, bibir, tutup=False, gelung=False)
    pusing(kum, 'merah_led' if 0 else 'satin', [(.080, .690), (.125, .690), (.125, .740), (.080, .740)], 8, 30, (0, .305, w), a0=pi * .30, a1=pi * .62)   # angkup brek
# plat nombor (tidak dicermin)
def plat(y, blk, teks='JAZZ'):
    c = muka(0, y, .006, blk); s = -1 if blk else 1
    kotak(unik, 'hitam', c, (.50, .115, .012), .004); cu = bpy.data.curves.new('p', 'FONT'); cu.body = teks; cu.size = .098; cu.align_x = 'CENTER'; cu.align_y = 'CENTER'; cu.extrude = .0012; cu.space_character = 1.35; cu.resolution_u = 3; cu.offset = .0016
    o = bpy.data.objects.new('p', cu); bpy.context.collection.objects.link(o); m = objek_mesh(o)
    for v in m.vertices: x, yy, z = v.co; v.co = (x * s, -(c[2] + s * (.0075 + z)), yy + c[1])
    dari_mesh(unik, 'putih', m, 30)
plat(.468, False); plat(.765, True)
# pengelap cermin
for x0, x1, z0 in ((-.58, .02, .02), (-.02, .52, .0)):
    q = [np.array(sinar((x, 1.2 + 0 * x, 3), (0, 0, -1))[0]) for x in (0,)]
    def lap(t):
        x = x0 + (x1 - x0) * t; y = 1.045 + .055 * t - .05 * abs(x) ** 2; h = sinar((abs(x), y, 3), (0, 0, -1)); p = np.array(h[0]); p[0] = x; return p + np.array([0, .004, .010])
    paip(unik, 'celah', [lap(t) for t in np.linspace(0, 1, 12)], .006, 5)

# ---------------------------------------------------------------- roda (x keluar)
rd = Kumpul()
pusing(rd, 'tayar', [(.222, -.092), (.262, -.100), (.290, -.092), (.302, -.072), (.305, -.045), (.305, .045), (.302, .072), (.290, .092), (.268, .099), (.246, .098), (.233, .090)], 56)
for x in (-.03, .0, .03): pusing(rd, 'celah', [(.3055, x - .003), (.3058, x), (.3055, x + .003)], 56)
pusing(rd, 'aloi_hitam', [(.228, .088), (.216, .070), (.205, .02), (.205, -.09)], 48); pusing(rd, 'aloi', [(.234, .090), (.236, .094), (.231, .096), (.226, .093), (.223, .086)], 56, 50)
pusing(rd, 'cakera', [(.150, -.005), (.150, .004), (.070, .004)], 40); pusing(rd, 'aloi_hitam', [(.070, .004), (.066, .028), (.0, .028)], 24)
def jejari(a, r0, r1, l0, l1, s0, s1):
    """Satu jejari: muka mesin perak, sisi hitam. s = sesaran sudut (meter) di hujung."""
    ca, sa = cos(a), sin(a)
    def p(t, w, d):
        r = r0 + (r1 - r0) * t; w = w + s0 + (s1 - s0) * t; x = .052 + .036 * float(lic(0, 1, t)) + d; return np.array([x, r * ca - w * sa, r * sa + w * ca])
    L = lambda t: l0 + (l1 - l0) * t
    sapu(rd, 'aloi', 5, lambda t: [p(t, -L(t), 0), p(t, L(t), 0)], tutup=False, gelung=False)
    sapu(rd, 'aloi_hitam', 5, lambda t: [p(t, L(t), 0), p(t, L(t) + .004, -.004), p(t, L(t) + .006, -.034), p(t, -L(t) - .006, -.034), p(t, -L(t) - .004, -.004), p(t, -L(t), 0)], tutup=False, gelung=False)
for i in range(8):
    a = i * pi / 4; jejari(a, .030, .150, .0105, .0085, 0, 0)
    for s in (-1, 1): jejari(a, .142, .229, .0060, .0062, s * .003, s * .026)
pusing(rd, 'aloi_hitam', [(.040, .030), (.040, .054), (.034, .058), (.0, .060)], 28); paip(rd, 'krom', [(.0605, .013, y) for y in np.linspace(-.007, .007, 3)], .002, 5)
for i in range(4): pusing(rd, 'celah', [(.006, .0585), (.0, .0590)], 8, pusat=(0, .026 * cos(i * pi / 2 + .4), .026 * sin(i * pi / 2 + .4)))

# ---------------------------------------------------------------- gabung, bayang sekeliling, eksport
def padat(k):
    o = {}; 
    P, N, M, T = [], [], [], []; n = 0
    for p, nn, t, m in k.b:
        g, inv = np.unique(t, return_inverse=True); q = np.c_[np.round(p[g] / 2e-5), np.round(nn[g] * 100)]
        _, i, j = np.unique(q, axis=0, return_index=True, return_inverse=True); t = j.reshape(-1)[inv.reshape(-1)].reshape(-1, 3); t = t[(t[:, 0] != t[:, 1]) & (t[:, 1] != t[:, 2]) & (t[:, 0] != t[:, 2])]
        P.append(p[g][i]); N.append(nn[g][i]); M.append(np.full(len(i), NAMA.index(m))); T.append(t + n); n += len(i)
    return np.vstack(P), np.vstack(N), np.concatenate(M), np.vstack(T)
J = [padat(k) for k in (kum, rd, kanta, unik)]
def dunia():
    V, F, n = [], [], 0
    def t(p, f):
        nonlocal n; V.append(p); F.append(f + n); n += len(p)
    for s in (1, -1):
        t(J[0][0] * [s, 1, 1], J[0][3])
        for w in (1.265, -1.265): t(J[1][0] * [s, 1, 1] + [s * .735, .305, w], J[1][3])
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
nama = ['badan', 'roda', 'kanta', 'lain']; buf = [struct.pack('<i', len(J))]
for i, (P, N, M, T) in enumerate(J):
    print(nama[i], len(P), len(T), {NAMA[k]: int((M == k).sum()) for k in np.unique(M)}); assert len(P) < 65536; A = np.ones(len(P)) if i == 2 or '--laju' in sys.argv else ao(P + ([.735, .305, 1.265] if i == 1 else [0, 0, 0]), N)
    W = np.array([BAHAN[n][0] for n in NAMA])[M]; E = np.array([[BAHAN[n][1], BAHAN[n][2], BAHAN[n][3], BAHAN[n][4]] for n in NAMA], float)[M]
    Z = np.zeros(len(P), dtype=[('p', '<f4', 3), ('n', 'i1', 4), ('w', 'u1', 4), ('b', 'u1', 4)]); Z['p'] = P; Z['n'][:, :3] = np.clip(np.round(N / (np.linalg.norm(N, axis=1)[:, None] + 1e-12) * 127), -127, 127)
    Z['w'][:, :3] = np.round(np.sqrt(W) * 255); Z['w'][:, 3] = np.round(A * 255); Z['b'] = np.round(E * 255)
    buf += [struct.pack('<ii', len(P), T.size), Z.tobytes(), T.astype('<u2').tobytes()]; print(nama[i], 'bucu', len(P), 'segi tiga', len(T))
    m = bpy.data.meshes.new(nama[i]); m.from_pydata([(p[0], -p[2], p[1]) for p in P], [], T.tolist())
    for n in NAMA:
        mt = bpy.data.materials.get(n) or bpy.data.materials.new(n); mt.diffuse_color = (*BAHAN[n][0], 1); mt.use_nodes = True; bs = mt.node_tree.nodes['Principled BSDF']; bs.inputs['Base Color'].default_value = (*BAHAN[n][0], 1); bs.inputs['Roughness'].default_value = 1 - .9 * BAHAN[n][2]; bs.inputs['Metallic'].default_value = BAHAN[n][4] * (n != 'kanta_merah'); m.materials.append(mt)
    m.polygons.foreach_set('material_index', M[T[:, 0]]); m.polygons.foreach_set('use_smooth', np.ones(len(T), bool)); m.normals_split_custom_set_from_vertices([(n[0], -n[2], n[1]) for n in N])
    for s, x, w in ([(1, 0, 0), (-1, 0, 0)] if i in (0, 2) else [(1, 0, 0)] if i == 3 else [(s, s * .735, w) for s in (1, -1) for w in (1.265, -1.265)]):
        o = bpy.data.objects.new(nama[i], m); bpy.context.collection.objects.link(o); o.scale.x = s; o.location = (x, -w, .305 if i == 1 else 0)
open(os.path.join(ASET, 'jazz.bin'), 'wb').write(b''.join(buf)); ob.hide_set(True); ob.hide_render = True; ob.name = 'Sangkar (subdivision)'
if '--laju' not in sys.argv: bpy.ops.wm.save_as_mainfile(filepath=os.path.join(DIR, 'jazz.blend'), compress=True)
