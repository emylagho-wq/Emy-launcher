"""Badan BMW M3 F80: sangkar panel (separuh kereta) + Mirror + Subdivision Surface. Ukuran dari selaras.py.
Paksi model: x sisi, y atas, z depan (sama dengan app). Dalam Blender: (x, -z, y)."""
import bpy, bmesh
import numpy as np
from math import hypot

# pelan badan pada bahagian paling lebar: (x, z), dari tengah depan ke tengah belakang
PELAN = [(0, 2.150), (.28, 2.128), (.50, 2.055), (.67, 1.930), (.785, 1.790), (.850, 1.665), (.886, 1.540), (.900, 1.420), (.898, 1.280), (.880, 1.120), (.863, .920), (.857, .660),
         (.856, .300), (.856, -.100), (.856, -.500), (.861, -.860), (.884, -1.100), (.905, -1.270), (.910, -1.440), (.900, -1.620), (.876, -1.800), (.822, -1.980), (.700, -2.140), (.500, -2.255), (.270, -2.318), (0, -2.340)]
N = len(PELAN)
# baris paling atas: tepi bonet, bahu/garis tingkap, tepi but
ATAS = [(0, .708, 2.010), (.27, .708, 1.990), (.47, .706, 1.930), (.635, .702, 1.835), (.752, .702, 1.715), (.808, .720, 1.590), (.832, .752, 1.460), (.838, .786, 1.340), (.834, .818, 1.210), (.824, .842, 1.060), (.808, .858, .880), (.790, .871, .680),
        (.784, .890, .300), (.778, .912, -.100), (.772, .936, -.500), (.768, .950, -.860), (.768, .957, -1.100), (.768, .963, -1.270), (.768, .968, -1.440), (.762, .963, -1.620), (.742, .951, -1.810), (.698, .944, -1.990), (.598, .946, -2.110), (.440, .951, -2.178), (.240, .955, -2.212), (0, .956, -2.224)]
assert len(ATAS) == N
# baris bawah -> atas: (y, jarak masuk)
DEPAN = [(.180, .26), (.172, .060), (.212, .014), (.285, .004), (.370, .000), (.460, .002), (.545, .018), (.610, .048), (.665, .085)]
SISI = [(.200, .26), (.186, .050), (.222, .024), (.305, .014), (.420, .009), (.560, .002), None, None, None]
BLKG = [(.255, .24), (.232, .070), (.275, .018), (.365, .004), (.470, .000), (.565, .002), (.650, .030), (.770, .090), (.890, .100)]
_g = np.array([(-2.2, .886), (-2.07, .883), (-1.86, .880), (-1.60, .871), (-1.33, .861), (-1.0, .840), (-.32, .798), (-.03, .780), (.38, .746), (.76, .713), (1.04, .682), (1.30, .668), (1.80, .640)])
garis_bahu = lambda z: np.interp(z, _g[:, 0], _g[:, 1])     # garis lipatan melalui pemegang pintu
BERAT = [0, 0, 0, .05, .25, .60, .88, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, .97, .85, .55, .22, .05, 0, 0]
M = 10

def sisi_y(k, z, ya):
    if SISI[k]: return SISI[k]
    g = float(garis_bahu(z)); return {6: (g - .055, .000), 7: (g, .000), 8: (g + (ya - g) * .55, .018)}[k]

def cari_normal(j):
    if j in (0, N - 1): return (0, 1 if j == 0 else -1)
    a, b = PELAN[j - 1], PELAN[j + 1]; tx, tz = b[0] - a[0], b[1] - a[1]; l = hypot(tx, tz); return (-tz / l, tx / l)

def titik(j, k):
    if k == M - 1: return ATAS[j]
    (x, z), (nx, nz), w = PELAN[j], cari_normal(j), BERAT[j]
    if j > N / 2 and k < 4: w = min(1, w * 1.7)      # penjuru bumper belakang rendah, tengah tinggi untuk ekzos
    ys, ds = sisi_y(k, z, ATAS[j][1]); yh, dh = (DEPAN if j < N / 2 else BLKG)[k]
    if j < 4 and k < 4: yh += (.040, .034, .018, .006)[j]
    y, d = yh + (ys - yh) * w, dh + (ds - dh) * w
    return (max(0, x - nx * d) if 0 < j < N - 1 else 0, y, z - nz * d)

lerp = lambda a, b, t: tuple(p + (q - p) * t for p, q in zip(a, b))
def coons(bawah, atas, kiri, kanan, cembung=(0, 0, 0)):
    """bawah/atas: n titik; kiri/kanan: m titik. Pulang grid[m][n]."""
    n, m, g = len(bawah), len(kiri), []
    for i in range(m):
        v, r = i / (m - 1), []
        for j in range(n):
            u = j / (n - 1); a, b = lerp(bawah[j], atas[j], v), lerp(kiri[i], kanan[i], u); c = lerp(lerp(bawah[0], bawah[-1], u), lerp(atas[0], atas[-1], u), v); k = 16 * u * (1 - u) * v * (1 - v)
            r.append(tuple(p + q - s + e * k for p, q, s, e in zip(a, b, c, cembung)))
        g.append(r)
    return g

COWL = [(0, .938, .800), (.23, .940, .785), (.45, .944, .735), (.640, .948, .655)]                       # kaki cermin depan
KACA_ATAS = [(0, 1.345, .150), (.22, 1.341, .140), (.40, 1.326, .112), (.520, 1.300, .070)]              # atas cermin depan
REL = [(.560, 1.302, -.010), (.578, 1.332, -.190), (.583, 1.344, -.370), (.582, 1.346, -.560), (.577, 1.337, -.750), (.568, 1.318, -.910), (.556, 1.294, -1.040), (.540, 1.272, -1.130), (.518, 1.256, -1.195)]   # T11..T19
KAKI_BLK = [(0, 1.006, -1.900), (.21, 1.005, -1.888), (.40, 1.002, -1.850), (.555, .996, -1.775)]        # kaki cermin belakang
BLK_ATAS = [(0, 1.318, -1.235), (.19, 1.312, -1.232), (.35, 1.296, -1.225), (.465, 1.272, -1.212)]
TENGAH_BUMBUNG = [(1.345, .150), (1.368, -.020), (1.384, -.190), (1.393, -.370), (1.396, -.560), (1.392, -.750), (1.378, -.910), (1.356, -1.060), (1.318, -1.235)]
CA, CB = 11, 19      # lajur sisi: kaki tiang A, kaki tiang C

def bina_sangkar():
    bm = bmesh.new(); V = {}
    def v(p):
        k = tuple(round(c * 1e4) for c in p)
        if k not in V: V[k] = bm.verts.new((p[0], -p[2], p[1]))
        return V[k]
    lipat = {}
    def tanda(a, b, c): lipat[frozenset((a, b))] = c
    def muka(G):
        for a in range(len(G) - 1):
            for b in range(len(G[0]) - 1): bm.faces.new((G[a][b], G[a][b + 1], G[a + 1][b + 1], G[a + 1][b]))
        return G
    T = lambda j: ATAS[j]
    B = muka([[v(titik(j, k)) for j in range(N)] for k in range(M)])
    # bonet
    tz = np.array([(2.010, .708), (1.90, .748), (1.70, .800), (1.45, .848), (1.20, .888), (1.0, .915), (.88, .930), (.800, .938)])
    muka([[v(p) for p in r] for r in coons([T(j) for j in range(5)], COWL + [T(CA)], [(0, y, z) for z, y in tz], [T(j) for j in range(4, CA + 1)], (0, .010, 0))])
    # rumah kaca
    asas = COWL + [T(j) for j in range(CA, CB + 1)] + KAKI_BLK[::-1]; atas = KACA_ATAS + REL + BLK_ATAS[::-1]; n = len(asas); assert n == len(atas), (n, len(atas)); R = []
    for t in (0, .30, .66, 1):
        r = []
        for j in range(n):
            p = list(lerp(asas[j], atas[j], t)); b = 4 * t * (1 - t)
            if j < 4: p[2] += .018 * b * (1 - j / 5); p[1] += .032 * b
            elif j < 4 + CB - CA: p[0] += .020 * b
            else: p[2] -= .010 * b; p[1] += .020 * b
            r.append(v(tuple(p)))
        R.append(r)
    muka(R)
    # bumbung
    muka([[v(p) for p in r] for r in coons(KACA_ATAS + REL[:1], BLK_ATAS + REL[-1:], [(0, y, z) for y, z in TENGAH_BUMBUNG], REL, (0, .010, 0))])
    # but
    muka([[v(p) for p in r[::-1]] for r in coons([T(N - 1 - j) for j in range(5)], KAKI_BLK + [T(CB)], [(0, .956, -2.224), (0, .990, -2.06), (0, 1.006, -1.900)], [T(21), T(20), T(CB)], (0, .004, 0))])
    for j in range(N - 1):
        tanda(B[7][j], B[7][j + 1], .25 * BERAT[j]); tanda(B[2][j], B[2][j + 1], .45)
        tanda(B[9][j], B[9][j + 1], .20 if j < 9 else .40 if j < 18 else .20 if j < 21 else .60)
    for j in range(3): tanda(v(COWL[j]), v(COWL[j + 1]), .5)
    for i in range(3): tanda(R[i][3], R[i + 1][3], .3); tanda(R[i][13], R[i + 1][13], .35)
    for j in range(n - 1): tanda(R[3][j], R[3][j + 1], .25 if 3 < j < 13 else .35)
    bm.normal_update(); lay = bm.edges.layers.float.get('crease_edge') or bm.edges.layers.float.new('crease_edge')
    for e in bm.edges:
        c = lipat.get(frozenset(e.verts))
        if c: e[lay] = c
    me = bpy.data.meshes.new('Sangkar'); bm.to_mesh(me); bm.free()
    ob = bpy.data.objects.new('Badan', me); bpy.context.collection.objects.link(ob)
    m = ob.modifiers.new('Cermin', 'MIRROR'); m.use_axis = (True, False, False); m.merge_threshold = .0005
    s = ob.modifiers.new('Subdivision', 'SUBSURF'); s.levels = s.render_levels = 2
    for p in me.polygons: p.use_smooth = True
    return ob
