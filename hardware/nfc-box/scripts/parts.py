# Proxies of the bought parts, placed as designed (use frame of geom.py), plus loaders for the SolidCraft STLs.
# Sources for every number: see README.md "Parts list". Kif, 2026-12-02; V2 (rounded rectangle, flush USB-C) 2026-12-04.
import os, numpy as np, trimesh
from manifold3d import Manifold, Mesh
J = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..') + '/'

def to_manifold(tm):
    return Manifold(Mesh(vert_properties=np.asarray(tm.vertices, dtype=np.float32), tri_verts=np.asarray(tm.faces, dtype=np.uint32)))

def to_trimesh(m):
    me = m.to_mesh(); return trimesh.Trimesh(np.asarray(me.vert_properties)[:, :3], np.asarray(me.tri_verts), process=False)

import os
WORK = os.environ.get('NFC_WORK', J + 'work/')   # override only to render the reference geometry before the CAD exists

def load(name):
    src = WORK if name in ('shell.stl', 'ring.stl', 'base.stl') else J + 'work/'
    return trimesh.load(src + name, force='mesh')

def box(x0, x1, y0, y1, z0, z1):
    return Manifold.cube([x1 - x0, y1 - y0, z1 - z0]).translate([x0, y0, z0])

# card: modelled flat at world (100+xc, yc-32, zc); seated in the slot: X=xc, Z=zseat+yc, Y=1.5-zc (back face toward the reader)
ZSEAT = 7.3
def card_seated_T(lift=0.0):
    T = np.eye(4)
    # (x,y,z)->(x-100, 1.5 - z, y+32+ZSEAT+lift)
    T[:3, :3] = [[1, 0, 0], [0, 0, -1], [0, 1, 0]]
    T[:3, 3] = [-100, 1.5, 32 + ZSEAT + lift]
    return T

FEATHER_T = np.eye(4); FEATHER_T[:3, :3] = [[-1, 0, 0], [0, -1, 0], [0, 0, 1]]; FEATHER_T[:3, 3] = [49.5, -4.6, 35.53]

def proxies():
    P = {}
    P['pn532_pcb'] = box(-21.35, 21.35, 3.1, 4.7, 4.0, 44.4)
    P['pn532_parts'] = box(-15, 15, 4.7, 6.2, 10, 38)          # front-side parts zone (QFN, crystal, DIP switch), approx.
    # SS-5GL as Charlie measured it (2026-12-12, confirmed): BODY 10.5 tall x 6.44 thick x 20 long without terminals, plunger boss
    # on top (datasheet 9.5 body + 0.7 boss). Body top on the 29.2 shoulder, extra height toward the terminals
    sw = box(29.2, 39.7, -3.22, 3.22, 10.5, 30.5)               # body 10.5 x 6.44 x 20, lever side toward slot
    sw = sw + box(28.5, 29.2, -1.8, 1.8, 24.0, 29.0)            # plunger boss (0.7 above body top, datasheet), approx. length
    for zc in (28.9, 20.1, 12.8):                               # solder terminals 1.6 / 8.8 / 7.3 pitch from the pivot end
        sw = sw + box(39.7, 43.3, -1.4, 1.4, zc - 0.25, zc + 0.25)
    P['switch'] = sw
    # lever pressed flat by a seated card (A at h=7.8 -> x=28.0); 0.3 thick stainless, width assumed 4.0
    P['lever_seated'] = Manifold.hull(box(28.0, 28.3, -2.0, 2.0, 10.8, 10.81) + box(28.9, 29.2, -2.0, 2.0, 25.8, 25.81))
    P['lever_free'] = Manifold.hull(box(22.2, 22.5, -2.0, 2.0, 10.8, 10.81) + box(28.9, 29.2, -2.0, 2.0, 25.8, 25.81))
    P['battery'] = box(-27.0, 27.0, 24.0 - 5.19, 24.0 + 5.19, 4.0, 4.0 + 34.34)   # Charlie's LiPo, measured 54 x 34.34 x 10.38, standing
    # Battery lead (Charlie, 2026-12-12: about 60 mm fully stretched) is too short for any route, so it gets an extension
    # (Adafruit 1131, JST-PH, 500 mm, 26 AWG). Battery lead corner up at the -X end; the mated PH pair lies in the empty front-left
    # corner, the spare extension coils there, and the extension runs along the front under the Feather to its JST.
    # Wires modelled as a 2.5 mm round tube.
    P['batt_lead_route'] = [(-28.4, 24.0, 37.0), (-30.5, 24.0, 37.0), (-36.0, 18.0, 30.0), (-37.0, 4.0, 24.0), (-37.0, -3.0, 22.5)]
    P['ext_route'] = [(-37.0, -21.0, 22.5), (-32.0, -30.0, 25.0), (36.0, -31.5, 26.0), (38.5, -30.5, 39.4)]
    P['ext_connector'] = box(-39.5, -34.5, -21.0, -3.0, 20.0, 25.0)     # battery PHR-2 plug mated into the extension's socket, 18 mm long
    P['ext_coil_zone'] = box(-34.0, -8.0, -32.0, -8.0, 5.0, 20.0)      # where the spare 400 mm of extension coils (26 x 24 x 15 mm)
    def tube(pts):
        return Manifold.batch_boolean([Manifold.hull(Manifold.sphere(1.25, 24).translate(a) + Manifold.sphere(1.25, 24).translate(b))
                                       for a, b in zip(pts, pts[1:])], __import__('manifold3d').OpType.Add)
    P['batt_lead_tube'] = tube(P['batt_lead_route']); P['ext_tube'] = tube(P['ext_route'])
    # USB-C plug: overmold (12.4 x 6.5, typical) stops at the flat wall's outer face x 50.85; the metal shell (8.25 x 2.4,
    # USB-C spec) reaches 6.6 mm in. Receptacle centre from Adafruit's model: y -16.016, z 38.725
    P['usb_plug'] = box(50.86, 66.0, -16.016 - 6.2, -16.016 + 6.2, 38.725 - 3.25, 38.725 + 3.25)
    P['usb_plug_shell'] = box(44.25, 50.86, -16.016 - 4.125, -16.016 + 4.125, 38.725 - 1.2, 38.725 + 1.2)
    # battery JST-PH plug mated in the Feather's side-entry header (mouth at y -27.2): JST ePH drawing gives 9.6 mm mated
    # from the header back (y -19.6), PHR-2 5.8 wide x 4.5 high; plus a 4 mm zone for the wires to bend
    P['jst_plug'] = box(38.51 - 2.9, 38.51 + 2.9, -29.2, -27.2, 37.2, 41.7)
    P['jst_wire_bend'] = box(38.51 - 2.9, 38.51 + 2.9, -33.2, -29.2, 36.0, 41.7)
    f = load('feather-v2-adafruit.stl'); f.apply_transform(FEATHER_T)
    P['feather'] = f
    return P
