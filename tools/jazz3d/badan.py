"""Badan Jazz GK facelift: sangkar panel (separuh kereta) + Mirror + Subdivision Surface.
Paksi model: x kanan/kiri, y atas, z depan (sama dengan app). Dalam Blender: (x, -z, y)."""
import bpy, bmesh
from math import hypot

# pelan badan pada bahagian paling lebar: (x, z), dari tengah depan ke tengah belakang
PELAN = [(0, 2.020), (.27, 2.004), (.50, 1.950), (.675, 1.845), (.775, 1.715), (.815, 1.60), (.836, 1.44), (.843, 1.265), (.845, 1.08), (.846, .93),
         (.846, .78), (.847, .35), (.847, -.15), (.847, -.60), (.845, -.93), (.842, -1.08), (.836, -1.265), (.824, -1.44), (.800, -1.60),
         (.762, -1.735), (.660, -1.862), (.42, -1.930), (0, -1.950)]
N = len(PELAN)
# baris bawah -> atas: (y, jarak masuk) bagi depan, sisi, belakang
DEPAN = [(.175, .22), (.172, .060), (.215, .012), (.300, .004), (.400, .000), (.500, .004), (.590, .022), (.650, .038), (.715, .062), (.768, .115)]
SISI = [(.185, .26), (.180, .050), (.225, .010), (.330, .006), (.450, .022), (.600, .024), (0, .025), (1, .000), (2, .014), (3, .052)]
BLKG = [(.245, .22), (.235, .060), (.280, .016), (.370, .004), (.480, .000), (.590, .006), (.660, .040), (.790, .046), (.930, .058), (1.030, .085)]
swage = lambda z: .735 + (1.0 - z) * .068
belt = lambda z: .925 + (.93 - z) * .070
JENIS = [0, 0, 0, 0, .28, .62, .9, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, .82, .45, .12, 0, 0]   # berat sisi
M = len(DEPAN)

def sisi_y(k, z):
    y, d = SISI[k]
    if y in (0, 1, 2, 3) and k >= 6:
        y = {0: swage(z) - .045, 1: swage(z), 2: swage(z) + (belt(z) - swage(z)) * .55, 3: belt(z)}[y]
        if k == 9 and z > .93: y = .925 - (z - .93) * .115 - max(0, z - 1.35) ** 2 * .10   # bahu di atas spatbor
        if k == 8 and z > .93: y = min(y, sisi_y(9, z)[0] - .030)
        if k == 7 and z > 1.1: y -= (z - 1.1) * .06
    return y, d

def cari_normal(j):
    a, b = PELAN[max(0, j - 1)], PELAN[min(N - 1, j + 1)]
    tx, tz = b[0] - a[0], b[1] - a[1]
    if j in (0, N - 1): return (0, 1 if j == 0 else -1)
    l = hypot(tx, tz); return (-tz / l, tx / l)

def titik(j, k):
    (x, z), (nx, nz), w = PELAN[j], cari_normal(j), JENIS[j]
    hujung = DEPAN if j < N / 2 else BLKG
    ys, ds = sisi_y(k, z); yh, dh = hujung[k]
    y, d = yh + (ys - yh) * w, dh + (ds - dh) * w
    return (max(0, x - nx * d) if 0 < j < N - 1 else 0, y, z - nz * d)

lerp = lambda a, b, t: tuple(p + (q - p) * t for p, q in zip(a, b))
def coons(bawah, atas, kiri, kanan, cembung=(0, 0, 0)):
    """bawah/atas: n titik; kiri/kanan: m titik. Pulang grid[m][n]."""
    n, m, g = len(bawah), len(kiri), []
    for i in range(m):
        v, r = i / (m - 1), []
        for j in range(n):
            u = j / (n - 1)
            a, b = lerp(bawah[j], atas[j], v), lerp(kiri[i], kanan[i], u)
            c = lerp(lerp(bawah[0], bawah[-1], u), lerp(atas[0], atas[-1], u), v)
            k = 16 * u * (1 - u) * v * (1 - v)
            r.append(tuple(p + q - s + e * k for p, q, s, e in zip(a, b, c, cembung)))
        g.append(r)
    return g

COWL = [(0, 1.000, 1.075), (.24, .997, 1.060), (.45, .985, 1.020), (.63, .965, .965), None]
KACA_ATAS = [(0, 1.447, .175), (.21, 1.444, .165), (.38, 1.434, .140), (.505, 1.418, .100), (.572, 1.396, .040)]
REL = [None, (.588, 1.418, -.10), (.598, 1.428, -.32), (.602, 1.430, -.56), (.600, 1.426, -.80), (.595, 1.418, -.98), (.588, 1.407, -1.14), (.578, 1.392, -1.30), (.565, 1.372, -1.45), (.545, 1.350, -1.585)]
BLKG_ATAS = [None, (.500, 1.352, -1.655), (.40, 1.366, -1.690), (.22, 1.382, -1.708), (0, 1.388, -1.712)]
TENGAH_BUMBUNG = [1.447, 1.490, 1.513, 1.521, 1.518, 1.508, 1.494, 1.474, 1.448, 1.388]

def bina_sangkar():
    bm = bmesh.new(); V = {}
    def v(p):
        k = tuple(round(c * 1e4) for c in p)
        if k not in V: V[k] = bm.verts.new((p[0], -p[2], p[1]))
        return V[k]
    lipat = {}
    def tanda(a, b, c): lipat[frozenset((a, b))] = c
    bawah = [[v(titik(j, k)) for j in range(N)] for k in range(M)]
    for k in range(M - 1):
        for j in range(N - 1): bm.faces.new((bawah[k][j], bawah[k][j + 1], bawah[k + 1][j + 1], bawah[k + 1][j]))
    T = lambda j: titik(j, M - 1)
    cowl = COWL[:4] + [T(9)]
    # bonet
    kiri = [(0, y, z) for y, z in zip((.768, .838, .888, .930, .967, 1.0), (T(0)[2], 1.80, 1.62, 1.44, 1.26, 1.075))]
    bonet = coons([T(j) for j in range(5)], cowl, kiri, [T(j) for j in range(4, 10)], (0, .020, 0))
    bonet = [[(x, y + (.013 if b == 2 and 0 < a < 5 else 0), z) for b, (x, y, z) in enumerate(r)] for a, r in enumerate(bonet)]   # garis tajam bonet
    G = [[v(p) for p in r] for r in bonet]
    for a in range(5):
        for b in range(4): bm.faces.new((G[a][b], G[a][b + 1], G[a + 1][b + 1], G[a + 1][b]))
    # rumah kaca
    asas = cowl + [T(j) for j in range(10, N)]
    atas = KACA_ATAS + REL[1:] + BLKG_ATAS[1:]
    n = len(asas); assert n == len(atas), (n, len(atas))
    R = []
    for i, t in enumerate((0, .30, .66, 1)):
        baris = []
        for j in range(n):
            p = list(lerp(asas[j], atas[j], t)); b = 4 * t * (1 - t)
            if j < 5: p[2] += .028 * b * (1 - j / 5); p[1] += .016 * b
            elif j < 14: p[0] += .020 * b
            else: p[2] -= .030 * b; p[0] += .008 * b * (j < n - 1)
            baris.append(v(tuple(p)))
        R.append(baris)
    for i in range(3):
        for j in range(n - 1): bm.faces.new((R[i][j], R[i][j + 1], R[i + 1][j + 1], R[i + 1][j]))
    # bumbung
    zs = [.175] + [r[2] for r in REL[1:9]] + [-1.712]
    tengah = [(0, y, z) for y, z in zip(TENGAH_BUMBUNG, zs)]
    depan, sisi = KACA_ATAS, [KACA_ATAS[4]] + REL[1:]
    belakang = [BLKG_ATAS[4], BLKG_ATAS[3], BLKG_ATAS[2], BLKG_ATAS[1], REL[9]]
    B = coons(depan, belakang, tengah, sisi, (0, .012, 0)); H = [[v(p) for p in r] for r in B]
    for a in range(9):
        for b in range(4): bm.faces.new((H[a][b], H[a][b + 1], H[a + 1][b + 1], H[a + 1][b]))
    # kedutan (crease)
    for j in range(N - 1):
        w = JENIS[j]
        tanda(bawah[7][j], bawah[7][j + 1], .75 * w)          # garis tajam sisi
        tanda(bawah[2][j], bawah[2][j + 1], .45)
        tanda(bawah[9][j], bawah[9][j + 1], .35 if j < 9 else .55)   # tepi bonet / garis tingkap
    for a in range(5): tanda(G[a][2], G[a + 1][2], .6)       # garis bonet
    for j in range(4): tanda(cowl_v(v, cowl, j), cowl_v(v, cowl, j + 1), .5)
    for i in range(3): tanda(R[i][13], R[i + 1][13], .25)
    for j in range(4, n - 1): tanda(R[3][j], R[3][j + 1], .30 if j < 13 else .55)
    bm.normal_update()
    lay = bm.edges.layers.float.get('crease_edge') or bm.edges.layers.float.new('crease_edge')
    for e in bm.edges:
        c = lipat.get(frozenset(e.verts))
        if c: e[lay] = c
    me = bpy.data.meshes.new('Sangkar'); bm.to_mesh(me); bm.free()
    ob = bpy.data.objects.new('Badan', me); bpy.context.collection.objects.link(ob)
    m = ob.modifiers.new('Cermin', 'MIRROR'); m.use_axis = (True, False, False); m.merge_threshold = .0005
    s = ob.modifiers.new('Subdivision', 'SUBSURF'); s.levels = s.render_levels = 2
    for p in me.polygons: p.use_smooth = True
    return ob
def cowl_v(v, cowl, j): return v(cowl[j])
