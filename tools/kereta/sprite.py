# Kereta 3D untuk peta: model .blend -> gambar kecil dalam assets/peta-kereta
# 36 arah (setiap 10 darjah; 0 = dilihat dari belakang) pada sudut kamera navigasi, dan satu dari atas. Cat dalam lapisan berasingan supaya warna boleh ditukar.
# Guna: python tools/kereta/sprite.py <blend> <folder keluar> [ujian]
import bpy, math, sys, pathlib, tempfile
import numpy as np
from mathutils import Vector
from PIL import Image
blend, keluar = sys.argv[1:3]; uji = len(sys.argv) > 3
bpy.ops.wm.open_mainfile(filepath=str(pathlib.Path(blend).resolve()))
s = bpy.context.scene
for o in list(bpy.data.objects):
    if o.type != 'MESH': bpy.data.objects.remove(o, do_unlink=True)
    elif o.name.startswith('Sangkar'): o.hide_render = True
    else: o.hide_render = False; o.hide_set(False)
W = {'cat': ((1, 1, 1), .28, .0), 'plastik': ((.03, .03, .035), .6, 0), 'hitam': ((.012, .012, .014), .5, 0), 'kaca': ((.02, .03, .045), .06, 0), 'karbon': ((.03, .03, .03), .35, 0), 'krom': ((.75, .77, .8), .2, 1), 'satin': ((.4, .42, .45), .35, 1)}
def bahan(m, w, kasar, logam, pancar=0):
    m.use_nodes = True; n = m.node_tree.nodes; n.clear(); b = n.new('ShaderNodeBsdfPrincipled'); o = n.new('ShaderNodeOutputMaterial'); m.node_tree.links.new(b.outputs[0], o.inputs[0])
    b.inputs['Base Color'].default_value = (*w, 1); b.inputs['Roughness'].default_value = kasar; b.inputs['Metallic'].default_value = logam
    if pancar: b.inputs['Emission Color'].default_value = (*w, 1); b.inputs['Emission Strength'].default_value = pancar
print('bahan', [m.name for m in bpy.data.materials])
for m in bpy.data.materials:
    k = m.name.split('.')[0]
    if k in W: bahan(m, *W[k])
    elif any(x in k for x in ('belakang', 'brek', 'merah')): bahan(m, (.8, .01, .01), .3, 0, 2.5)
    elif any(x in k for x in ('lampu', 'putih')): bahan(m, (.9, .95, 1), .2, 0, 1)
w = s.world or bpy.data.worlds.new('w'); s.world = w; w.use_nodes = True
w.node_tree.nodes['Background'].inputs[0].default_value = (.62, .7, .85, 1); w.node_tree.nodes['Background'].inputs[1].default_value = .55
kam = bpy.data.objects.new('k', bpy.data.cameras.new('k')); s.collection.objects.link(kam); s.camera = kam
pusat = bpy.data.objects.new('p', None); s.collection.objects.link(pusat); kam.parent = pusat
def lampu(jenis, tenaga, arah, saiz):
    l = bpy.data.lights.new('l', jenis); l.energy = tenaga; o = bpy.data.objects.new('l', l); s.collection.objects.link(o); o.parent = pusat
    if jenis == 'SUN': l.angle = saiz
    o.rotation_euler = Vector(arah).to_track_quat('-Z', 'Y').to_euler()
lampu('SUN', 3.2, (.5, .45, -1), .3); lampu('SUN', .8, (-.8, .3, -.4), .6)
S = 240
s.render.engine = 'CYCLES'; s.cycles.samples = 40; s.cycles.use_denoising = False; s.cycles.max_bounces = 4
s.render.resolution_x = s.render.resolution_y = S; s.render.resolution_percentage = 100; s.render.film_transparent = True
s.view_settings.view_transform = 'Standard'; s.render.image_settings.file_format = 'PNG'; s.render.image_settings.color_mode = 'RGBA'
kam.data.type = 'PERSP'; kam.data.angle = math.radians(20); d = 5.6 / (2 * math.tan(math.radians(10)))
tmp = tempfile.mkdtemp()
def gambar(yaw, condong, n):
    # hadapan kereta ke -y dalam model; kamera di belakang (+y)
    pusat.location = (0, 0, .45); pusat.rotation_euler = (0, 0, yaw)
    r = math.radians(condong); kam.location = (0, d * math.sin(r), d * math.cos(r))
    kam.rotation_euler = (-kam.location).to_track_quat('-Z', 'Y').to_euler() if condong else (0, 0, math.pi)
    s.render.filepath = f'{tmp}/{n}.png'; bpy.ops.render.render(write_still=True)
    return np.asarray(Image.open(s.render.filepath).convert('RGBA')).astype(np.float32)
cat = bpy.data.materials['cat']; N = 36
K = pathlib.Path(keluar); K.mkdir(parents=True, exist_ok=True)
# kiri: gambar tanpa warna cat; kanan: topeng cahaya cat (alfa)
for n, i, c in ([(f'{i:02d}', i, 60) for i in range(N)] + [('atas', 0, 0)]) if not uji else [('00', 0, 60)]:
    yaw = -math.radians(i * 360 / N)
    bahan(cat, *W['cat']); a = gambar(yaw, c, 'a')
    bahan(cat, (0, 0, 0), *W['cat'][1:]); b = gambar(yaw, c, 'b')
    beza = np.clip(a[..., :3] - b[..., :3], 0, 255).mean(-1)
    helai = Image.new('RGBA', (S * 2, S))
    helai.paste(Image.fromarray(b.astype(np.uint8), 'RGBA'), (0, 0))
    helai.paste(Image.fromarray(np.dstack([np.full((S, S, 3), 255, np.float32), beza]).astype(np.uint8), 'RGBA'), (S, 0))
    helai.save(K / f'{n}.webp', quality=86, method=6)
