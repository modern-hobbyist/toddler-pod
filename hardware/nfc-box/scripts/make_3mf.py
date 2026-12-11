# Builds BambuStudio project 3MFs for the NFC box and card. Needs two reference 3MFs saved from the BambuStudio GUI
# (set BAMBU_REF_PROJECT and BAMBU_REF_TWO_FILAMENT):
#  - layout/metadata: a GUI-saved project (no G-code)
#  - X2D two-filament project_settings.config: a two-filament .gcode.3mf (its G-code is not copied)
# Parts go in print orientation. Does not slice. Kif, 2026-12-04 (V1), V2 rounded rectangle same day: same plate positions, all parts checked inside the bed and the right-nozzle reach.
import os
import sys, json, zipfile, uuid, io, numpy as np, trimesh
from PIL import Image
J = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..') + '/'
# Two BambuStudio reference projects (not in this repo); point these at your own GUI-saved X2D 3MFs.
REF_PROJ = os.environ.get('BAMBU_REF_PROJECT', 'reference/project.3mf')
REF_2F = os.environ.get('BAMBU_REF_TWO_FILAMENT', 'reference/two-filament.gcode.3mf')
APP = 'BambuStudio-02.09.01.70'
f = lambda x: ('%.9g' % x)

def flip_top_down(m, H=47.3):
    m = m.copy(); T = np.eye(4); T[1, 1] = -1; T[2, 2] = -1; T[2, 3] = H; m.apply_transform(T); return m  # rotate 180 deg about X

def build(out, title, parts, colours, tower, thumbs):
    """parts: [(name, trimesh in plate coords, extruder)]"""
    allV = np.vstack([p[1].vertices for p in parts]); lo, hi = allV.min(0), allV.max(0)
    objs, items, cfg_objs, inst = [], [], [], []
    # one object per physical piece group: parts sharing a group key become one object (shell + ring)
    groups = {}
    for name, m, ext, grp in parts: groups.setdefault(grp, []).append((name, m, ext))
    oid = 1; obj_xml = []; build_items = []; main_objs = []; model_cfg = []; plate_inst = []
    for gi, (grp, plist) in enumerate(groups.items()):
        V = np.vstack([m.vertices for _, m, _ in plist]); glo, ghi = V.min(0), V.max(0)
        item = np.array([(glo[0] + ghi[0]) / 2, (glo[1] + ghi[1]) / 2, 0.0])
        comps, pcfg = [], []
        for name, m, ext in plist:
            c = (m.vertices.min(0) + m.vertices.max(0)) / 2; off = c - item; L = m.vertices - c
            verts = '\n'.join('     <vertex x="%s" y="%s" z="%s"/>' % (f(a), f(b), f(cc)) for a, b, cc in L)
            tris = '\n'.join('     <triangle v1="%d" v2="%d" v3="%d"/>' % tuple(t) for t in m.faces)
            obj_xml.append(f'  <object id="{oid}" p:UUID="{uuid.uuid4()}" type="model">\n   <mesh>\n    <vertices>\n{verts}\n    </vertices>\n    <triangles>\n{tris}\n    </triangles>\n   </mesh>\n  </object>')
            comps.append(f'    <component p:path="/3D/Objects/object_1.model" objectid="{oid}" p:UUID="{uuid.uuid4()}" transform="1 0 0 0 1 0 0 0 1 {f(off[0])} {f(off[1])} {f(off[2])}"/>')
            mm = '1 0 0 %s 0 1 0 %s 0 0 1 %s 0 0 0 1' % tuple(repr(float(x)) for x in off)
            pcfg.append(f'''    <part id="{oid}" subtype="normal_part" uuid="{uuid.uuid4()}">
      <metadata key="name" value="{name}"/>
      <metadata key="matrix" value="{mm}"/>
      <metadata key="source_file" value="{title}.3mf"/>
      <metadata key="source_object_id" value="{gi}"/>
      <metadata key="source_volume_id" value="{len(pcfg)}"/>
      <metadata key="source_offset_x" value="{repr(float(off[0]))}"/>
      <metadata key="source_offset_y" value="{repr(float(off[1]))}"/>
      <metadata key="source_offset_z" value="{repr(float(off[2]))}"/>
      <metadata key="extruder" value="{ext}"/>
      <mesh_stat face_count="{len(m.faces)}" edges_fixed="0" degenerate_facets="0" facets_removed="0" facets_reversed="0" backwards_edges="0"/>
    </part>''')
            oid += 1
        aid = 1000 + gi
        main_objs.append(f'  <object id="{aid}" p:UUID="{uuid.uuid4()}" type="model">\n   <components>\n' + '\n'.join(comps) + '\n   </components>\n  </object>')
        build_items.append(f'  <item objectid="{aid}" p:UUID="{uuid.uuid4()}" transform="1 0 0 0 1 0 0 0 1 {f(item[0])} {f(item[1])} 0" printable="1"/>')
        nf = sum(len(m.faces) for _, m, _ in plist)
        model_cfg.append(f'  <object id="{aid}">\n    <metadata key="name" value="{grp}"/>\n    <metadata key="extruder" value="{plist[0][2]}"/>\n    <metadata face_count="{nf}"/>\n' + '\n'.join(pcfg) + '\n  </object>')
        plate_inst.append(f'    <model_instance>\n      <metadata key="object_id" value="{aid}"/>\n      <metadata key="instance_id" value="0"/>\n      <metadata key="identify_id" value="{gi + 1}"/>\n    </model_instance>')
    NS = 'xmlns="http://schemas.microsoft.com/3dmanufacturing/core/2015/02" xmlns:BambuStudio="http://schemas.bambulab.com/package/2021" xmlns:p="http://schemas.microsoft.com/3dmanufacturing/production/2015/06" requiredextensions="p"'
    objects_model = f'<?xml version="1.0" encoding="UTF-8"?>\n<model unit="millimeter" xml:lang="en-US" {NS}>\n <metadata name="BambuStudio:3mfVersion">1</metadata>\n <resources>\n' + '\n'.join(obj_xml) + '\n </resources>\n <build/>\n</model>\n'
    meta = ['Application', 'BambuStudio:3mfVersion', 'Copyright', 'CreationDate', 'Description', 'Designer', 'DesignerCover', 'DesignerUserId', 'License', 'ModificationDate', 'Origin', 'ProfileCover', 'ProfileDescription', 'ProfileTitle', 'Title']
    vals = {'Application': APP, 'BambuStudio:3mfVersion': '1', 'CreationDate': '2026-12-04', 'ModificationDate': '2026-12-04', 'Title': title}
    md = '\n'.join(f' <metadata name="{k}">{vals.get(k, "")}</metadata>' for k in meta)
    main_model = f'<?xml version="1.0" encoding="UTF-8"?>\n<model unit="millimeter" xml:lang="en-US" {NS}>\n{md}\n <resources>\n' + '\n'.join(main_objs) + f'\n </resources>\n <build p:UUID="{uuid.uuid4()}">\n' + '\n'.join(build_items) + '\n </build>\n</model>\n'
    nfil = len(colours)
    model_settings = '<?xml version="1.0" encoding="UTF-8"?>\n<config>\n' + '\n'.join(model_cfg) + f'''
  <plate>
    <metadata key="plater_id" value="1"/>
    <metadata key="plater_name" value=""/>
    <metadata key="locked" value="false"/>
    <metadata key="filament_map_mode" value="Manual"/>
    <metadata key="filament_maps" value="{' '.join(str(i + 1) for i in range(nfil))}"/>
    <metadata key="filament_volume_maps" value="{' '.join('0' for _ in range(nfil))}"/>
    <metadata key="thumbnail_file" value="Metadata/plate_1.png"/>
    <metadata key="thumbnail_no_light_file" value="Metadata/plate_no_light_1.png"/>
    <metadata key="top_file" value="Metadata/top_1.png"/>
    <metadata key="pick_file" value="Metadata/pick_1.png"/>
''' + '\n'.join(plate_inst) + '\n  </plate>\n  <assemble>\n  </assemble>\n</config>\n'
    rp = zipfile.ZipFile(REF_PROJ); r2 = zipfile.ZipFile(REF_2F)
    ps = json.loads(r2.read('Metadata/project_settings.config'))
    cols = colours + [colours[-1]] * (2 - nfil)
    ps.update({'filament_colour': cols, 'filament_map_mode': 'Manual', 'filament_map': ['1', '2'], 'physical_extruder_map': ['1', '0']})
    ps.update({'enable_support': '0'})   # V2: the Mist reference had supports on; this design needs none (Charlie can turn them on in BambuStudio)
    if tower: ps.update({'enable_prime_tower': '1', 'prime_tower_width': '35', 'wipe_tower_x': [str(tower[0])], 'wipe_tower_y': [str(tower[1])]})
    else: ps.update({'enable_prime_tower': '0'})
    slice_info = '<?xml version="1.0" encoding="UTF-8"?>\n<config>\n  <header>\n    <header_item key="X-BBL-Client-Type" value="slicer"/>\n    <header_item key="X-BBL-Client-Version" value="02.09.01.70"/>\n  </header>\n</config>\n'
    plate_json = {"bbox_all": [float(lo[0]), float(lo[1]), float(hi[0]), float(hi[1])],
                  "bbox_objects": [{"area": 0.0, "bbox": [float(lo[0]), float(lo[1]), float(hi[0]), float(hi[1])], "id": 1, "layer_height": 0.2, "name": title}],
                  "bed_type": "textured_plate", "filament_colors": cols, "filament_ids": [0, 1], "first_extruder": 0,
                  "first_layer_time": 0.0, "is_seq_print": False, "nozzle_diameter": 0.4, "version": 2}
    def png(path, size):
        b = io.BytesIO(); Image.open(path).convert('RGB').resize(size).save(b, 'PNG'); return b.getvalue()
    iso, top = thumbs
    files = {'[Content_Types].xml': rp.read('[Content_Types].xml'), '_rels/.rels': rp.read('_rels/.rels'),
             '3D/3dmodel.model': main_model.encode(), '3D/_rels/3dmodel.model.rels': rp.read('3D/_rels/3dmodel.model.rels'),
             '3D/Objects/object_1.model': objects_model.encode(),
             'Metadata/plate_1.png': png(iso, (512, 512)), 'Metadata/plate_no_light_1.png': png(iso, (512, 512)),
             'Metadata/plate_1_small.png': png(iso, (128, 128)), 'Metadata/top_1.png': png(top, (512, 512)), 'Metadata/pick_1.png': png(top, (512, 512)),
             'Metadata/plate_1.json': json.dumps(plate_json).encode(), 'Metadata/model_settings.config': model_settings.encode(),
             'Metadata/cut_information.xml': rp.read('Metadata/cut_information.xml'),
             'Metadata/project_settings.config': json.dumps(ps, indent=4).encode(), 'Metadata/slice_info.config': slice_info.encode()}
    with zipfile.ZipFile(out, 'w', zipfile.ZIP_DEFLATED) as z:
        for n, d in files.items(): z.writestr(n, d)
    print('wrote', out, 'bbox', np.round(lo, 2).tolist(), np.round(hi, 2).tolist())

if __name__ == '__main__':
    L = lambda n: trimesh.load(J + 'work/' + n, force='mesh')
    shell = flip_top_down(L('shell.stl')); ring = flip_top_down(L('ring.stl')); base = L('base.stl'); card = L('card.stl')
    shell.apply_translation([72, 128, 0]); ring.apply_translation([72, 128, 0]); base.apply_translation([194, 128, 0])
    card.apply_translation([128 - 100, 128, 0])
    stl = J + 'export/stl/'
    for n, m in (('nfc-box-shell-print', shell), ('nfc-box-light-ring-print', ring), ('nfc-box-base-print', base), ('nfc-card-print', card)):
        m.export(stl + n + '.stl')
    R = J + 'renders/'
    build(J + 'export/nfc-box.3mf', 'nfc-box',
          [('shell (main colour)', shell, 1, 'NFC box shell'), ('light ring (translucent)', ring, 2, 'NFC box shell'), ('base', base, 1, 'NFC box base')],
          ['#D8DDE6', '#FFF4D6'], (110, 200), (R + 'iso-front.png', R + 'top.png'))
    build(J + 'export/nfc-card.3mf', 'nfc-card', [('card (pause at 1.6 mm, drop tag in)', card, 1, 'NFC card')],
          ['#F07840'], None, (R + 'card-front.png', R + 'card-back.png'))
