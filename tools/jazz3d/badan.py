"""Badan Jazz GK facelift: sangkar panel (separuh kereta) + Mirror + Subdivision Surface.
Paksi model: x kanan/kiri, y atas, z depan (sama dengan app). Dalam Blender: (x, -z, y)."""
import bpy, bmesh
from math import hypot

# pelan badan pada bahagian paling lebar: (x, z), dari tengah depan ke tengah belakang
PELAN = [(0, 2.025), (.27, 2.005), (.50, 1.945), (.680, 1.825), (.780, 1.685), (.822, 1.560), (.840, 1.450), (.846, 1.350), (.847, 1.240), (.847, 1.080),
         (.847, .85), (.848, .42), (.848, -.05), (.848, -.55), (.847, -.90), (.846, -1.08), (.843, -1.265), (.835, -1.44), (.812, -1.60),
         (.760, -1.725), (.630, -1.818), (.40, -1.858), (0, -1.875)]
N = len(PELAN)
# baris bawah -> atas: (y, jarak masuk) bagi depan, sisi, belakang
DEPAN = [(.185, .22), (.182, .060), (.225, .014), (.300, .004), (.400, .000), (.500, .004), (.580, .020), (.645, .038), (.710, .062), (.770, .100)]
SISI = [(.225, .26), (.222, .055), (.262, .030), (.340, .020), (.460, .013), (.600, .006), (0, .001), (1, .000), (2, .006), (3, .020)]
BLKG = [(.245, .22), (.235, .060), (.280, .016), (.370, .004), (.480, .000), (.590, .006), (.680, .030), (.800, .040), (.930, .055), (1.020, .075)]
swage = lambda z: .827 - .090 * z
belt = lambda z: 1.003 - .094 * z
JENIS = [0, 0, 0, 0, .28, .60, .86, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, .80, .50, .24, .07, 0]   # berat sisi
M = len(DEPAN)

def sisi_y(k, z):
    y, d = SISI[k]
    if y in (0, 1, 2, 3) and k >= 6:
        y = {0: swage(z) - .045, 1: swage(z), 2: swage(z) + (belt(z) - swage(z)) * .55, 3: belt(z)}[y]
        if z > .7:       # bahu di atas spatbor
            t = z - .7; y9 = .937 - t * .04 - t * t * .125; y7 = .764 - t * .02
            y = {6: y7 - .05, 7: y7, 8: (y7 + y9) / 2, 9: y9}[k]; d += {6: 0, 7: 0, 8: .012, 9: .042}[k] * min(1, t / .35)
        if z < -.5 and k > 7: d += (-.5 - z) * (.04, .10)[k - 8]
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

COWL = [(0, .970, 1.475), (.24, .976, 1.450), (.46, .991, 1.365), (.662, 1.018, 1.220), None]
KACA_ATAS = [(0, 1.418, .360), (.21, 1.416, .355), (.38, 1.411, .340), (.535, 1.400, .310), (.590, 1.388, .230)]
REL = [None, (.594, 1.424, .050), (.600, 1.447, -.18), (.602, 1.458, -.42), (.600, 1.456, -.66), (.594, 1.444, -.90), (.585, 1.424, -1.08), (.572, 1.404, -1.23), (.556, 1.382, -1.36), (.535, 1.360, -1.47)]
BLKG_ATAS = [None, (.490, 1.365, -1.510), (.38, 1.382, -1.530), (.21, 1.395, -1.540), (0, 1.400, -1.545)]
TENGAH_BUMBUNG = [1.418, 1.477, 1.504, 1.520, 1.525, 1.519, 1.508, 1.495, 1.478, 1.400]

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
    kiri = [(0, y, z) for y, z in zip((.770, .834, .877, .912, .941, .966), (T(0)[2], 1.84, 1.75, 1.66, 1.57, 1.475))]
    bonet = coons([T(j) for j in range(5)], cowl, kiri, [T(j) for j in range(4, 10)], (0, .012, 0))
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
            if j < 5: p[2] += .020 * b * (1 - j / 5); p[1] += (.040 + .006 * j) * b; p[0] += .012 * b * (j / 4)
            elif j < 14: p[0] += .020 * b
            else: p[2] -= .030 * b; p[0] += .008 * b * (j < n - 1)
            baris.append(v(tuple(p)))
        R.append(baris)
    for i in range(3):
        for j in range(n - 1): bm.faces.new((R[i][j], R[i][j + 1], R[i + 1][j + 1], R[i + 1][j]))
    # bumbung
    zs = [.360] + [r[2] for r in REL[1:9]] + [-1.545]
    tengah = [(0, y, z) for y, z in zip(TENGAH_BUMBUNG, zs)]
    depan, sisi = KACA_ATAS, [KACA_ATAS[4]] + REL[1:]
    belakang = [BLKG_ATAS[4], BLKG_ATAS[3], BLKG_ATAS[2], BLKG_ATAS[1], REL[9]]
    B = coons(depan, belakang, tengah, sisi, (0, .012, 0)); H = [[v(p) for p in r] for r in B]
    for a in range(9):
        for b in range(4): bm.faces.new((H[a][b], H[a][b + 1], H[a + 1][b + 1], H[a + 1][b]))
    # kedutan (crease)
    for j in range(N - 1):
        w = JENIS[j]
        tanda(bawah[7][j], bawah[7][j + 1], .15 * w)
        tanda(bawah[2][j], bawah[2][j + 1], .45)
        tanda(bawah[9][j], bawah[9][j + 1], .35 if j < 9 else .55)   # tepi bonet / garis tingkap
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
