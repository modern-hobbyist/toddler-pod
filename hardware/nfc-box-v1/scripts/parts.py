# Proxies of the bought parts, placed as designed (use frame of geom.py), plus loaders for the SolidCraft STLs.
# Sources for every number: see README.md "Parts and their sources". Kif, 2026-12-02.
import os
import numpy as np, trimesh
from manifold3d import Manifold, Mesh
J = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..') + '/'

def to_manifold(tm):
    return Manifold(Mesh(vert_properties=np.asarray(tm.vertices, dtype=np.float32), tri_verts=np.asarray(tm.faces, dtype=np.uint32)))

def to_trimesh(m):
    me = m.to_mesh(); return trimesh.Trimesh(np.asarray(me.vert_properties)[:, :3], np.asarray(me.tri_verts), process=False)

def load(name):
    return trimesh.load(J + 'work/' + name, force='mesh')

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
    sw = box(29.2, 38.7, -3.2, 3.2, 10.6, 30.4)                  # Omron SS-5GL body (19.8 x 9.5 x 6.4), lever side toward slot
    sw = sw + box(28.5, 29.2, -1.8, 1.8, 24.0, 29.0)            # plunger boss (0.7 above body top), approx. length
    for zc in (28.8, 20.0, 12.7):                               # solder terminals 1.6 / 8.8 / 7.3 pitch from the pivot end
        sw = sw + box(38.7, 42.3, -1.4, 1.4, zc - 0.25, zc + 0.25)
    P['switch'] = sw
    # lever pressed flat by a seated card (A at h=7.8 -> x=28.0); 0.3 thick stainless, width assumed 4.0
    P['lever_seated'] = Manifold.hull(box(28.0, 28.3, -2.0, 2.0, 10.8, 10.81) + box(28.9, 29.2, -2.0, 2.0, 25.8, 25.81))
    P['lever_free'] = Manifold.hull(box(22.2, 22.5, -2.0, 2.0, 10.8, 10.81) + box(28.9, 29.2, -2.0, 2.0, 25.8, 25.81))
    P['battery'] = box(-30, 30, 20.5, 27.5, 4.0, 40.0)           # Adafruit 2011, 60 x 36 x 7, standing
    P['usb_plug'] = box(50.6, 66.0, -16.03 - 6.2, -16.03 + 6.2, 38.23 - 3.25, 38.23 + 3.25)   # typical USB-C overmold 12.4 x 6.5
    f = load('feather-v2-adafruit.stl'); f.apply_transform(FEATHER_T)
    P['feather'] = f
    return P
