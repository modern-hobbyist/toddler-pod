# Fit and clash checks on the SolidCraft export (work/*.stl) against the bought-part proxies. Kif, 2026-12-02.
import os
import sys, json, math, numpy as np, trimesh
from manifold3d import Manifold
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), '.'))
import parts as Pm, geom as G
J = Pm.J
out = {}
shell = Pm.to_manifold(Pm.load('shell.stl')); ring = Pm.to_manifold(Pm.load('ring.stl')); base = Pm.to_manifold(Pm.load('base.stl'))
cardtm = Pm.load('card.stl'); card = Pm.to_manifold(cardtm)
out['volumes'] = {k: round(m.volume(), 1) for k, m in dict(shell=shell, ring=ring, base=base, card=card).items()}
# 1. SolidCraft vs independent reference: symmetric difference
ref_shell, ref_ring, _ = G.shell_parts(); ref_base, _ = G.base_part()
out['xor_vs_reference_mm3'] = {
    'shell': round((shell - ref_shell).volume() + (ref_shell - shell).volume(), 1),
    'ring': round((ring - ref_ring).volume() + (ref_ring - ring).volume(), 1),
    'base': round((base - ref_base).volume() + (ref_base - base).volume(), 1)}
# 2. clashes of bought parts with printed parts
P = Pm.proxies(); printed = shell + ring + base
cl = {}
for k in ('pn532_pcb', 'pn532_parts', 'switch', 'lever_seated', 'battery', 'usb_plug'):
    cl[k] = round((P[k] ^ printed).volume(), 3)
# feather: each STL shell's bbox as a box (conservative)
f = P['feather']; worst = 0; hits = []
for comp in f.split(only_watertight=False):
    b = comp.bounds; bx = Pm.box(b[0][0], b[1][0], b[0][1], b[1][1], b[0][2], b[1][2])
    v = (bx ^ printed).volume()
    if v > 1e-3: hits.append([np.round(b, 2).tolist(), round(v, 3)])
cl['feather_component_boxes'] = hits
out['clash_mm3'] = cl
# 3. card: seated and along its insertion path (lever excluded: it yields)
cs = []
for lift in (0, 0.5, 2, 5, 10, 20, 30, 40):
    c = cardtm.copy(); c.apply_transform(Pm.card_seated_T(lift))
    cs.append([lift, round((Pm.to_manifold(c) ^ printed).volume(), 3)])
out['card_vs_box_by_lift_mm3'] = cs
c = cardtm.copy(); c.apply_transform(Pm.card_seated_T(0)); cb = c.bounds
out['card_seated_bounds'] = np.round(cb, 2).tolist()
out['card_proud_mm'] = round(cb[1][2] - G.P['H'], 2)
# card moved 0.5 down from the seat must hit the slopes (proves it really bottoms on them)
c2 = cardtm.copy(); c2.apply_transform(Pm.card_seated_T(-0.3)); out['card_0.3_below_seat_overlap_mm3'] = round((Pm.to_manifold(c2) ^ printed).volume(), 3)
# 4. tag to antenna: tag lies on the pocket floor (card z 0.8), 0.35 thick (GoToTags spec); copper on the PCB front (y = 4.7)
tag_y = 1.5 - (0.8 + 0.35 / 2)
out['tag_to_antenna_mm'] = {'card_centred': round(4.7 - tag_y, 2), 'card_against_front_wall': round(4.7 - (tag_y - 0.4), 2),
                            'card_against_reader_wall': round(4.7 - (tag_y + 0.4), 2), 'card_reversed_centred': round(4.7 - (-tag_y), 2)}
tagc_z = Pm.ZSEAT + 16.9; out['tag_centre_vs_antenna_centre_z'] = [round(tagc_z, 2), round(4.0 + 40.4 / 2, 2)]
# 5. bayonet: base rotated back toward the entry angle stays clear of the shell; at entry it can drop out
rot = []
for a in (0, -5, -10, -15, -20, -25, -30):
    rot.append([a, round((base.rotate([0, 0, a]) ^ shell).volume(), 3)])
out['base_twist_clash_mm3'] = rot
out['base_at_entry_drop_clash_mm3'] = [[dz, round((base.rotate([0, 0, -30]).translate([0, 0, -dz]) ^ shell).volume(), 3)] for dz in (1, 2, 3, 4.5)]
out['base_locked_drop_0.5_clash_mm3'] = round((base.translate([0, 0, -0.5]) ^ shell).volume(), 3)
# base sweeping through the whole twist
sw = [round((base.rotate([0, 0, a]) ^ shell).volume(), 3) for a in np.linspace(0, -30, 13)]
out['base_sweep_max_clash_mm3'] = max(sw)
json.dump(out, open(J + 'work/check.json', 'w'), indent=1)
print(json.dumps(out, indent=1))
