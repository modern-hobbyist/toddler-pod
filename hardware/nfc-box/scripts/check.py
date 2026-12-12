# Fit and clash checks on the SolidCraft export (work/*.stl) against the bought-part proxies. Kif, 2026-12-02; V2 2026-12-04.
# usage: check.py        checks the SolidCraft STLs in work/ (and their difference from the reference in geom.py)
#        check.py ref    checks the reference geometry itself (used while designing, before the CAD exists)
import os
import sys, json, math, numpy as np, trimesh
from manifold3d import Manifold, CrossSection
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), '.'))
import parts as Pm, geom as G
J = Pm.J; REF = len(sys.argv) > 1 and sys.argv[1] == 'ref'
out = {'mode': 'reference geometry' if REF else 'SolidCraft STLs'}
ref_shell, ref_ring, _ = G.shell_parts(); ref_base, _ = G.base_part()
if REF:
    shell, ring, base = ref_shell, ref_ring, ref_base
else:
    shell = Pm.to_manifold(Pm.load('shell.stl')); ring = Pm.to_manifold(Pm.load('ring.stl')); base = Pm.to_manifold(Pm.load('base.stl'))
cardtm = Pm.load('card.stl'); card = Pm.to_manifold(cardtm)
out['volumes'] = {k: round(m.volume(), 1) for k, m in dict(shell=shell, ring=ring, base=base, card=card).items()}
out['bbox'] = {k: [round(v, 2) for v in m.bounding_box()] for k, m in dict(shell=shell, ring=ring, base=base).items()}
# 1. SolidCraft vs independent reference: symmetric difference
if not REF:
    out['xor_vs_reference_mm3'] = {
        'shell': round((shell - ref_shell).volume() + (ref_shell - shell).volume(), 1),
        'ring': round((ring - ref_ring).volume() + (ref_ring - ring).volume(), 1),
        'base': round((base - ref_base).volume() + (ref_base - base).volume(), 1)}
# 2. clashes of bought parts with printed parts
P = Pm.proxies(); printed = shell + ring + base
cl = {}
for k in ('pn532_pcb', 'pn532_parts', 'switch', 'lever_seated', 'battery', 'usb_plug', 'usb_plug_shell', 'jst_plug', 'jst_wire_bend'):
    cl[k] = round((P[k] ^ printed).volume(), 3)
# feather: watertight components as they are, the rest as their bounding boxes (conservative)
f = P['feather']; pieces = []
for comp in f.split(only_watertight=False):
    if len(comp.faces) < 4: continue
    if comp.is_watertight and comp.volume > 0:
        pieces.append(('mesh', comp.bounds, Pm.to_manifold(comp)))
    else:
        b = comp.bounds
        if np.min(b[1] - b[0]) < 1e-3: continue          # flat slivers lying on a bigger part
        pieces.append(('box', b, Pm.box(b[0][0], b[1][0], b[0][1], b[1][1], b[0][2], b[1][2])))
hits = []
for kind, b, m in pieces:
    v = (m ^ printed).volume()
    if v > 1e-3: hits.append([kind, np.round(b, 2).tolist(), round(v, 3)])
cl['feather_components'] = hits
out['clash_mm3'] = cl
# battery lead and extension (2026-12-12): tubes, mated connector and coil zone vs printed parts, switch, battery, PN532, Feather
others = Manifold.batch_boolean([printed, P['switch'], P['battery'], P['pn532_pcb'], P['pn532_parts'], P['usb_plug_shell']] + [m for _, _, m in pieces],
                                __import__('manifold3d').OpType.Add)
L = lambda k: round(float(np.linalg.norm(np.diff(np.array(P[k]), axis=0), axis=1).sum()), 1)
out['battery_lead'] = {'batt_lead_route_length_mm': L('batt_lead_route'), 'ext_route_length_mm': L('ext_route'),
                       'clash_mm3': {k: round((P[k] ^ others).volume(), 3) for k in ('batt_lead_tube', 'ext_tube', 'ext_connector', 'ext_coil_zone')},
                       'note': 'battery lead about 60 mm stretched (Charlie); extension Adafruit 1131, 500 mm'}
out['clash_note'] = 'expected contact: the two Feather pins pass through the board holes (board bbox), nothing else'
# 3. card: seated and along its insertion path (lever excluded: it yields)
cs = []
for lift in (0, 0.5, 2, 5, 10, 20, 30, 40):
    c = cardtm.copy(); c.apply_transform(Pm.card_seated_T(lift))
    cs.append([lift, round((Pm.to_manifold(c) ^ printed).volume(), 3)])
out['card_vs_box_by_lift_mm3'] = cs
c = cardtm.copy(); c.apply_transform(Pm.card_seated_T(0)); cb = c.bounds
out['card_seated_bounds'] = np.round(cb, 2).tolist()
out['card_proud_mm'] = round(cb[1][2] - G.P['H'], 2)
c2 = cardtm.copy(); c2.apply_transform(Pm.card_seated_T(-0.3)); out['card_0.3_below_seat_overlap_mm3'] = round((Pm.to_manifold(c2) ^ printed).volume(), 3)
# 4. tag to antenna: tag lies on the pocket floor (card z 0.8), 0.35 thick (GoToTags spec); copper on the PCB front (y = 4.7)
tag_y = 1.5 - (0.8 + 0.35 / 2)
out['tag_to_antenna_mm'] = {'card_centred': round(4.7 - tag_y, 2), 'card_against_front_wall': round(4.7 - (tag_y - 0.4), 2),
                            'card_against_reader_wall': round(4.7 - (tag_y + 0.4), 2), 'card_reversed_centred': round(4.7 - (-tag_y), 2)}
tagc_z = Pm.ZSEAT + 16.9; out['tag_centre_vs_antenna_centre_z'] = [round(tagc_z, 2), round(4.0 + 40.4 / 2, 2)]
# 5. base: pushed straight up into the rebate, stopped by the ledge
out['base_locked_clash_mm3'] = round((base ^ shell).volume(), 3)
out['base_up_0.2_clash_mm3'] = round((base.translate([0, 0, 0.2]) ^ shell).volume(), 3)
out['base_insert_path_max_clash_mm3'] = max(round((base.translate([0, 0, -dz]) ^ shell).volume(), 3) for dz in (0.1, 1, 2, 3, 4, 6, 10))
# 6. USB-C: receptacle position against the flat wall and the opening around it
usb = [m for kind, b, m in pieces if kind == 'mesh' and abs(b[1][0] - 50.595) < 0.05 and b[1][1] - b[0][1] > 8]
assert len(usb) == 1, 'receptacle not found'
usb = usb[0]; ub = usb.bounding_box()
W2 = G.P['W2']
out['usb_receptacle_front_x'] = round(ub[3], 3)
out['usb_receptacle_front_behind_outer_face_mm'] = round(W2 - ub[3], 3)
# slice the shell in the thin skin (x = 50.0) and find the hole around the receptacle centre
def x_slice(m, x):
    # rotate so +X becomes +Z, then slice
    r = m.transform(np.array([[0, 1, 0, 0], [0, 0, 1, 0], [1, 0, 0, -x]], dtype=float))   # (y, z, x - x0)
    return r.slice(0.0)
def hole_around(cs, y, z):
    best = None
    for poly in cs.to_polygons():
        pts = np.asarray(poly)
        if pts[:, 0].min() < y < pts[:, 0].max() and pts[:, 1].min() < z < pts[:, 1].max():
            a = np.ptp(pts[:, 0]) * np.ptp(pts[:, 1])
            if best is None or a < best[0]: best = (a, pts)
    return best[1]
uy, uz = G.P['usb_y'], G.P['usb_z']
op = {}
for x in (50.1, 50.84):
    h = hole_around(x_slice(shell, x), uy, uz)
    op[str(x)] = {'y': [round(h[:, 0].min(), 3), round(h[:, 0].max(), 3)], 'z': [round(h[:, 1].min(), 3), round(h[:, 1].max(), 3)],
                  'size_mm': [round(np.ptp(h[:, 0]), 3), round(np.ptp(h[:, 1]), 3)]}
out['usb_opening'] = op
rs = x_slice(usb, 50.3).to_polygons(); rp = np.vstack([np.asarray(q) for q in rs])
rec = {'y': [round(rp[:, 0].min(), 3), round(rp[:, 0].max(), 3)], 'z': [round(rp[:, 1].min(), 3), round(rp[:, 1].max(), 3)]}
out['usb_receptacle_section_x50.3'] = rec
o = op['50.1']
out['usb_clearance_per_side_mm'] = {'-y': round(rec['y'][0] - o['y'][0], 3), '+y': round(o['y'][1] - rec['y'][1], 3),
                                    'bottom': round(rec['z'][0] - o['z'][0], 3), 'top': round(o['z'][1] - rec['z'][1], 3),
                                    'note': 'Adafruit model receptacle is 3.21 tall; spec 3.26, so top+bottom are 0.025 less each with a spec part'}
# true smallest gap in the tight part of the opening, section by section (receptacle outline to opening outline)
def segdist(Pt, A, B):
    AB = B - A; t = np.clip(((Pt[:, None, :] - A[None]) * AB[None]).sum(-1) / (AB * AB).sum(-1)[None], 0, 1)
    C = A[None] + t[..., None] * AB[None]; return np.linalg.norm(Pt[:, None, :] - C, axis=-1).min(1)
gaps = {}
for x in (49.8, 50.0, 50.2):
    r = np.vstack([np.asarray(q) for q in x_slice(usb, x).to_polygons()])
    h = hole_around(x_slice(shell, x), uy, uz)
    gaps[str(x)] = round(float(segdist(r, h, np.roll(h, -1, 0)).min()), 3)
out['usb_min_gap_by_section_mm'] = gaps
out['usb_receptacle_vs_shell_clash_mm3'] = round((usb ^ shell).volume(), 4)
# 7. Feather insertion: tilted 4.5 deg (far end down) about the board end, pushed +X into the pocket, then swung up onto the pins
pivot = np.array([49.4, uy, 36.3])
def rot_y(deg):
    t = math.radians(deg); c, s = math.cos(t), math.sin(t)
    R = np.array([[c, 0, s], [0, 1, 0], [-s, 0, c]]); T = np.eye(4); T[:3, :3] = R; T[:3, 3] = pivot - R @ pivot; return T
far = rot_y(-4.5) @ np.array([1.24, -7.14, 37.1, 1]); out['feather_far_hole_top_z_at_tilt'] = round(far[2], 2)
fm = Manifold.batch_boolean([m for _, _, m in pieces], __import__('manifold3d').OpType.Add)
path = []
for deg, dx in [(-4.5, -3.0), (-4.5, -2.0), (-4.5, -1.0), (-4.5, -0.5), (-4.5, 0.0), (-3.5, 0), (-2.5, 0), (-1.5, 0), (-0.75, 0)]:
    T = rot_y(deg); T[0, 3] += dx
    m = fm.transform(T[:3])
    path.append([deg, dx, round((m ^ shell).volume(), 3)])
out['feather_insert_path_clash_mm3'] = path
out['feather_seated_clash_mm3_total'] = round((fm ^ shell).volume(), 3)
# 8. distances worth knowing
xi = W2 - G.P['wall']
out['switch_terminals_to_inner_wall_mm'] = round(xi - 43.3, 2)
out['jst_plug_end_to_front_inner_wall_mm'] = round(-(G.P['D2'] - G.P['wall']) - (-29.2), 2) * -1
out['board_end_to_pocket_floor_mm'] = round(G.P['usb_skin_in'] - 49.5, 2)
out['feather_far_end_to_stop_mm'] = round(-1.3 - (-1.45), 2)
# switch slid up into its pocket from the open bottom (body, plunger, terminals; the lever yields): only the crush ribs may touch
out['switch_insert_path_clash_mm3'] = [[dz, round((P['switch'].translate([0, 0, -dz]) ^ shell).volume(), 3)] for dz in (0, 2, 5, 10, 15, 20, 26)]
out['battery_pocket_clearance_mm'] = {'thickness_per_side': round((11.4 - 10.38) / 2, 3), 'length_per_end': round((55.0 - 54.0) / 2, 3),
                                      'top_to_skin': round(G.P['zs'] - (4.0 + 34.34), 2)}
out['switch_pocket_clearance_mm'] = {'thickness_per_side': round((6.7 - 6.44) / 2, 3), 'rib_crush_on_10.5_body': round(39.7 - 39.6, 3),
                                     'body_bottom_to_pocket_wall': round(39.9 - 39.7, 3), 'body_ends_to_pocket_top': round(30.9 - 30.5, 3),
                                     'terminal_side_wall': round(41.3 - 39.9, 2)}
# 1.75 mm filament pin through the switch's lower hole, for a hole 6.6 (datasheet) to 7.6 mm below the body top: must clear the shell
out['switch_pin_clash_mm3'] = {str(round(x - 29.2, 1)): round((G.cyl_y(x, 15.8, -6, 6, 1.75) ^ shell).volume(), 4) for x in (35.8, 36.3, 36.8)}
dest = J + ('work/check-ref.json' if REF else 'work/check.json')
json.dump(out, open(dest, 'w'), indent=1)
print(json.dumps(out, indent=None)[:6000])
