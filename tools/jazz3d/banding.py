"""Render model dari kamera gambar rujukan dan letak sebelah-menyebelah. python banding.py keluar.jpg a|c [sangkar]"""
import sys, os, bpy, numpy as np
from mathutils import Matrix
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import kamera as KM
RUJ = os.environ.get('RUJ', 'ruj'); SKALA = dict(a=.5, b=1.6, c=2, e=.9)
def kamera(k):
    w, h = KM.SAIZ[k]; s = SKALA[k]; rt, up, f = KM.paksi(k); o = KM.asal(k)
    B = lambda v: (v[0], -v[2], v[1]); cam = bpy.data.cameras.new('k'); ob = bpy.data.objects.new('k', cam); bpy.context.collection.objects.link(ob)
    m = np.eye(4); m[:3, 0], m[:3, 1], m[:3, 2], m[:3, 3] = B(rt), B(up), B(-f), B(o); ob.matrix_world = Matrix(m.tolist())
    cam.sensor_fit = 'HORIZONTAL'; cam.sensor_width = 36; cam.lens = np.exp(KM.C[k][6]) / w * 36; cam.clip_end = 100
    sc = bpy.context.scene; sc.camera = ob; sc.render.resolution_x, sc.render.resolution_y = int(w * s), int(h * s)
def sedia(sampel=12):
    sc = bpy.context.scene; sc.render.engine = 'CYCLES'; sc.cycles.samples = sampel; sc.cycles.use_denoising = False; sc.view_settings.view_transform = 'Standard'
    w = bpy.data.worlds.new('w'); sc.world = w; w.use_nodes = True; w.node_tree.nodes['Background'].inputs[0].default_value = (.55, .57, .6, 1); w.node_tree.nodes['Background'].inputs[1].default_value = .55
    for loc, e, s in (((3, -4, 6), 330, 3), ((-5, -3, 3), 100, 2), ((5, 2, 3), 160, 1)):
        l = bpy.data.lights.new('l', 'AREA'); l.energy = e; l.size = s; o = bpy.data.objects.new('l', l); o.location = loc; bpy.context.collection.objects.link(o); o.rotation_euler = (-o.location).to_track_quat('-Z', 'Y').to_euler()
if __name__ == '__main__':
    keluar, ks = sys.argv[1], sys.argv[2]
    if 'sangkar' in sys.argv:
        import badan; bpy.ops.wm.read_factory_settings(use_empty=True); ob = badan.bina_sangkar()
        m = bpy.data.materials.new('m'); m.use_nodes = True; b = m.node_tree.nodes['Principled BSDF']; b.inputs['Base Color'].default_value = (.5, .5, .5, 1); b.inputs['Roughness'].default_value = .28; b.inputs['Metallic'].default_value = .4; ob.data.materials.append(m)
        for s in (1, -1):
            for z in (1.265, -1.265): bpy.ops.mesh.primitive_cylinder_add(vertices=48, radius=.305, depth=.20, location=(s * .70, -z, .305), rotation=(0, np.pi / 2, 0))
    else: bpy.ops.wm.open_mainfile(filepath=os.path.join(os.path.dirname(os.path.abspath(__file__)), 'jazz.blend'))
    if 'sangkar' not in sys.argv: bpy.data.materials['cat'].node_tree.nodes['Principled BSDF'].inputs['Base Color'].default_value = (.42, .42, .41, 1); bpy.data.materials['kanta'].node_tree.nodes['Principled BSDF'].inputs['Alpha'].default_value = .12; bpy.data.materials['kanta_merah'].node_tree.nodes['Principled BSDF'].inputs['Alpha'].default_value = .45
    sedia(24); T = []
    z = [float(a[5:]) for a in sys.argv if a.startswith('zoom=')]; pot = [a[4:] for a in sys.argv if a.startswith('pot=')]
    for k in ks:
        kamera(k)
        if pot: r = bpy.context.scene.render; r.use_border = r.use_crop_to_border = True; r.border_min_x, r.border_max_x, r.border_min_y, r.border_max_y = map(float, pot[0].split(',')); r.resolution_x = int(r.resolution_x * z[0]); r.resolution_y = int(r.resolution_y * z[0])
        f = keluar + k + '.png'; bpy.context.scene.render.filepath = f; bpy.ops.render.render(write_still=True); T.append(f)
    from PIL import Image
    im = []
    for k, f in zip(ks, T):
        a = Image.open(f).convert('RGB'); r = Image.open(os.path.join(RUJ, k + '.jpg')).convert('RGB')
        if pot: x0, x1, y0, y1 = map(float, pot[0].split(',')); r = r.crop((int(x0 * r.width), int((1 - y1) * r.height), int(x1 * r.width), int((1 - y0) * r.height)))
        r = r.resize(a.size); im.append((a, r)); 
    H = sum(a.size[1] for a, _ in im); W = max(a.size[0] for a, _ in im); o = Image.new('RGB', (W * 2, H)); y = 0
    for a, r in im: o.paste(a, (0, y)); o.paste(Image.blend(a, r, .5) if 'tindih' in sys.argv else r, (W, y)); y += a.size[1]
    o.save(keluar, quality=88)
