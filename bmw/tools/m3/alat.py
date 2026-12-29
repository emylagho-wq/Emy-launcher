"""Alat bina jaring dalam Blender: sapu keratan, badan putaran, paip, kotak, teks. Paksi model: x sisi, y atas, z depan."""
import bpy, numpy as np
from math import sin, cos, pi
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

def bola(k, mat, c, r, gepeng=1., n=18):
    bpy.ops.mesh.primitive_uv_sphere_add(segments=n, ring_count=10, radius=r); me = objek_mesh(bpy.context.object)
    for v in me.vertices: x, y, z = v.co.x, v.co.z, -v.co.y; v.co = (x + c[0], -(z * gepeng + c[2]), y + c[1])
    dari_mesh(k, mat, me, 80)

def teks(k, tulis, saiz, c, s, tebal=.002, mat='putih', condong=0., lebar=1.):
    cu = bpy.data.curves.new('p', 'FONT'); cu.body = tulis; cu.size = saiz; cu.align_x = 'CENTER'; cu.align_y = 'CENTER'; cu.extrude = .0008; cu.resolution_u = 3; cu.offset = tebal; cu.shear = condong
    o = bpy.data.objects.new('p', cu); bpy.context.collection.objects.link(o); m = objek_mesh(o)
    for v in m.vertices: x, yy, z = v.co; v.co = (c[0] + x * s * lebar, -(c[2] + s * z), yy + c[1])
    dari_mesh(k, mat, m, 30)
