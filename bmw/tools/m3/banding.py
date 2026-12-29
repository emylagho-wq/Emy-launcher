"""Render model dari kamera gambar rujukan, sebelah-menyebelah atau bertindih.
python banding.py keluar.jpg frh [sangkar] [tindih] [pot=x0,x1,y0,y1 zoom=2]   (RUJ=folder f.png r.png h.png)"""
import sys, os, bpy, numpy as np
from mathutils import Matrix
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import kamera as KM
from PIL import Image, ImageOps
DIR = os.path.dirname(os.path.abspath(__file__)); RUJ = os.environ.get('RUJ', 'ruj')
def kamera(k, s, pot):
    w, h = KM.SAIZ[k]; r, up, f = KM.paksi(k); o = KM.asal(k); B = lambda v: (v[0], -v[2], v[1]); cam = bpy.data.cameras.new('k'); ob = bpy.data.objects.new('k', cam); bpy.context.collection.objects.link(ob)
    m = np.eye(4); m[:3, 0], m[:3, 1], m[:3, 2], m[:3, 3] = B(r), B(up), B(-f), B(o); ob.matrix_world = Matrix(m.tolist()); c = KM.C[k]
    cam.sensor_fit = 'HORIZONTAL'; cam.sensor_width = 36; cam.lens = np.exp(c[6]) / w * 36; cam.clip_end = 100; cam.shift_x = (w / 2 - c[7]) / w; cam.shift_y = (c[8] - h / 2) / w
    sc = bpy.context.scene; sc.camera = ob; rr = sc.render; rr.resolution_x, rr.resolution_y = int(w * s), int(h * s)
    if pot: rr.use_border = rr.use_crop_to_border = True; rr.border_min_x, rr.border_max_x, rr.border_min_y, rr.border_max_y = pot
def sedia(n):
    sc = bpy.context.scene; sc.render.engine = 'CYCLES'; sc.cycles.samples = n; sc.cycles.use_denoising = False; sc.view_settings.view_transform = 'Standard'; sc.cycles.max_bounces = 3
    w = bpy.data.worlds.new('w'); sc.world = w; w.use_nodes = True; w.node_tree.nodes['Background'].inputs[0].default_value = (.55, .57, .6, 1); w.node_tree.nodes['Background'].inputs[1].default_value = .55
    for loc, e, s in (((3, -4, 6), 330, 3), ((-5, -3, 3), 100, 2), ((5, 2, 3), 160, 1)):
        l = bpy.data.lights.new('l', 'AREA'); l.energy = e; l.size = s; o = bpy.data.objects.new('l', l); o.location = loc; bpy.context.collection.objects.link(o); o.rotation_euler = (-o.location).to_track_quat('-Z', 'Y').to_euler()
if __name__ == '__main__':
    keluar, ks, op = sys.argv[1], sys.argv[2], sys.argv[3:]
    if 'sangkar' in op:
        import badan; bpy.ops.wm.read_factory_settings(use_empty=True); ob = badan.bina_sangkar()
        m = bpy.data.materials.new('m'); m.use_nodes = True; b = m.node_tree.nodes['Principled BSDF']; b.inputs['Base Color'].default_value = (.5, .5, .5, 1); b.inputs['Roughness'].default_value = .3; b.inputs['Metallic'].default_value = .4; ob.data.materials.append(m)
        for s in (1, -1):
            for z in (1.406, -1.406): bpy.ops.mesh.primitive_cylinder_add(vertices=48, radius=.325, depth=.25, location=(s * .785, -z, .325), rotation=(0, np.pi / 2, 0))
    else:
        bpy.ops.wm.open_mainfile(filepath=os.path.join(DIR, 'm3.blend')); g = lambda n: bpy.data.materials[n].node_tree.nodes['Principled BSDF'].inputs
        g('cat')['Base Color'].default_value = (.42, .42, .41, 1); g('kanta')['Alpha'].default_value = .10; g('kanta_merah')['Alpha'].default_value = .4
    z = [float(a[5:]) for a in op if a.startswith('zoom=')]; z = z[0] if z else 1.; pot = [a[4:] for a in op if a.startswith('pot=')]; pot = list(map(float, pot[0].split(','))) if pot else None
    sedia(12); im = []
    for k in ks:
        kamera(k, z, pot); f = keluar + k + '.png'; bpy.context.scene.render.filepath = f; bpy.ops.render.render(write_still=True); a = Image.open(f).convert('RGB'); os.remove(f)
        r = Image.open(os.path.join(RUJ, k + '.png')).convert('RGB'); r = ImageOps.mirror(r) if k == 'r' else r; r = ImageOps.autocontrast(r, cutoff=1)
        if pot: r = r.crop((int(pot[0] * r.width), int((1 - pot[3]) * r.height), int(pot[1] * r.width), int((1 - pot[2]) * r.height)))
        im.append((a, r.resize(a.size)))
    o = Image.new('RGB', (max(a.width for a, _ in im) * 2, sum(a.height for a, _ in im))); y = 0
    for a, r in im: o.paste(a, (0, y)); o.paste(Image.blend(a, r, .5) if 'tindih' in op else r, (a.width, y)); y += a.height
    o.save(keluar, quality=88)
