# Renders of the NFC box with the bought parts seated (painter's algorithm, flat shading). Kif, 2026-12-02.
# usage: render.py [prefix]   writes renders/<prefix><view>.png
import os
import sys, numpy as np, trimesh
from PIL import Image, ImageDraw
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), '.'))
import parts as Pm
J = Pm.J; PRE = sys.argv[1] if len(sys.argv) > 1 else ''
C = dict(shell=(214, 220, 230), ring=(255, 196, 90), base=(150, 158, 170), card=(240, 120, 60), art=(250, 250, 245),
         pcb=(200, 40, 40), sw=(40, 40, 45), lever=(190, 190, 200), feather=(40, 60, 120), batt=(170, 175, 180), plug=(60, 60, 60))

def tm(m): return Pm.to_trimesh(m) if not isinstance(m, trimesh.Trimesh) else m
def fine(t, size=3.0):
    v, f = trimesh.remesh.subdivide_to_size(t.vertices, t.faces, size, max_iter=8)
    return trimesh.Trimesh(v, f, process=False)

def scene(section=None, card=True, base=True, parts=True, lift=0.0, base_drop=0.0, shell=True, explode=0.0):
    S = []
    def add(m, col, clip=True):
        t = tm(m)
        if section is not None and clip:
            mm = Pm.to_manifold(t); t = Pm.to_trimesh(mm - section) if mm.volume() > 0 else t
        if len(t.faces): S.append((fine(t), col))
    sh = Pm.load('shell.stl'); rg = Pm.load('ring.stl')
    if explode: sh.apply_translation([0, 0, explode]); rg.apply_translation([0, 0, explode])
    if shell: add(sh, C['shell']); add(rg, C['ring'])
    if base:
        b = Pm.load('base.stl'); b.apply_translation([0, 0, -base_drop]); add(b, C['base'])
    if card:
        c = Pm.load('card.stl'); c.apply_transform(Pm.card_seated_T(lift)); add(c, C['card'])
    if parts:
        P = Pm.proxies(); dz = explode
        add(P['pn532_pcb'].translate([0, 0, dz]), C['pcb']); add(P['pn532_parts'].translate([0, 0, dz]), (230, 230, 230))
        add(P['switch'].translate([0, 0, dz]), C['sw']); add(P['lever_seated' if card and lift < 5 else 'lever_free'].translate([0, 0, dz]), C['lever'])
        add(P['battery'].translate([0, 0, dz]), C['batt'])
        f = P['feather'].copy(); f.apply_translation([0, 0, dz])
        if section is not None:
            keep = f.triangles_center[:, 1] > SECTION_Y
            f = trimesh.Trimesh(f.vertices, f.faces[keep], process=False)
        S.append((fine(f, 6), C['feather']))
    return S

SECTION_Y = -1e9
def section_plot(path, plane, at, lim, title, scale=60):
    """2D engineering section: plane 'y' (x right, z up) or 'x' (y right, z up), cut at `at`; lim = (u0, u1, z0, z1) mm."""
    from manifold3d import Manifold, OpType
    if plane == 'y': M = np.array([[1, 0, 0, 0], [0, 0, 1, 0], [0, 1, 0, -at]], float)    # (x, z, y - at)
    else: M = np.array([[0, 1, 0, 0], [0, 0, 1, 0], [1, 0, 0, -at]], float)                # (y, z, x - at)
    u0, u1, z0, z1 = lim; W, Hh = int((u1 - u0) * scale), int((z1 - z0) * scale)
    img = Image.new('RGB', (W, Hh), (250, 250, 248)); dr = ImageDraw.Draw(img)
    P = Pm.proxies()
    fpieces = []
    for comp in P['feather'].split(only_watertight=False):
        if len(comp.faces) < 4: continue
        if comp.is_watertight and comp.volume > 0: fpieces.append(Pm.to_manifold(comp))
    layers = [(Pm.to_manifold(Pm.load('shell.stl')), C['shell']), (Pm.to_manifold(Pm.load('ring.stl')), C['ring']),
              (Pm.to_manifold(Pm.load('base.stl')), C['base']), (Manifold.batch_boolean(fpieces, OpType.Add), C['feather']),
              (P['jst_plug'], (230, 230, 230)), (P['switch'], C['sw']), (P['battery'], C['batt']), (P['pn532_pcb'], C['pcb'])]
    for m, col in layers:
        cs = m.transform(M).slice(0.0)
        loops = [np.asarray(poly) for poly in cs.to_polygons() if len(poly) > 2]
        area = lambda a: 0.5 * (a[:, 0] * np.roll(a[:, 1], -1) - np.roll(a[:, 0], -1) * a[:, 1]).sum()
        for hole in (False, True):                     # outer loops first, then holes in the background colour
            for a in loops:
                if (area(a) < 0) != hole: continue
                q = [((u - u0) * scale, (z1 - z) * scale) for u, z in a]
                dr.polygon(q, fill=(250, 250, 248) if hole else col, outline=(40, 40, 40))
    # 1 mm grid ticks along the bottom
    for k in range(int(u0), int(u1) + 1):
        x = (k - u0) * scale; dr.line([(x, Hh - (8 if k % 5 else 16)), (x, Hh)], fill=(60, 60, 60))
    dr.text((8, 6), title + '   (ticks 1 mm)', fill=(20, 20, 20))
    img.save(path); print('wrote', path)

def render(S, view, path, W=1400, H=1000, zoom=1.0, center=None, title=None):
    az, el = view
    a, e = np.radians(az), np.radians(el)
    d = np.array([np.cos(e) * np.sin(a), -np.cos(e) * np.cos(a), np.sin(e)])   # toward the viewer
    up = np.array([0, 0, 1.0]) if abs(el) < 89 else np.array([0, 1.0, 0])
    r = np.cross(up, d); r /= np.linalg.norm(r); u = np.cross(d, r)
    V = np.vstack([t.vertices for t, _ in S])
    cen = np.array(center) if center is not None else (V.min(0) + V.max(0)) / 2
    pr = np.c_[(V - cen) @ r, (V - cen) @ u]
    span = np.max(np.ptp(pr, 0) / np.array([W, H])) / zoom * 1.08
    SS = 2; img = Image.new('RGB', (W * SS, H * SS), (246, 246, 243)); dr = ImageDraw.Draw(img)
    L1 = np.array([0.4, -0.6, 0.7]); L1 /= np.linalg.norm(L1); L2 = d.copy()
    polys = []
    for t, col in S:
        n = t.face_normals; vis = n @ d > 0
        tri = t.triangles[vis]; nn = n[vis]
        if not len(tri): continue
        depth = (tri.mean(1) - cen) @ d
        sh = 0.35 + 0.45 * np.clip(nn @ L1, 0, 1) + 0.3 * np.clip(nn @ L2, 0, 1)
        P2 = np.stack([((tri - cen) @ r) / span * SS + W * SS / 2, -((tri - cen) @ u) / span * SS + H * SS / 2], -1)
        for p, z, s in zip(P2, depth, sh):
            polys.append((z, [tuple(q) for q in p], tuple(int(min(255, c * s)) for c in col)))
    polys.sort(key=lambda q: q[0])
    for z, p, c in polys: dr.polygon(p, fill=c, outline=c)
    img = img.resize((W, H), Image.LANCZOS)
    if title: ImageDraw.Draw(img).text((16, 12), title, fill=(30, 30, 30))
    img.save(path); print('wrote', path, len(polys))

if __name__ == '__main__':
    R = J + 'renders/' + PRE
    full = scene()
    render(full, (-35, 25), R + 'iso-front.png', title='Assembled, card seated (iso, front left)')
    render(full, (0, 0), R + 'front.png', title='Front (child side)')
    render(full, (90, 0), R + 'right-side-usb.png', title='Right side: flat wall, USB-C receptacle flush in a tight opening')
    render(full, (90, 0), R + 'usb-close.png', zoom=7.0, center=[50.85, -16.0, 38.7], title='USB-C opening, close: receptacle 0.25 mm behind the face, 0.3 mm around it, 0.6 mm bevel')
    render(full, (60, 15), R + 'usb-close-angle.png', zoom=5.0, center=[50.85, -16.0, 38.7], title='USB-C opening from 60 deg')
    render(full, (-90, 0), R + 'left-side.png', title='Left side')
    render(full, (0, 90), R + 'top.png', title='Top: slot, lead-in, translucent light ring')
    render(scene(card=False, parts=False), (30, 30), R + 'iso-no-card.png', title='Box without card')
    render(scene(card=False, parts=False, shell=False), (20, -55), R + 'base-bottom.png', title='Base, underside')
    # section on the slot plane: front half removed, card, seat slopes, lever and switch visible
    SECTION_Y = 0.0
    sec = Pm.box(-80, 80, -80, 0.0, -10, 90)
    S = scene(section=sec)
    render(S, (0, 8), R + 'section-slot.png', title='Section y=0 (front half removed): card on V seat, lever, switch, PN532 behind')
    render(S, (-20, 10), R + 'section-seat-lever-close.png', zoom=3.2, center=[26, 0, 16], title='Close: card edge holding the SS-5GL lever, card corner on the 45 deg seat')
    render(S, (20, 10), R + 'section-seat-left-close.png', zoom=3.2, center=[-26, 0, 10], title='Close: card corner on the -X seat slope')
    SECTION_Y = -1e9
    sec2 = Pm.box(-80, 80, -80, 80, 30.0, 90)   # cut above the Feather-free plane to look down inside
    S2 = scene(section=Pm.box(-80, 80, -80, 80, 44.0, 90), card=True)
    render(S2, (0, 90), R + 'inside-plan.png', title='Plan, top skin removed at z=44: layout of parts')
    SECTION_Y = -16.016
    S3 = scene(section=Pm.box(-80, 80, -80, -16.016, -10, 90), card=False)
    render(S3, (0, 0), R + 'usb-section.png', zoom=6.0, center=[48, -16, 38], title='Section on the USB-C centreline (y -16.0): board end in the wall pocket, receptacle in the opening')
    section_plot(R + 'usb-section-2d.png', 'y', -16.016, (44, 53, 33, 46), 'Section y=-16.0 (USB-C centreline), seen from the front: shell grey, Feather blue')
    section_plot(R + 'usb-section-2d-across.png', 'x', 50.3, (-24, -8, 34, 43.5), 'Section x=50.3 (inside the 1.15 mm skin), seen from outside the +X wall: opening around the receptacle')
    SECTION_Y = -1e9
    render(scene(card=False, base=False), (150, -50), R + 'inside-from-below.png', title='From below, base off: boards in place')
